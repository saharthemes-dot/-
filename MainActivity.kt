package com.mymusic.app

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Bundle
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.provider.Settings
import android.provider.MediaStore.Audio.Media
import android.webkit.JavascriptInterface
import android.webkit.WebView
import org.json.JSONArray
import org.json.JSONObject

class MainActivity : Activity() {
    private lateinit var web: WebView

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        window.statusBarColor = Color.parseColor("#2b1d63")
        window.navigationBarColor = Color.parseColor("#140e33")
        web = WebView(this)
        setContentView(web)
        web.setBackgroundColor(Color.parseColor("#140e33"))
        web.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = true
            allowContentAccess = true
            mediaPlaybackRequiresUserGesture = false
            allowFileAccessFromFileURLs = true
            allowUniversalAccessFromFileURLs = true
        }
        web.addJavascriptInterface(Bridge(), "Android")
        // وقتی آهنگ جدید دانلود شد یا به گوشی اضافه شد، لیست خودکار تازه می‌شود
        contentResolver.registerContentObserver(Media.EXTERNAL_CONTENT_URI, true, object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) { refresh() }
        })
        web.loadUrl("file:///android_asset/index.html")
        val need = ArrayList<String>()
        need.add(perm())
        if (Build.VERSION.SDK_INT >= 33) need.add(Manifest.permission.POST_NOTIFICATIONS)
        val missing = need.filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isNotEmpty()) requestPermissions(missing.toTypedArray(), 1)
    }

    private fun perm() = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE

    override fun onResume() { super.onResume(); refresh() }

    private fun refresh() { if (::web.isInitialized) web.evaluateJavascript("window.onSongsReady&&onSongsReady()", null) }

    override fun onRequestPermissionsResult(c: Int, p: Array<out String>, r: IntArray) {
        super.onRequestPermissionsResult(c, p, r)
        refresh()
    }

    // نگه‌داشتن پخش وقتی برنامه مینیمایز یا صفحه قفل می‌شود
    override fun onPause() { super.onPause(); web.onResume(); web.resumeTimers() }

    override fun onBackPressed() { web.evaluateJavascript("(function(){var n=document.getElementById('np');if(n.classList.contains('open')){n.classList.remove('open');return 1}return 0})()") { if (it != "1") moveTaskToBack(true) } }

    private val audioExt = Regex("\\.(mp3|m4a|aac|ogg|opus|wav|flac|wma|amr)$", RegexOption.IGNORE_CASE)

    private fun scanDir(d: java.io.File, out: JSONArray, depth: Int) {
        if (depth > 6) return
        val list = d.listFiles() ?: return
        for (f in list) {
            if (f.isDirectory) {
                if (f.name != "Android" && !f.name.startsWith(".")) scanDir(f, out, depth + 1)
            } else if (audioExt.containsMatchIn(f.name) && f.length() > 100000) {
                out.put(JSONObject().put("title", f.nameWithoutExtension).put("artist", "").put("path", f.absolutePath))
            }
        }
    }

    inner class Bridge {
        @JavascriptInterface
        fun songs(): String {
            dbg = ""
            val out = JSONArray()
            val filter = "(${Media.IS_MUSIC} != 0 OR ${Media.DURATION} > 60000) AND ${Media.IS_RINGTONE} = 0 AND ${Media.IS_NOTIFICATION} = 0 AND ${Media.IS_ALARM} = 0"
            for ((i, sel) in arrayOf<String?>(filter, null).withIndex()) {
                try {
                    val c = contentResolver.query(Media.EXTERNAL_CONTENT_URI, arrayOf(Media.TITLE, Media.ARTIST, Media.DATA), sel, null, null)
                    if (c == null) {
                        dbg += "q$i=null "
                    } else {
                        c.use {
                            while (it.moveToNext()) {
                                val path = it.getString(2) ?: continue
                                val artist = it.getString(1) ?: ""
                                out.put(JSONObject().put("title", it.getString(0) ?: "").put("artist", if (artist == "<unknown>") "" else artist).put("path", path))
                            }
                        }
                        dbg += "q$i=${out.length()} "
                    }
                } catch (e: Exception) {
                    dbg += "q$i:${e.javaClass.simpleName} ${e.message} "
                }
                if (out.length() > 0) break
            }
            if (out.length() == 0) {
                try {
                    scanDir(Environment.getExternalStorageDirectory(), out, 0)
                    dbg += "fs=${out.length()} "
                } catch (e: Exception) {
                    dbg += "fs:${e.javaClass.simpleName} "
                }
            }
            return out.toString()
        }

        private var dbg = ""

        @JavascriptInterface
        fun debug(): String = dbg

        @JavascriptInterface
        fun hasPermission(): Boolean = checkSelfPermission(perm()) == PackageManager.PERMISSION_GRANTED

        @JavascriptInterface
        fun askPermission() { runOnUiThread { requestPermissions(arrayOf(perm()), 1) } }

        @JavascriptInterface
        fun openSettings() { runOnUiThread { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + packageName))) } }

        @JavascriptInterface
        fun keepAlive(on: Boolean) {
            val i = Intent(this@MainActivity, KeepAliveService::class.java)
            if (on) startForegroundService(i) else stopService(i)
        }
    }
}
