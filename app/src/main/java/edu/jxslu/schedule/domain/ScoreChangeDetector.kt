package edu.jxslu.schedule.domain

/**
 * 成绩变更检测（DESIGN §4.33）：出分提醒的纯逻辑。
 *
 * 输入是「替换前的库里全量」与「本次抓到的全量」，输出值得打扰用户的变更。只认两件事：
 * - **出分**：旧库无分（或根本没有这门课）而新数据有分——期末成绩一门一门出的场景，
 *   这正是提醒存在的原因；
 * - **改分**：两侧都有分但值不同（复查改分、更正录入）。
 *
 * 待评教（`pendingReview`）的记录分数被教务锁定不展示，旧侧锁着、新侧解锁算出分。
 * 「旧有新无」不出通知：成绩不会平白消失，多半是教务侧调整，宁可少打扰。
 */
object ScoreChangeDetector {

    /** 新出分 / 分数变更。 */
    enum class Kind { PUBLISHED, UPDATED }

    data class Change(
        val kind: Kind,
        val term: String,
        val name: String,
        /** 展示口径分数（"84" / "优"），取新值。 */
        val scoreStr: String,
    )

    fun detect(old: List<ScoreRecord>, new: List<ScoreRecord>): List<Change> {
        // 同一门课可能有多条成绩（正考/补考/重修），associateBy 只保留最后一条旧记录，
        // 会导致其他记录与错误的旧值比较。按含考试性质的键分组，同组先逐条抵消未变化的成绩。
        val oldByKey = old.groupBy { it.key }
        val newByKey = new.groupBy { it.key }
        val changes = mutableListOf<Change>()
        for ((key, newGroup) in newByKey) {
            val newScored = newGroup.filter { !it.pendingReview && it.hasScore }
            if (newScored.isEmpty()) continue
            val remainingOld = oldByKey[key].orEmpty()
                .filter { !it.pendingReview && it.hasScore }
                .toMutableList()
            val unmatchedNew = mutableListOf<ScoreRecord>()
            for (record in newScored) {
                val exactIdx = remainingOld.indexOfFirst { before ->
                    before.score == record.score && before.scoreStr == record.scoreStr
                }
                if (exactIdx >= 0) {
                    remainingOld.removeAt(exactIdx)
                } else {
                    unmatchedNew += record
                }
            }
            // 剩余记录没有稳定身份可一一对应（教务不给批次号，Room id 随按学期替换重建）：
            // 按分数排序后确定性分配，前「剩余旧分条数」条记改分，其余记出分，不随返回顺序变。
            unmatchedNew.sortedWith(compareBy({ it.scoreStr }, { it.score }))
                .forEachIndexed { index, record ->
                    val kind = if (index < remainingOld.size) Kind.UPDATED else Kind.PUBLISHED
                    changes += Change(kind, record.term, record.name, record.scoreStr)
                }
        }
        return changes.sortedWith(compareBy({ it.term }, { it.name }, { it.scoreStr }))
    }

    private val ScoreRecord.hasScore: Boolean
        get() = score != null || scoreStr.isNotBlank()

    private val ScoreRecord.key: String
        get() = "$term|$courseNo|$name|$status"
}
