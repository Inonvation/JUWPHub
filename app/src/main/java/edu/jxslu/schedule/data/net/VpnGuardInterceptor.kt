package edu.jxslu.schedule.data.net

import okhttp3.Interceptor
import okhttp3.Response
import java.io.InterruptedIOException

/**
 * 所有 OkHttp 请求的前置闸门（挂在 [AppHttp.base]，派生 client 自动继承）。
 *
 * blocked 时抛 [VpnBlockedException]：调用方拿到的是一条 IO 异常，与断网同形；
 * 此时 `JuwRoot` 的弹窗已经盖住界面，用户看不到底层错误提示。
 */
class VpnGuardInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        if (NetworkGuard.isBlockedThrottled()) throw VpnBlockedException()
        return chain.proceed(chain.request())
    }
}

/**
 * VPN / 代理拦截时抛出的 IO 异常。
 *
 * 继承 `InterruptedIOException` 而不是普通 `IOException`：OkHttp 的
 * `RetryAndFollowUpInterceptor` 会把普通 `IOException` 当成可恢复错误重试
 * （`isRecoverable` 只在 `ProtocolException` / `InterruptedIOException` /
 * 部分 SSL 异常上返回 false），blocked 时每个请求会被重试到上限；
 * `InterruptedIOException` 一次就结束。
 */
class VpnBlockedException : InterruptedIOException("VPN 或代理已开启，请求已暂停")
