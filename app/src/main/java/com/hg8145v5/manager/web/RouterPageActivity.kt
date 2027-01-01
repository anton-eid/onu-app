package com.hg8145v5.manager.web

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

/**
 * One of the router's own pages, shown as it is.
 *
 * Nothing here invents a call: the page is the router's page, the buttons on it are the router's
 * buttons, and whatever it does to his settings it does exactly as it would in a browser. The only
 * thing this screen adds is a way back to Petro and a login box that fills itself in.
 */
class RouterPageActivity : Activity() {

    private lateinit var web: WebView
    private lateinit var store: WebStore

    override fun onCreate(saved: Bundle?) {
        super.onCreate(saved)
        store = WebStore(this)
        val url = intent.getStringExtra("url") ?: store.base()
        val title = intent.getStringExtra("title") ?: ""

        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setBackgroundColor(Color.WHITE)

        val bar = LinearLayout(this)
        bar.orientation = LinearLayout.HORIZONTAL
        bar.gravity = Gravity.CENTER_VERTICAL
        bar.setBackgroundColor(Color.parseColor("#181D25"))
        bar.setPadding(18, 14, 18, 14)

        val back = Button(this)
        back.text = "‹  Petro"
        back.setOnClickListener { finish() }
        bar.addView(back)

        val label = TextView(this)
        label.text = title
        label.setTextColor(Color.WHITE)
        label.textSize = 15f
        label.setPadding(22, 0, 0, 0)
        bar.addView(label, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        val reload = Button(this)
        reload.text = "Reload"
        reload.setOnClickListener { web.reload() }
        bar.addView(reload)

        root.addView(bar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        web = WebView(this)
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.settings.builtInZoomControls = true
        web.settings.displayZoomControls = false
        web.settings.setSupportZoom(true)
        web.settings.useWideViewPort = true
        web.settings.loadWithOverviewMode = true
        web.settings.textZoom = 115
        web.settings.allowFileAccess = false
        web.settings.allowContentAccess = false
        web.setInitialScale(0)

        web.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView, u: String) {
                // If this is the router's sign-in page, fill it in and let the router itself sign in.
                if (store.hasLogin() && (u.contains("login", true) || view.url?.contains("login", true) == true)) {
                    val js = "(function(){try{" +
                        "var u=document.querySelector('input[name=UserName],#UserName,#username,input[name=username]');" +
                        "var p=document.querySelector('input[name=PassWord],#PassWord,#password,input[name=password],input[type=password]');" +
                        "if(u&&p){u.value='" + store.user.replace("'", "") + "';p.value='" + store.pass.replace("'", "") + "';" +
                        "var b=document.querySelector('#loginbtn,#LoginId,input[type=submit],button[type=submit]');" +
                        "if(b){b.click();}else{var f=u.form;if(f){f.submit();}}}}catch(e){}})();"
                    view.evaluateJavascript(js, null)
                }
            }

            override fun onReceivedError(view: WebView, request: android.webkit.WebResourceRequest, error: android.webkit.WebResourceError) {
                if (request.isForMainFrame) {
                    Toast.makeText(this@RouterPageActivity,
                        "This page is not on the router. Showing its front page instead.", Toast.LENGTH_LONG).show()
                    view.loadUrl(store.base())
                }
            }
        }
        root.addView(web, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(root)
        web.loadUrl(url)
    }

    override fun onBackPressed() {
        if (web.canGoBack()) web.goBack() else finish()
    }
}
