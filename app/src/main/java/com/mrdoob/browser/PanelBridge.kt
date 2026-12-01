package com.mrdoob.browser

import org.json.JSONObject

private const val TAG = "PanelBridge"

class PanelBridge(
    private val onFetchBlob: (String) -> Unit,
    private val onFetchImage: (String, String) -> Unit,
    private val onSaveImage: (String, String, String) -> Unit,
    private val onEval: (String, String) -> Unit,
    private val onHarMenu: () -> Unit,
    private val onHarOpen: (JSONObject) -> Unit,
    private val onCopy: (String) -> Unit,
    private val onShare: (String, String) -> Unit,
    private val onBlock: (String) -> Unit,
    private val onPref: (String, String) -> Unit,
    private val onReplay: (String, JSONObject) -> Unit,
    private val onDevTools: (JSONObject) -> Unit
) : JsonMessageBridge(TAG) {

    companion object {
        const val JS_OBJECT_NAME = "AndroidPanel"
    }

    override fun onMessage(obj: JSONObject) {
        when (obj.optString("type")) {
            "fetch-blob" -> onFetchBlob(obj.optString("requestId"))
            "fetch-image" -> onFetchImage(obj.optString("key"), obj.optString("url"))
            "save-image" -> onSaveImage(obj.optString("name"), obj.optString("url"), obj.optString("dataUrl"))
            "eval" -> onEval(obj.optString("evalId"), obj.optString("source"))
            "har-menu" -> onHarMenu()
            "har-open" -> onHarOpen(obj)
            "copy" -> onCopy(obj.optString("text"))
            "share" -> onShare(obj.optString("title"), obj.optString("text"))
            "block" -> onBlock(obj.optString("pattern"))
            "pref" -> onPref(obj.optString("key"), obj.optString("value"))
            "replay" -> onReplay(obj.optString("id"), obj)
            "devtools" -> onDevTools(obj)
        }
    }
}
