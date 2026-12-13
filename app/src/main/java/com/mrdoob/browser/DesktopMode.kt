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
     * Desktop-site user agent: the stock WebView user agent with only the "Mobile" token removed (the same thing
     * Chrome does for tablets), so sites serve their desktop layout.
     * It deliberately does NOT claim "X11; Linux x86_64": the device's own JavaScript identity (navigator.platform
     * "Linux armv8l", touch points, screen, GPU) is ARM Android, and Cloudflare's Turnstile compares all of it with
     * the user agent. A fake x86 desktop identity is what made the check fail without ever showing "Verify you are
     * human", while the untouched mobile identity passes.
     */
    fun userAgent(stockUa: String): String =
        stockUa.replace(" Mobile Safari/", " Safari/").replace(" Mobile ", " ")

    /**
     * Pins the layout viewport to 1024px in desktop mode.
     * It must never touch a Cloudflare challenge page: editing the DOM of "Just a moment..." (and watching it with a
     * MutationObserver) is what made the check fail without ever showing "Verify you are human". On such a page the
     * script undoes its edit and stops.
     */
    const val VIEWPORT_SCRIPT = """
(function () {
  if (window !== window.top) return;
  var created = null, original = null, done = false, mo = null;

  function isChallenge() {
    try {
      if (location.search.indexOf('__cf_chl_') !== -1) return true;
      if (window._cf_chl_opt) return true;
      if (/^(just a moment|attention required|checking your browser)/i.test(document.title || '')) return true;
      return !!document.querySelector(
        '#challenge-form, #challenge-running, #cf-challenge-running, #challenge-stage, script[src*="/cdn-cgi/challenge-platform/"]'
      );
    } catch (e) { return false; }
  }

  function stop(restore) {
    done = true;
    try { if (mo) mo.disconnect(); } catch (e) {}
    if (!restore) return;
    try {
      if (created && created.parentNode) created.parentNode.removeChild(created);
      else if (original !== null) {
        var m = document.querySelector('meta[name=viewport]');
        if (m) m.content = original;
      }
    } catch (e) {}
  }

  function fix() {
    if (done) return;
    if (isChallenge()) { stop(true); return; }
    var m = document.querySelector('meta[name=viewport]');
    if (!m) {
      if (!document.head) return;
      m = document.createElement('meta');
      m.name = 'viewport';
      created = m;
      document.head.appendChild(m);
    } else if (original === null && m !== created) {
      original = m.content;
    }
    if (m.content !== 'width=1024') m.content = 'width=1024';
  }

  fix();
  if (done) return;
  mo = new MutationObserver(fix);
  mo.observe(document, { childList: true, subtree: true });
  document.addEventListener('DOMContentLoaded', function () {
    fix();
    stop(false);
  });
})();
"""
}
