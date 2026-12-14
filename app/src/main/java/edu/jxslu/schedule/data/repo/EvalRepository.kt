package edu.jxslu.schedule.data.repo

import edu.jxslu.schedule.data.jw.EvalClient
import edu.jxslu.schedule.data.jw.EvalCourse
import edu.jxslu.schedule.data.jw.EvalForm
import edu.jxslu.schedule.data.jw.EvalResult
import edu.jxslu.schedule.data.jw.EvalSubmission
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 学生评教的业务入口（DESIGN §4.44）。
 *
 * 只做三件事：拉「任务 + 课程列表」、拉单门课的表单、提交一门课。
 * **不落库**——评教是一次性动作，进度由教务自己记（课程列表的 `issubmit` 就是真值），
 * 本地再存一份只会与教务打架。
 *
 * [libId] 在 [load] 时取一次缓存：它整个任务固定（实测一个任务挂一个指标库），
 * 每门课都重取一次纯属浪费。
 */
class EvalRepository(private val client: EvalClient) {

    private val mutex = Mutex()
    private var libId: String? = null

    /** 一页评教数据：任务 id + 全部课程（含已提交）。 */
    data class Page(val taskId: String, val courses: List<EvalCourse>)

    /** 拉当前学期的评教任务与课程。`Ok(null)` 表示本学期没有评教任务。 */
    suspend fun load(term: String): EvalResult<Page?> = mutex.withLock {
        when (val t = client.taskId(term)) {
            is EvalResult.NeedLogin -> return t
            is EvalResult.Failed -> return t
            is EvalResult.Ok -> {
                val taskId = t.value ?: return EvalResult.Ok(null)
                when (val l = client.libId(taskId)) {
                    is EvalResult.NeedLogin -> return l
                    is EvalResult.Failed -> return l
                    is EvalResult.Ok -> libId = l.value
                }
                when (val c = client.courses(taskId, term)) {
                    is EvalResult.NeedLogin -> c
                    is EvalResult.Failed -> c
                    is EvalResult.Ok -> EvalResult.Ok(Page(taskId = taskId, courses = c.value))
                }
            }
        }
    }

    /** 单门课的表单结构。 */
    suspend fun form(course: EvalCourse): EvalResult<EvalForm> {
        val lib = libId ?: return EvalResult.Failed("评教指标库还没加载，请先刷新")
        return client.form(course, lib)
    }

    /**
     * 提交一门课。**只在用户点提交时调用**。
     *
     * 成功后清掉 `libId` 缓存？不清——指标库不随提交变化，清了下次还要多打一次接口。
     */
    suspend fun submit(submission: EvalSubmission): EvalResult<Unit> = client.submit(submission)
}
