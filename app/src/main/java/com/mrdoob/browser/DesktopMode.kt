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
     * The user agent real Chrome for Android sends (reduced form: no "wv", no "Version/4.0", no device build, and no
     * extra product token). Bot checks such as Cloudflare's compare it with the client hints, so it has to look exactly
     * like a browser, not like an app's WebView.
     */
    fun mobileUserAgent(chromeFull: String): String {
        val major = chromeFull.substringBefore('.')
        return "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/$major.0.0.0 Mobile Safari/537.36"
    }

    fun userAgent(mobileUa: String): String {
        val chrome = Regex("""Chrome/[\d.]+""").find(mobileUa)?.value ?: "Chrome/124.0.0.0"
        return "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) $chrome Safari/537.36"
    }

    /**
     * Desktop mode changes the user agent, but WebView still reports the phone's navigator.platform ("Linux armv8l").
     * A desktop user agent with a phone platform is one of the mismatches that keeps Cloudflare's check looping, so the
     * platform is made to agree. Runs in every frame (including the challenge frame).
     */
    const val PLATFORM_SCRIPT = """
(function () {
  try {
    var d = Object.getOwnPropertyDescriptor(Navigator.prototype, 'platform');
    if (!d || !d.get) return;
    var g = function () { return 'Linux x86_64'; };
    var ns = window.__netex;
    if (ns && ns.native) ns.native(g, d.get);
    Object.defineProperty(Navigator.prototype, 'platform', { get: g, set: d.set, enumerable: d.enumerable, configurable: true });
  } catch (e) {}
})();
"""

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
