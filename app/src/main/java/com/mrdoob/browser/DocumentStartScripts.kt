package com.mrdoob.browser

import android.content.Context

/** Scripts injected at document start in every frame, joined into one bundle. */
object DocumentStartScripts {

    private const val PRELUDE = "native-prelude.js"

    private val ASSETS = listOf(
        "network-shim.js",
        "devtools-probe.js",
        "nav-guard.js",
        "orientation-shim.js",
        "console-shim.js",
    )

    /**
     * Frames the bundle must not touch at all. Cloudflare's challenge runs in a challenges.cloudflare.com frame and
     * (like the challenge page itself, which carries __cf_chl_* in its address while it is being solved) fails when
     * built-ins such as fetch, XMLHttpRequest or console have been replaced.
     */
    private const val GUARD_OPEN = "(function(){try{" +
        "var h=location.hostname||'';" +
        "if(h==='challenges.cloudflare.com'||/\\.cloudflare\\.com\$/.test(h))return;" +
        "if(location.search.indexOf('__cf_chl_')!==-1)return;" +
        "if(window.AndroidDevTools&&AndroidDevTools.cf&&AndroidDevTools.cf())return;" +
        "}catch(e){}\n"
    private const val GUARD_CLOSE = "\n})();"

    @Volatile
    private var cached: String? = null

    fun load(context: Context): String {
        cached?.let { return it }
        fun read(path: String) = context.assets.open(path).bufferedReader().use { it.readText() }
        val joined = ASSETS.joinToString(separator = ";\n") { read(it) }
        val wrapped = GUARD_OPEN + read(PRELUDE) + ";\n" + joined + GUARD_CLOSE
        cached = wrapped
        return wrapped
    }
}
