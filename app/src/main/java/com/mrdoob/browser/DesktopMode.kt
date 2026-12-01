package com.mrdoob.browser

import android.content.Context

object DesktopMode {

    private const val PREFS = "netex_tools"
    private const val KEY = "desktop_mode"

    fun isEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY, false)

    fun setEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY, enabled).apply()
    }

    /** "157.0.8103.50" from a WebView user agent, or a safe fallback. */
    fun chromeFullVersion(ua: String): String =
        Regex("""Chrome/(\d+(?:\.\d+)*)""").find(ua)?.groupValues?.get(1) ?: "124.0.0.0"

    /**
     * Desktop-site user agent in the form Chrome itself sends, built from the WebView's own Chrome version.
     * (Mobile mode does not touch the user agent at all: the stock WebView identity is what Cloudflare accepts.)
     */
    fun userAgent(stockUa: String): String {
        val major = chromeFullVersion(stockUa).substringBefore('.')
        return "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/$major.0.0.0 Safari/537.36"
    }

    const val VIEWPORT_SCRIPT = """
(function () {
  if (window !== window.top) return;
  function fix() {
    var m = document.querySelector('meta[name=viewport]');
    if (!m) {
      if (!document.head) return;
      m = document.createElement('meta');
      m.name = 'viewport';
      document.head.appendChild(m);
    }
    if (m.content !== 'width=1024') m.content = 'width=1024';
  }
  fix();
  var mo = new MutationObserver(fix);
  mo.observe(document, { childList: true, subtree: true });
  document.addEventListener('DOMContentLoaded', function () { fix(); mo.disconnect(); });
})();
"""
}
