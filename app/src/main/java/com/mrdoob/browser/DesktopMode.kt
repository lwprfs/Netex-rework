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

    /** Chrome for Android, phone: the user agent Chrome sends (frozen OS/model fields, real Chrome major version). */
    fun mobileUserAgent(stockUa: String): String {
        val major = chromeFullVersion(stockUa).substringBefore('.')
        return "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/$major.0.0.0 Mobile Safari/537.36"
    }

    /**
     * Desktop-site user agent: exactly the phone identity above minus the "Mobile" token (what Chrome sends on an
     * Android tablet). It deliberately does NOT claim "X11; Linux x86_64". Inside Cloudflare's Turnstile frame the
     * page still reports what the device really is (navigator.platform "Linux armv8l", touch points, ARM GPU, CPU
     * architecture), and Turnstile compares all of that with the user agent: an x86 Linux claim on an ARM Android
     * phone fails the check without ever showing "Verify you are human", whatever the client hints say. Staying
     * Android keeps every signal consistent, and the desktop layout comes from the missing "Mobile" token plus the
     * 1024px viewport script.
     */
    fun userAgent(stockUa: String): String {
        val major = chromeFullVersion(stockUa).substringBefore('.')
        return "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/$major.0.0.0 Safari/537.36"
    }

    /**
     * The brand list Chrome sends (sec-ch-ua / navigator.userAgentData.brands) for a major version: a GREASE brand
     * plus "Chromium" and "Google Chrome", with spelling, version and position derived from the major version by
     * Chrome's own algorithm. Returns (brand, majorVersion, fullVersion).
     */
    fun brandList(major: String, full: String): List<Triple<String, String, String>> {
        val seed = major.toIntOrNull() ?: 0
        val chars = listOf(" ", "(", ":", "-", ".", "/", ")", ";", "=", "?", "_")
        val versions = listOf("8", "99", "24")
        val grease = Triple(
            "Not" + chars[seed % chars.size] + "A" + chars[(seed + 1) % chars.size] + "Brand",
            versions[seed % versions.size],
            versions[seed % versions.size] + ".0.0.0"
        )
        val orders = listOf(
            intArrayOf(0, 1, 2), intArrayOf(0, 2, 1), intArrayOf(1, 0, 2),
            intArrayOf(1, 2, 0), intArrayOf(2, 0, 1), intArrayOf(2, 1, 0)
        )
        val order = orders[seed % orders.size]
        val out = arrayOfNulls<Triple<String, String, String>>(3)
        out[order[0]] = grease
        out[order[1]] = Triple("Chromium", major, full)
        out[order[2]] = Triple("Google Chrome", major, full)
        return out.map { it!! }
    }

    /**
     * Pins the layout viewport to 1024px in desktop mode.
     * It stays away from Cloudflare completely: on a full-page challenge ("Just a moment...") and on any page that
     * loads the Turnstile "Verify you are human" widget (a script or frame from challenges.cloudflare.com, or a
     * .cf-turnstile element, even one added long after the page loaded, as login pages do) it puts the page's own
     * viewport back and stops watching. (Cloudflare's harmless /cdn-cgi/challenge-platform/scripts/jsd/ script that
     * sits on most Cloudflare sites is NOT a challenge and must not switch desktop mode off.) The widget must see the page exactly as a normal mobile load would.
     */
    const val VIEWPORT_SCRIPT = """
(function () {
  if (window !== window.top) return;
  var created = null, original = null, done = false, pinning = true, mo = null;
  var CF = 'script[src*="challenges.cloudflare.com"], iframe[src*="challenges.cloudflare.com"], .cf-turnstile';

  function isChallenge() {
    try {
      if (location.search.indexOf('__cf_chl_') !== -1) return true;
      if (window._cf_chl_opt || window.turnstile) return true;
      if (/^(just a moment|attention required|checking your browser)/i.test(document.title || '')) return true;
      return !!document.querySelector(
        '#challenge-form, #challenge-running, #cf-challenge-running, #challenge-stage, ' +
        'script[src*="/cdn-cgi/challenge-platform/h/"][src*="/orchestrate/"], ' + CF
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

  function pin() {
    if (done || !pinning) return;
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

  function hasCloudflare(records) {
    for (var i = 0; i < records.length; i++) {
      var added = records[i].addedNodes;
      for (var j = 0; j < added.length; j++) {
        var n = added[j];
        if (n.nodeType !== 1) continue;
        try { if ((n.matches && n.matches(CF)) || (n.querySelector && n.querySelector(CF))) return true; } catch (e) {}
      }
    }
    return false;
  }

  if (isChallenge()) return;
  pin();
  mo = new MutationObserver(function (records) {
    if (done) return;
    if (hasCloudflare(records) || (pinning && isChallenge())) { stop(true); return; }
    pin();
  });
  mo.observe(document, { childList: true, subtree: true });
  // After the page has been built the viewport is left alone; the observer only keeps watching for a late widget.
  document.addEventListener('DOMContentLoaded', function () { pinning = false; });
})();
"""
}
