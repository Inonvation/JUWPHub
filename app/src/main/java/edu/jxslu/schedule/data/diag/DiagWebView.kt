package edu.jxslu.schedule.data.diag

import android.webkit.WebView

/**
 * 诊断日志的 WebView 钩子（DESIGN §4.55）。
 *
 * WebView 里的请求（教务、评教、学工、成绩单页面）不走 OkHttp，只能在页面侧挂钩子：
 * [onPageStarted] 注入一段包裹 XMLHttpRequest / fetch 的脚本，请求结束时 `console.log` 一行
 * `JUWPDIAG|类型|方法|URL|状态|耗时`；页面在 WebChromeClient.onConsoleMessage 里调 [onConsole]
 * 把这一行转成 `web` 类事件。页面导航与加载失败分别走 [onPageStarted] / [onPageError]。
 */
object DiagWebView {

    private const val MARKER = "JUWPDIAG|"

    private val HOOK_JS = """
(function(){
  if (window.__juwpDiagHooked) return;
  window.__juwpDiagHooked = true;
  function rep(kind, method, url, status, ms){
    try { console.log('JUWPDIAG|' + kind + '|' + method + '|' + url + '|' + status + '|' + ms); } catch(e) {}
  }
  try {
    var oOpen = XMLHttpRequest.prototype.open;
    XMLHttpRequest.prototype.open = function(method, url){
      this.__juwpDiag = { m: method, u: url, t: Date.now() };
      return oOpen.apply(this, arguments);
    };
    var oSend = XMLHttpRequest.prototype.send;
    XMLHttpRequest.prototype.send = function(){
      var x = this;
      if (x.__juwpDiag) {
        x.addEventListener('loadend', function(){
          try { rep('xhr', x.__juwpDiag.m, String(x.__juwpDiag.u), x.status, Date.now() - x.__juwpDiag.t); } catch(e) {}
        });
      }
      return oSend.apply(this, arguments);
    };
  } catch(e) {}
  try {
    if (window.fetch) {
      var oFetch = window.fetch;
      window.fetch = function(input, init){
        var url = (typeof input === 'string') ? input : (input && input.url) || '';
        var method = (init && init.method) || 'GET';
        var t = Date.now();
        return oFetch.apply(this, arguments).then(function(resp){
          try { rep('fetch', method, url, resp.status, Date.now() - t); } catch(e) {}
          return resp;
        }, function(err){
          try { rep('fetch', method, url, 'ERR', Date.now() - t); } catch(e) {}
          throw err;
        });
      };
    }
  } catch(e) {}
})();
""".trimIndent()

    /** 页面开始加载：记一条 page_start，并注入请求钩子（开关关着时什么都不做）。 */
    fun onPageStarted(webView: WebView?, url: String?) {
        if (!DiagLog.isEnabled) return
        DiagLog.event("web", "page_start", mapOf("url" to (url ?: "")))
        runCatching { webView?.evaluateJavascript(HOOK_JS, null) }
    }

    /** 主框架加载失败 / HTTP 4xx-5xx。 */
    fun onPageError(url: String?, code: Int, desc: String?) {
        DiagLog.event(
            "web",
            "page_error",
            mapOf("url" to (url ?: ""), "code" to code, "desc" to (desc ?: "")),
        )
    }

    /** WebChromeClient.onConsoleMessage 调它：只认带标记的行，其余 console 输出不碰。 */
    fun onConsole(message: String?) {
        if (message == null || !message.startsWith(MARKER)) return
        if (!DiagLog.isEnabled) return
        val parts = message.removePrefix(MARKER).split('|')
        if (parts.size < 5) return
        val kind = parts[0]
        val method = parts[1]
        val url = parts.subList(2, parts.size - 2).joinToString("|")
        val status = parts[parts.size - 2].toIntOrNull() ?: parts[parts.size - 2]
        val ms = parts[parts.size - 1].toLongOrNull() ?: -1L
        DiagLog.event(
            "web",
            kind,
            mapOf("method" to method, "url" to url, "status" to status, "ms" to ms),
        )
    }
}
