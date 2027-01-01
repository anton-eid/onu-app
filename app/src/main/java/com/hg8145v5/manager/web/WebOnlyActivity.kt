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
 * فحص الراوتر - Router check.
 *
 * Reads three of the router's own pages with the app's own HTTP client, the same one that works,
 * and shows exactly what came back: status, final address and the raw body. Nothing is written.
 */
class WebOnlyActivity : Activity() {

    private lateinit var col: LinearLayout

    private val pages = listOf(
        Triple("MAC filter", "html/bbsp/macfilter/macfilter.asp", "where a device is allowed or blocked"),
        Triple("Parental control", "html/bbsp/parentctrl/parentctrl.asp", "time windows and site lists"),
        Triple("Device list", "html/bbsp/common/GetLanUserDevInfo.asp", "the page the app already reads")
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
        sub.text = "Reads three router pages and shows the raw reply. Nothing is changed."
        sub.setTextColor(Color.parseColor("#A8B0BB"))
        sub.textSize = 13f
        sub.setPadding(0, 6, 0, 18)
        col.addView(sub)

        val saved = CredStore(this).load()
        val ipField = field("Router address", saved?.ip ?: "192.168.100.1")
        val userField = field("Admin username", saved?.user ?: "admin")
        val passField = field("Admin password", saved?.pass ?: "")

        val go = Button(this)
        go.text = "Run the check"
        go.isAllCaps = false
        go.setTextColor(Color.WHITE)
        go.textSize = 15f
        go.setPadding(26, 16, 26, 16)
        val gb = GradientDrawable()
        gb.setColor(Color.parseColor("#2B333F"))
        gb.cornerRadius = 18f
        go.background = gb
        go.setOnClickListener {
            col.removeAllViews()
            buildHeader()
            run(ipField.text.toString().trim(), userField.text.toString().trim(), passField.text.toString())
        }
        col.addView(go)

        if (saved != null) run(saved.ip, saved.user, saved.pass)
    }

    private fun buildHeader() {
        val t = TextView(this)
        t.text = "فحص الراوتر"
        t.setTextColor(Color.WHITE)
        t.textSize = 24f
        col.addView(t)
        val sub = TextView(this)
        sub.text = "Reads three router pages and shows the raw reply. Nothing is changed."
        sub.setTextColor(Color.parseColor("#A8B0BB"))
        sub.textSize = 13f
        sub.setPadding(0, 6, 0, 18)
        col.addView(sub)
    }

    private fun field(label: String, value: String): android.widget.EditText {
        val l = TextView(this)
        l.text = label
        l.setTextColor(Color.parseColor("#A8B0BB"))
        l.textSize = 12f
        l.setPadding(0, 12, 0, 4)
        col.addView(l)
        val e = android.widget.EditText(this)
        e.setText(value)
        e.setTextColor(Color.WHITE)
        e.setTextSize(15f)
        e.setSingleLine(true)
        val bg = GradientDrawable()
        bg.setColor(Color.parseColor("#232A34"))
        bg.cornerRadius = 16f
        e.background = bg
        e.setPadding(22, 14, 22, 14)
        col.addView(e, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        return e
    }

    private fun run(ip: String, user: String, pass: String) {
        thread {
            val api = RouterApi(ip, user, pass)
            val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val wifi = cm.allNetworks.firstOrNull {
                cm.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
            }
            if (wifi != null) runCatching { api.useSockets(wifi.socketFactory) }

            val ok = runCatching { api.login() }.getOrDefault(false)
            runOnUiThread {
                add("Login", "login.cgi on " + ip, if (ok) 200 else 0,
                    if (ok) "" else "refused",
                    if (ok) "session opened" else "the router refused the login")
            }
            if (!ok) return@thread

            for (p in pages) {
                val info = runCatching { api.getPageInfo(p.second) }
                runOnUiThread {
                    info.fold(
                        onSuccess = { add(p.first, p.second + "  (" + p.third + ")", it.code, it.url, it.body) },
                        onFailure = { add(p.first, p.second + "  (" + p.third + ")", 0, "", "FAILED: " + (it.message ?: it.javaClass.simpleName)) }
                    )
                }
            }
        }
    }

    private fun add(title: String, where: String, code: Int, finalUrl: String, body: String) {
        val head = TextView(this)
        head.text = title + if (code > 0) "   ·   HTTP $code" else "   ·   no reply"
        head.setTextColor(if (code in 200..299) Color.WHITE else Color.parseColor("#FF6B6B"))
        head.textSize = 18f
        head.setPadding(0, 22, 0, 2)
        col.addView(head)

        val sub = TextView(this)
        sub.text = where + (if (finalUrl.isNotEmpty()) "\nfinal address: " + finalUrl else "") + "   ·   " + body.length + " characters"
        sub.setTextColor(Color.parseColor("#A8B0BB"))
        sub.textSize = 11f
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
