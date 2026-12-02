package com.gymapp.feature.intelligence

import android.annotation.SuppressLint
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.ConsoleMessage
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.WebViewAssetLoader
import com.gymapp.data.remote.dto.MuscleMapNodeDto
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.json.JSONObject

private const val ANATOMY_INDEX_URL = "https://appassets.androidplatform.net/assets/anatomy/index.html"

@Serializable
private data class JsMuscleStatePayload(
    val muscle_group_slug: String,
    val side: String,
    val visual_state: String,
)

private class AnatomyJsBridge(
    private val onReady: (meshCount: Int) -> Unit,
    private val onTap: (TappedMeshEvent) -> Unit,
    private val onClear: () -> Unit,
    private val onError: (String) -> Unit,
) {
    private val mainHandler = Handler(Looper.getMainLooper())

    @JavascriptInterface
    fun onModelReady(rawJson: String) {
        val count = runCatching { JSONObject(rawJson).optInt("meshCount", 0) }.getOrDefault(0)
        mainHandler.post { onReady(count) }
    }

    @JavascriptInterface
    fun onMeshTapped(rawJson: String) {
        val event = runCatching {
            val obj = JSONObject(rawJson)
            val groups = mutableListOf<String>()
            val gArr = obj.optJSONArray("canonicalGroups")
            if (gArr != null) {
                for (i in 0 until gArr.length()) groups += gArr.getString(i)
            }
            val parents = mutableListOf<String>()
            val pArr = obj.optJSONArray("parentGroups")
            if (pArr != null) {
                for (i in 0 until pArr.length()) parents += pArr.getString(i)
            }
            val slugs = mutableListOf<String>()
            val sArr = obj.optJSONArray("backendMuscleSlugs")
            if (sArr != null) {
                for (i in 0 until sArr.length()) slugs += sArr.getString(i)
            }
            TappedMeshEvent(
                meshName = obj.getString("meshName"),
                side = obj.optString("side", "both"),
                canonicalGroups = groups,
                parentGroups = parents,
                backendMuscleSlugs = slugs,
                subMuscleLabel = obj.optString("subMuscleLabel", obj.getString("meshName")),
            )
        }.getOrNull() ?: return
        mainHandler.post { onTap(event) }
    }

    @JavascriptInterface
    fun onSelectionCleared(@Suppress("UNUSED_PARAMETER") rawJson: String) {
        mainHandler.post { onClear() }
    }

    @JavascriptInterface
    fun onViewerError(message: String) {
        mainHandler.post { onError(message) }
    }
}

@SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
@Composable
fun AnatomyWebView3D(
    isDarkTheme: Boolean,
    cameraView: AnatomyCameraView,
    selectedGroupSlug: String?,
    selectedSide: BilateralSideFilter,
    selectedMeshName: String?,
    muscleNodes: List<MuscleMapNodeDto>,
    onModelReady: (Int) -> Unit,
    onMeshTapped: (TappedMeshEvent) -> Unit,
    onSelectionCleared: () -> Unit,
    onViewerError: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var isModelLoaded by remember { mutableStateOf(false) }

    val readyCb by rememberUpdatedState(onModelReady)
    val tapCb by rememberUpdatedState(onMeshTapped)
    val clearCb by rememberUpdatedState(onSelectionCleared)
    val errorCb by rememberUpdatedState(onViewerError)

    val assetLoader = remember(context) {
        WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(context))
            .build()
    }

    val jsJson = remember { Json { ignoreUnknownKeys = true } }

    // Synchronize Dark/Light canvas theme without reloading the GLB
    LaunchedEffect(isModelLoaded, isDarkTheme) {
        if (!isModelLoaded) return@LaunchedEffect
        val bgColor = if (isDarkTheme) "#0B0D12" else "#EEF2F8"
        webViewRef?.setBackgroundColor(android.graphics.Color.parseColor(bgColor))
        webViewRef?.evaluateJavascript("window.AnatomyViewer && window.AnatomyViewer.setTheme($isDarkTheme);", null)
    }

    // Synchronize camera view WITHOUT reloading the GLB or resetting selection state
    LaunchedEffect(isModelLoaded, cameraView) {
        if (!isModelLoaded) return@LaunchedEffect
        val v = if (cameraView == AnatomyCameraView.BACK) "back" else "front"
        webViewRef?.evaluateJavascript("window.AnatomyViewer && window.AnatomyViewer.setCameraView('$v');", null)
    }

    // Synchronize stimulus/recovery visual states
    LaunchedEffect(isModelLoaded, muscleNodes) {
        if (!isModelLoaded || muscleNodes.isEmpty()) return@LaunchedEffect
        val payload = jsJson.encodeToString(
            muscleNodes.map {
                JsMuscleStatePayload(
                    muscle_group_slug = it.muscleGroupSlug,
                    side = it.side,
                    visual_state = it.visualState,
                )
            }
        )
        webViewRef?.evaluateJavascript("window.AnatomyViewer && window.AnatomyViewer.applyMuscleStates($payload);", null)
    }

    // Synchronize parent/sub-muscle + L/R/Both selection highlight
    LaunchedEffect(isModelLoaded, selectedGroupSlug, selectedSide, selectedMeshName) {
        if (!isModelLoaded) return@LaunchedEffect
        val argObj = JSONObject().apply {
            put("groupSlug", selectedGroupSlug ?: JSONObject.NULL)
            put("side", selectedSide.apiValue)
            put("meshName", selectedMeshName ?: JSONObject.NULL)
            put("focusCamera", false)
        }
        webViewRef?.evaluateJavascript("window.AnatomyViewer && window.AnatomyViewer.select($argObj);", null)
    }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.destroy()
            webViewRef = null
        }
    }

    AndroidView(
        factory = { ctx ->
            WebView(ctx).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                )
                setLayerType(View.LAYER_TYPE_HARDWARE, null)
                setBackgroundColor(android.graphics.Color.parseColor(if (isDarkTheme) "#0B0D12" else "#EEF2F8"))
                settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    allowFileAccess = false
                    allowContentAccess = false
                    cacheMode = WebSettings.LOAD_DEFAULT
                    builtInZoomControls = false
                    displayZoomControls = false
                }
                addJavascriptInterface(
                    AnatomyJsBridge(
                        onReady = { count ->
                            isModelLoaded = true
                            readyCb(count)
                        },
                        onTap = { ev -> tapCb(ev) },
                        onClear = { clearCb() },
                        onError = { err -> errorCb(err) },
                    ),
                    "AndroidBridge",
                )
                webChromeClient = object : WebChromeClient() {
                    override fun onConsoleMessage(consoleMessage: ConsoleMessage): Boolean {
                        if (consoleMessage.messageLevel() == ConsoleMessage.MessageLevel.ERROR) {
                            errorCb(consoleMessage.message())
                        }
                        return true
                    }
                }
                webViewClient = object : WebViewClient() {
                    override fun shouldInterceptRequest(
                        view: WebView?,
                        request: WebResourceRequest,
                    ): WebResourceResponse? = assetLoader.shouldInterceptRequest(request.url)
                }
                // Prevent parent LazyColumn from stealing touch gestures while rotating 3D model
                setOnTouchListener { v, event ->
                    when (event.actionMasked) {
                        MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> v.parent?.requestDisallowInterceptTouchEvent(true)
                        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> v.parent?.requestDisallowInterceptTouchEvent(false)
                    }
                    false
                }
                webViewRef = this
                loadUrl(ANATOMY_INDEX_URL)
            }
        },
        modifier = modifier,
    )
}
