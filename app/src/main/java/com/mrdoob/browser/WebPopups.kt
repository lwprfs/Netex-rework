package com.mrdoob.browser

import android.Manifest
import android.net.Uri
import android.view.ViewGroup
import android.webkit.GeolocationPermissions
import android.webkit.JsPromptResult
import android.webkit.JsResult
import android.webkit.PermissionRequest
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.widget.EditText
import android.widget.FrameLayout
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.dialog.MaterialAlertDialogBuilder

/**
 * The pop-ups a page can ask WebView for: alert / confirm / prompt, the file picker, camera and microphone, and
 * location. WebView shows none of these by itself; without a handler the page just sees "cancelled", which is why
 * logins, "Are you sure?" buttons and uploads did nothing.
 *
 * Create it once while the activity is being created (it registers activity-result launchers).
 */
class WebPopups(private val activity: AppCompatActivity) {

    private fun gone(): Boolean = activity.isFinishing || activity.isDestroyed

    private fun titleFor(url: String?): String =
        NavPolicy.hostOf(url)?.let { "$it says" } ?: "This page says"

    // --- alert / confirm / prompt / leave-page ---------------------------------------------------------------

    fun alert(url: String?, message: String?, result: JsResult) {
        if (gone()) { result.cancel(); return }
        MaterialAlertDialogBuilder(activity)
            .setTitle(titleFor(url))
            .setMessage(message.orEmpty())
            .setPositiveButton(android.R.string.ok) { _, _ -> result.confirm() }
            .setOnCancelListener { result.cancel() }
            .show()
    }

    fun confirm(url: String?, message: String?, result: JsResult) {
        if (gone()) { result.cancel(); return }
        MaterialAlertDialogBuilder(activity)
            .setTitle(titleFor(url))
            .setMessage(message.orEmpty())
            .setPositiveButton(android.R.string.ok) { _, _ -> result.confirm() }
            .setNegativeButton(android.R.string.cancel) { _, _ -> result.cancel() }
            .setOnCancelListener { result.cancel() }
            .show()
    }

    fun prompt(url: String?, message: String?, defaultValue: String?, result: JsPromptResult) {
        if (gone()) { result.cancel(); return }
        val input = EditText(activity)
        input.setText(defaultValue.orEmpty())
        input.setSingleLine(true)
        input.setSelection(input.text.length)
        val pad = (20 * activity.resources.displayMetrics.density).toInt()
        val box = FrameLayout(activity)
        box.setPadding(pad, pad / 2, pad, 0)
        box.addView(
            input,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )
        MaterialAlertDialogBuilder(activity)
            .setTitle(titleFor(url))
            .setMessage(message.orEmpty())
            .setView(box)
            .setPositiveButton(android.R.string.ok) { _, _ -> result.confirm(input.text.toString()) }
            .setNegativeButton(android.R.string.cancel) { _, _ -> result.cancel() }
            .setOnCancelListener { result.cancel() }
            .show()
    }

    // --- file picker (<input type="file">) ------------------------------------------------------------------

    private var fileCallback: ValueCallback<Array<Uri>>? = null

    private val fileLauncher = activity.registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        val cb = fileCallback
        fileCallback = null
        cb?.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(res.resultCode, res.data))
    }

    fun chooseFile(callback: ValueCallback<Array<Uri>>, params: WebChromeClient.FileChooserParams): Boolean {
        fileCallback?.onReceiveValue(null)
        fileCallback = callback
        return try {
            fileLauncher.launch(params.createIntent())
            true
        } catch (e: Exception) {
            fileCallback = null
            callback.onReceiveValue(null)
            false
        }
    }

    // --- camera / microphone --------------------------------------------------------------------------------

    private var pendingPermission: PermissionRequest? = null
    private var pendingResources: List<String> = emptyList()

    private val permissionLauncher = activity.registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted ->
        val req = pendingPermission
        pendingPermission = null
        if (req != null) {
            val ok = pendingResources.filter { r ->
                when (r) {
                    PermissionRequest.RESOURCE_VIDEO_CAPTURE -> granted[Manifest.permission.CAMERA] == true
                    PermissionRequest.RESOURCE_AUDIO_CAPTURE -> granted[Manifest.permission.RECORD_AUDIO] == true
                    else -> true
                }
            }
            if (ok.none { it == PermissionRequest.RESOURCE_VIDEO_CAPTURE || it == PermissionRequest.RESOURCE_AUDIO_CAPTURE }) {
                req.deny()
            } else {
                req.grant(ok.toTypedArray())
            }
        }
    }

    fun permissionRequest(request: PermissionRequest) {
        activity.runOnUiThread { handlePermission(request) }
    }

    private fun handlePermission(request: PermissionRequest) {
        if (gone()) { request.deny(); return }
        val wanted = request.resources.toList()
        val media = wanted.filter {
            it == PermissionRequest.RESOURCE_VIDEO_CAPTURE || it == PermissionRequest.RESOURCE_AUDIO_CAPTURE
        }
        val drm = wanted.filter { it == PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID }
        if (media.isEmpty()) {
            // Protected-media (DRM video) is harmless and needed for playback; anything else is refused.
            if (drm.isEmpty()) request.deny() else request.grant(drm.toTypedArray())
            return
        }
        val origin = request.origin.toString()
        val host = NavPolicy.hostOf(origin) ?: origin
        val what = media.joinToString(" and ") {
            if (it == PermissionRequest.RESOURCE_VIDEO_CAPTURE) "camera" else "microphone"
        }
        MaterialAlertDialogBuilder(activity)
            .setTitle("Allow $host to use your $what?")
            .setPositiveButton("Allow") { _, _ ->
                pendingPermission?.deny()
                pendingPermission = request
                pendingResources = media + drm
                permissionLauncher.launch(
                    media.map {
                        if (it == PermissionRequest.RESOURCE_VIDEO_CAPTURE) Manifest.permission.CAMERA
                        else Manifest.permission.RECORD_AUDIO
                    }.toTypedArray()
                )
            }
            .setNegativeButton("Block") { _, _ -> request.deny() }
            .setOnCancelListener { request.deny() }
            .show()
    }

    // --- location -------------------------------------------------------------------------------------------

    private var geoOrigin: String? = null
    private var geoCallback: GeolocationPermissions.Callback? = null

    private val geoLauncher = activity.registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted ->
        val cb = geoCallback
        val origin = geoOrigin
        geoCallback = null
        geoOrigin = null
        if (cb != null && origin != null) cb.invoke(origin, granted.values.any { it }, false)
    }

    fun geolocation(origin: String?, callback: GeolocationPermissions.Callback?) {
        if (origin == null || callback == null) return
        if (gone()) { callback.invoke(origin, false, false); return }
        val host = NavPolicy.hostOf(origin) ?: origin
        MaterialAlertDialogBuilder(activity)
            .setTitle("Allow $host to use your location?")
            .setPositiveButton("Allow") { _, _ ->
                geoCallback?.invoke(geoOrigin ?: origin, false, false)
                geoCallback = callback
                geoOrigin = origin
                geoLauncher.launch(
                    arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
                )
            }
            .setNegativeButton("Block") { _, _ -> callback.invoke(origin, false, false) }
            .setOnCancelListener { callback.invoke(origin, false, false) }
            .show()
    }
}
