package br.com.palavras

import android.Manifest
import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Base64
import android.view.WindowManager
import android.webkit.JavascriptInterface
import android.webkit.PermissionRequest
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.webkit.WebViewAssetLoader
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var webView: WebView
    private lateinit var dlDir: File

    private var fileCallback: ValueCallback<Array<Uri>>? = null
    private var pendingPermission: PermissionRequest? = null

    private var tts: TextToSpeech? = null
    private var ttsReady: Boolean = false

    private var saveStream: OutputStream? = null
    private var saveDesc: String = ""

    private val fileLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val cb = fileCallback
        fileCallback = null
        cb?.onReceiveValue(
            WebChromeClient.FileChooserParams.parseResult(result.resultCode, result.data)
        )
    }

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        val req = pendingPermission
        pendingPermission = null
        if (req != null) {
            grantAvailable(req)
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        webView = WebView(this)
        setContentView(webView)
        hideSystemBars()
        initTts()

        dlDir = File(filesDir, "dl")
        dlDir.mkdirs()

        val loader = WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(this))
            .addPathHandler("/dl/", WebViewAssetLoader.InternalStoragePathHandler(this, dlDir))
            .build()

        webView.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(
                view: WebView?,
                request: WebResourceRequest?
            ): WebResourceResponse? {
                if (request == null) return null
                return loader.shouldInterceptRequest(request.url)
            }
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onPermissionRequest(request: PermissionRequest?) {
                if (request == null) return
                runOnUiThread { handlePermission(request) }
            }

            override fun onShowFileChooser(
                webView: WebView?,
                filePathCallback: ValueCallback<Array<Uri>>?,
                fileChooserParams: FileChooserParams?
            ): Boolean {
                if (filePathCallback == null || fileChooserParams == null) return false
                fileCallback?.onReceiveValue(null)
                fileCallback = filePathCallback
                return try {
                    fileLauncher.launch(fileChooserParams.createIntent())
                    true
                } catch (e: Exception) {
                    fileCallback = null
                    filePathCallback.onReceiveValue(null)
                    false
                }
            }
        }

        val settings = webView.settings
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.mediaPlaybackRequiresUserGesture = false
        settings.allowFileAccess = false
        settings.allowContentAccess = false

        webView.addJavascriptInterface(Bridge(), "Android")

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                webView.evaluateJavascript(
                    "(window.__onBack && window.__onBack()) === true"
                ) { value ->
                    if (value != "true") {
                        finish()
                    }
                }
            }
        })

        webView.loadUrl("https://appassets.androidplatform.net/assets/index.html")
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    override fun onResume() {
        super.onResume()
        webView.onResume()
    }

    override fun onPause() {
        webView.onPause()
        super.onPause()
    }

    override fun onDestroy() {
        tts?.stop()
        tts?.shutdown()
        tts = null
        try {
            saveStream?.close()
        } catch (e: Exception) {
            // ignorado
        }
        webView.destroy()
        super.onDestroy()
    }

    private fun hideSystemBars() {
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.hide(WindowInsetsCompat.Type.systemBars())
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    }

    private fun js(code: String) {
        webView.post { webView.evaluateJavascript(code, null) }
    }

    private fun hasPerm(permission: String): Boolean {
        return ContextCompat.checkSelfPermission(this, permission) ==
            PackageManager.PERMISSION_GRANTED
    }

    private fun handlePermission(request: PermissionRequest) {
        val needed = ArrayList<String>()
        for (r in request.resources) {
            if (r == PermissionRequest.RESOURCE_AUDIO_CAPTURE && !hasPerm(Manifest.permission.RECORD_AUDIO)) {
                needed.add(Manifest.permission.RECORD_AUDIO)
            }
            if (r == PermissionRequest.RESOURCE_VIDEO_CAPTURE && !hasPerm(Manifest.permission.CAMERA)) {
                needed.add(Manifest.permission.CAMERA)
            }
        }
        if (needed.isEmpty()) {
            grantAvailable(request)
        } else {
            pendingPermission?.deny()
            pendingPermission = request
            permissionLauncher.launch(needed.toTypedArray())
        }
    }

    private fun grantAvailable(request: PermissionRequest) {
        val granted = ArrayList<String>()
        for (r in request.resources) {
            if (r == PermissionRequest.RESOURCE_AUDIO_CAPTURE && hasPerm(Manifest.permission.RECORD_AUDIO)) {
                granted.add(r)
            }
            if (r == PermissionRequest.RESOURCE_VIDEO_CAPTURE && hasPerm(Manifest.permission.CAMERA)) {
                granted.add(r)
            }
        }
        if (granted.isEmpty()) {
            request.deny()
        } else {
            request.grant(granted.toTypedArray())
        }
    }

    private fun initTts() {
        tts = TextToSpeech(this) { status ->
            val engine = tts
            if (status == TextToSpeech.SUCCESS && engine != null) {
                val locale = Locale.Builder().setLanguage("pt").setRegion("BR").build()
                val result = engine.setLanguage(locale)
                ttsReady = result != TextToSpeech.LANG_MISSING_DATA &&
                    result != TextToSpeech.LANG_NOT_SUPPORTED
                engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        js("window.__ttsStart && window.__ttsStart()")
                    }

                    override fun onDone(utteranceId: String?) {
                        js("window.__ttsDone && window.__ttsDone()")
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        js("window.__ttsDone && window.__ttsDone()")
                    }
                })
            }
        }
    }

    private fun doSpeak(text: String, rate: Float) {
        val engine = tts
        if (engine == null || !ttsReady) {
            js("window.__ttsDone && window.__ttsDone()")
            return
        }
        engine.setSpeechRate(rate)
        val r = engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "palavra")
        if (r != TextToSpeech.SUCCESS) {
            js("window.__ttsDone && window.__ttsDone()")
        }
    }

    /** Funções chamadas pelo JavaScript da página (objeto global "Android"). */
    inner class Bridge {

        @JavascriptInterface
        fun speak(text: String, rate: Double) {
            runOnUiThread { doSpeak(text, rate.toFloat()) }
        }

        @JavascriptInterface
        fun stopSpeak() {
            runOnUiThread { tts?.stop() }
        }

        /** Baixa [url] para uma pasta interna; a página lê o arquivo em /dl/[id]. */
        @JavascriptInterface
        fun download(id: String, url: String) {
            val safeId = id.replace(Regex("[^A-Za-z0-9]"), "")
            Thread {
                var ok = false
                var mime = ""
                try {
                    if (!url.startsWith("https://")) {
                        throw IOException("somente links https")
                    }
                    val conn = URL(url).openConnection() as HttpURLConnection
                    conn.connectTimeout = 20000
                    conn.readTimeout = 30000
                    conn.setRequestProperty("User-Agent", "PalavrasApp/1.0 (aplicativo educacional offline)")
                    val code = conn.responseCode
                    if (code < 200 || code > 299) {
                        throw IOException("HTTP $code")
                    }
                    val contentType: String? = conn.contentType
                    if (contentType != null) {
                        mime = contentType.substringBefore(';').trim().replace(Regex("[^A-Za-z0-9/.+-]"), "")
                    }
                    val target = File(dlDir, safeId)
                    conn.inputStream.use { input ->
                        FileOutputStream(target).use { output ->
                            val buffer = ByteArray(16 * 1024)
                            var total = 0L
                            while (true) {
                                val n = input.read(buffer)
                                if (n < 0) break
                                total += n
                                if (total > MAX_DOWNLOAD_BYTES) {
                                    throw IOException("arquivo grande demais")
                                }
                                output.write(buffer, 0, n)
                            }
                        }
                    }
                    ok = true
                } catch (e: Exception) {
                    File(dlDir, safeId).delete()
                }
                js("window.__dlDone && window.__dlDone('$safeId', $ok, '$mime')")
            }.start()
        }

        @JavascriptInterface
        fun deleteDl(id: String) {
            val safeId = id.replace(Regex("[^A-Za-z0-9]"), "")
            File(dlDir, safeId).delete()
        }

        @JavascriptInterface
        fun beginSave(name: String, mime: String): Boolean {
            return try {
                saveStream?.close()
                saveStream = null
                val safeName = name.replace(Regex("[^A-Za-z0-9._-]"), "_")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val values = ContentValues()
                    values.put(MediaStore.Downloads.DISPLAY_NAME, safeName)
                    values.put(MediaStore.Downloads.MIME_TYPE, mime)
                    values.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                    val uri = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    if (uri == null) {
                        false
                    } else {
                        saveStream = contentResolver.openOutputStream(uri)
                        saveDesc = "Downloads/$safeName"
                        saveStream != null
                    }
                } else {
                    val dir = getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
                    if (dir == null) {
                        false
                    } else {
                        dir.mkdirs()
                        val f = File(dir, safeName)
                        saveStream = FileOutputStream(f)
                        saveDesc = f.absolutePath
                        true
                    }
                }
            } catch (e: Exception) {
                false
            }
        }

        @JavascriptInterface
        fun writeChunk(base64: String): Boolean {
            return try {
                val stream = saveStream
                if (stream == null) {
                    false
                } else {
                    stream.write(Base64.decode(base64, Base64.DEFAULT))
                    true
                }
            } catch (e: Exception) {
                false
            }
        }

        @JavascriptInterface
        fun endSave(): String {
            try {
                saveStream?.flush()
                saveStream?.close()
            } catch (e: Exception) {
                // ignorado
            }
            saveStream = null
            return saveDesc
        }
    }

    companion object {
        private const val MAX_DOWNLOAD_BYTES = 80L * 1024L * 1024L
    }
}
