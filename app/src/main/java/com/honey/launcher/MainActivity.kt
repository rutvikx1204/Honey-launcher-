package com.honey.launcher

import android.annotation.SuppressLint
import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.hardware.camera2.CameraManager
import android.os.BatteryManager
import android.os.Bundle
import android.provider.Settings
import android.util.Base64
import android.webkit.JavascriptInterface
import android.webkit.WebView
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream

class MainActivity : Activity() {
    private lateinit var web: WebView
    private var wasOff = false
    private var torchOn = false

    private val rx = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            if (i.action == Intent.ACTION_SCREEN_OFF) wasOff = true
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        window.statusBarColor = Color.BLACK
        window.navigationBarColor = Color.BLACK
        web = WebView(this)
        web.setBackgroundColor(Color.BLACK)
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.overScrollMode = WebView.OVER_SCROLL_NEVER
        web.addJavascriptInterface(Bridge(), "Android")
        setContentView(web)
        web.loadUrl("file:///android_asset/index.html")
        registerReceiver(rx, IntentFilter(Intent.ACTION_SCREEN_OFF))
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        showScreen()
    }

    override fun onResume() {
        super.onResume()
        if (wasOff) showScreen()
    }

    private fun showScreen() {
        val js = if (wasOff) "go('lock')" else "go('home')"
        wasOff = false
        web.evaluateJavascript(js, null)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        web.evaluateJavascript("onBack()", null)
    }

    override fun onDestroy() {
        try { unregisterReceiver(rx) } catch (_: Exception) {}
        super.onDestroy()
    }

    private fun iconB64(d: Drawable): String {
        val s = 84
        val bm = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val c = Canvas(bm)
        d.setBounds(0, 0, s, s)
        d.draw(c)
        val os = ByteArrayOutputStream()
        bm.compress(Bitmap.CompressFormat.PNG, 100, os)
        return Base64.encodeToString(os.toByteArray(), Base64.NO_WRAP)
    }

    inner class Bridge {
        @JavascriptInterface
        fun launch(pkg: String) {
            runOnUiThread {
                packageManager.getLaunchIntentForPackage(pkg)?.let { startActivity(it) }
            }
        }

        @JavascriptInterface
        fun battery(): Int {
            val bm = getSystemService(BATTERY_SERVICE) as BatteryManager
            return bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        }

        @JavascriptInterface
        fun sys(k: String) {
            runOnUiThread {
                try {
                    when (k) {
                        "wifi" -> startActivity(Intent(Settings.ACTION_WIFI_SETTINGS))
                        "bt" -> startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
                        "data" -> startActivity(Intent(Settings.ACTION_WIRELESS_SETTINGS))
                        "torch" -> {
                            torchOn = !torchOn
                            val cm = getSystemService(CAMERA_SERVICE) as CameraManager
                            cm.setTorchMode(cm.cameraIdList[0], torchOn)
                        }
                    }
                } catch (_: Exception) {}
            }
        }

        @JavascriptInterface
        fun apps() {
            Thread {
                val pm = packageManager
                val q = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                val arr = JSONArray()
                for (r in pm.queryIntentActivities(q, 0)) {
                    if (r.activityInfo.packageName == packageName) continue
                    val o = JSONObject()
                    o.put("n", r.loadLabel(pm).toString())
                    o.put("p", r.activityInfo.packageName)
                    o.put("i", iconB64(r.loadIcon(pm)))
                    arr.put(o)
                }
                runOnUiThread { web.evaluateJavascript("setApps($arr)", null) }
            }.start()
        }
    }
}
