package com.hg8145v5.manager.web

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Bundle
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.hg8145v5.manager.data.CredStore
import com.hg8145v5.manager.net.RouterApi
import kotlin.concurrent.thread

/**
 * Router check: asks the router for three of its own pages and shows exactly what comes back.
 *
 * Nothing is written and nothing is changed. The point is to see the real field names this
 * firmware uses, so the controls can be written properly instead of guessed.
 */
class RouterDiagActivity : Activity() {

    private lateinit var col: LinearLayout

    private val pages = listOf(
        Triple("MAC filter", "html/bbsp/macfilter/macfilter.asp", "the page where a device is allowed or blocked"),
        Triple("Parental control", "html/bbsp/parentctrl/parentctrl.asp", "time windows and site lists"),
        Triple("Device list (known to work)", "html/bbsp/common/GetLanUserDevInfo.asp", "the one the app already reads")
    )

    override fun onCreate(saved: Bundle?) {
        super.onCreate(saved)
        val page = ScrollView(this)
        page.setBackgroundColor(Color.parseColor("#181D25"))
        col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(26, 30, 26, 40)
        page.addView(col)
        setContentView(page)

        val t = TextView(this)
        t.text = "فحص الراوتر"
        t.setTextColor(Color.WHITE)
        t.textSize = 24f
        col.addView(t)

        val sub = TextView(this)
        sub.text = "Reads three pages from your router and shows the raw reply. Nothing is changed."
        sub.setTextColor(Color.parseColor("#A8B0BB"))
        sub.textSize = 13f
        sub.setPadding(0, 6, 0, 18)
        col.addView(sub)

        run()
    }

    private fun run() {
        val creds = CredStore(this).load()
        if (creds == null) {
            add("No saved router login", "Open the router once from the home screen first.", "")
            return
        }
        thread {
            val api = RouterApi(creds.ip, creds.user, creds.pass)
            val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val wifi = cm.allNetworks.firstOrNull {
                cm.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
            }
            if (wifi != null) runCatching { api.useSockets(wifi.socketFactory) }

            val ok = runCatching { api.login() }.getOrDefault(false)
            runOnUiThread { add("Login", "POST login.cgi on " + creds.ip, if (ok) "session opened" else "the router refused the login") }

            for (p in pages) {
                val body = runCatching { api.getPage(p.second) }
                val text = body.getOrElse { "FAILED: " + (it.message ?: it.javaClass.simpleName) }
                runOnUiThread { add(p.first, p.second + "  (" + p.third + ")", text) }
            }
        }
    }

    private fun add(title: String, where: String, body: String) {
        val head = TextView(this)
        head.text = title
        head.setTextColor(Color.WHITE)
        head.textSize = 18f
        head.setPadding(0, 20, 0, 2)
        col.addView(head)

        val sub = TextView(this)
        sub.text = where + "   ·   " + body.length + " characters"
        sub.setTextColor(Color.parseColor("#A8B0BB"))
        sub.textSize = 12f
        col.addView(sub)

        val copy = Button(this)
        copy.text = "Copy this block"
        copy.isAllCaps = false
        copy.setTextColor(Color.WHITE)
        copy.textSize = 14f
        copy.setPadding(24, 12, 24, 12)
        val bg = GradientDrawable()
        bg.setColor(Color.parseColor("#2B333F"))
        bg.cornerRadius = 16f
        copy.background = bg
        copy.setOnClickListener {
            val cb = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cb.setPrimaryClip(ClipData.newPlainText(title, body))
            Toast.makeText(this, "Copied: " + title, Toast.LENGTH_SHORT).show()
        }
        col.addView(copy, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        val text = TextView(this)
        text.text = body
        text.setTextIsSelectable(true)
        text.setTextColor(Color.parseColor("#ECEFF3"))
        text.textSize = 11f
        text.setPadding(18, 16, 18, 16)
        val tb = GradientDrawable()
        tb.setColor(Color.parseColor("#232A34"))
        tb.cornerRadius = 16f
        text.background = tb
        val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        lp.topMargin = 8
        col.addView(text, lp)
    }
}
