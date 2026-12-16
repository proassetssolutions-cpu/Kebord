package com.smartstudy.keyboard.ui

import android.annotation.SuppressLint
import android.os.Bundle
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.appcompat.app.AppCompatActivity

/**
 * Demo host page with a contenteditable "editor" and a plain EditText-like textarea
 * inside a WebView — used to verify that the keyboard inserts text correctly into
 * WebView fields and that the paste sanitizer behaves like the TinyMCE patch.
 */
class WebViewDemoActivity : AppCompatActivity() {
    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val web = WebView(this)
        setContentView(web)
        web.settings.javaScriptEnabled = true
        web.webViewClient = WebViewClient()
        web.loadUrl("file:///android_asset/editor_demo.html")
    }
}
