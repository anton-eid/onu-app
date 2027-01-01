package com.hg8145v5.manager.web

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/**
 * Petro Router: his devices under his own names, each opening the router's own page for it.
 *
 * This screen is a door, not a second implementation. It remembers the router address and the admin
 * login, and every button opens the page the router already has. Nothing is invented here, so
 * nothing can be broken from here.
 */
class RouterWebHomeActivity : Activity() {

    private lateinit var store: WebStore

    override fun onCreate(saved: Bundle?) {
        super.onCreate(saved)
        store = WebStore(this)
        try {
            build()
        } catch (e: Throwable) {
            showFailure("Could not draw the home screen", e)
        }
    }

    /** Nothing is ever a blank screen: the failure and the trace go on the screen itself. */
    private fun showFailure(what: String, e: Throwable) {
        val page = ScrollView(this)
        page.setBackgroundColor(Color.parseColor("#181D25"))
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(28, 40, 28, 40)
        page.addView(col)

        val head = TextView(this)
        head.text = what
        head.setTextColor(Color.parseColor("#FF6B6B"))
        head.textSize = 20f
        col.addView(head)

        val body = TextView(this)
        body.text = e.stackTraceToString()
        body.setTextIsSelectable(true)
        body.setTextColor(Color.WHITE)
        body.textSize = 11f
        body.setPadding(0, 12, 0, 20)
        col.addView(body)

        val retry = Button(this)
        retry.text = "Retry"
        retry.setOnClickListener { recreate() }
        col.addView(retry)
        setContentView(page)
    }

    /** A crash from a previous open, shown at the top so it cannot hide. */
    private fun showLastCrash(col: LinearLayout) {
        val sp = getSharedPreferences("crash", MODE_PRIVATE)
        val trace = sp.getString("last", null) ?: return
        val head = TextView(this)
        head.text = "The last time the app opened it stopped with this:"
        head.setTextColor(Color.parseColor("#FF6B6B"))
        head.textSize = 13f
        col.addView(head)
        val body = TextView(this)
        body.text = trace
        body.setTextIsSelectable(true)
        body.setTextColor(Color.parseColor("#ECEFF3"))
        body.textSize = 10f
        col.addView(body)
        val clear = Button(this)
        clear.text = "Clear this"
        clear.setOnClickListener {
            sp.edit().remove("last").apply()
            recreate()
        }
        col.addView(clear)
    }

    private fun build() {
        val page = ScrollView(this)
        page.setBackgroundColor(Color.parseColor("#181D25"))
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(28, 34, 28, 40)
        page.addView(col)

        val title = TextView(this)
        title.text = "Petro Router"
        title.setTextColor(Color.WHITE)
        title.textSize = 26f
        col.addView(title)

        val sub = TextView(this)
        sub.text = "Everything here is your router's own page, shown as it is."
        sub.setTextColor(Color.parseColor("#A8B0BB"))
        sub.textSize = 13f
        sub.setPadding(0, 6, 0, 22)
        col.addView(sub)

        showLastCrash(col)

        if (!store.hasLogin()) {
            loginForm(col)
        } else {
            deviceList(col)
            shortcuts(col)
            footer(col)
        }
    }

    private fun loginForm(col: LinearLayout) {
        val ip = field(col, "Router address", store.ip, InputType.TYPE_CLASS_TEXT)
        val user = field(col, "Admin username", store.user, InputType.TYPE_CLASS_TEXT)
        val pass = field(col, "Admin password", "", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD)

        val open = button("Save and open the router", true)
        open.setOnClickListener {
            if (ip.text.isBlank() || pass.text.isBlank()) {
                Toast.makeText(this, "Fill in the address and the password.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            store.ip = ip.text.toString()
            store.user = user.text.toString()
            store.pass = pass.text.toString()
            rebuild()
        }
        col.addView(open)

        val note = TextView(this)
        note.text = "The password stays in this phone's own storage. It is never sent anywhere but your router."
        note.setTextColor(Color.parseColor("#A8B0BB"))
        note.textSize = 12f
        note.setPadding(0, 18, 0, 0)
        col.addView(note)
    }

    private fun deviceList(col: LinearLayout) {
        val head = TextView(this)
        head.text = "Devices"
        head.setTextColor(Color.WHITE)
        head.textSize = 19f
        head.setPadding(0, 0, 0, 4)
        col.addView(head)

        val hint = TextView(this)
        hint.text = "Tap a device to open the router's MAC filter, where it is allowed or blocked. The filter is in whitelist mode: a device not on the list has no internet."
        hint.setTextColor(Color.parseColor("#A8B0BB"))
        hint.textSize = 12f
        hint.setPadding(0, 2, 0, 12)
        col.addView(hint)

        for (d in DeviceSeed.devices) {
            val row = button(d.first + "   ·   " + d.second, false)
            row.setOnClickListener { open("/html/bbsp/macfilter/macfilter.asp", "MAC filter") }
            col.addView(row)
        }
    }

    private fun shortcuts(col: LinearLayout) {
        val head = TextView(this)
        head.text = "Router pages"
        head.setTextColor(Color.WHITE)
        head.textSize = 19f
        head.setPadding(0, 26, 0, 12)
        col.addView(head)

        val items = listOf(
            Triple("Parental control (time and sites)", "/html/bbsp/parentctrl/parentctrl.asp", "Parental control"),
            Triple("Static DNS (family filter)", "/html/bbsp/staticdns/staticdns.asp", "Static DNS"),
            Triple("Device list", "/html/bbsp/userdevinfo/userdevinfo.asp", "Device list"),
            Triple("Wi-Fi settings", "/html/bbsp/wlanbasic/wlanbasic.asp", "Wi-Fi")
        )
        for ((label, path, ttl) in items) {
            val b = button(label, true)
            b.setOnClickListener { open(path, ttl) }
            col.addView(b)
        }
    }

    private fun footer(col: LinearLayout) {
        val forget = button("Forget the saved password", false)
        forget.setOnClickListener {
            store.forget()
            Toast.makeText(this, "Password forgotten.", Toast.LENGTH_SHORT).show()
            rebuild()
        }
        col.addView(forget)

        val change = button("Change router address", false)
        change.setOnClickListener {
            store.forget()
            rebuild()
        }
        col.addView(change)

        val diag = button("فحص الراوتر   ·   Router check", true)
        diag.setOnClickListener {
            startActivity(Intent(this, RouterDiagActivity::class.java))
        }
        col.addView(diag)

        val old = button("More router tools (the older screens)", false)
        old.setOnClickListener {
            startActivity(Intent(this, Class.forName("com.hg8145v5.manager.MainActivity")))
        }
        col.addView(old)

        val note = TextView(this)
        note.text = "Every page here is saved by the router itself, and only what the router confirms is kept."
        note.setTextColor(Color.parseColor("#A8B0BB"))
        note.textSize = 12f
        note.setPadding(0, 18, 0, 0)
        col.addView(note)
    }

    private fun open(path: String, title: String) {
        val i = Intent(this, RouterPageActivity::class.java)
        i.putExtra("url", store.base() + path)
        i.putExtra("title", title)
        startActivity(i)
    }

    private fun rebuild() {
        setContentView(TextView(this))
        build()
    }

    private fun field(col: LinearLayout, label: String, value: String, type: Int): EditText {
        val l = TextView(this)
        l.text = label
        l.setTextColor(Color.parseColor("#A8B0BB"))
        l.textSize = 13f
        l.setPadding(0, 12, 0, 6)
        col.addView(l)
        val e = EditText(this)
        e.setText(value)
        e.inputType = type
        e.setTextColor(Color.WHITE)
        e.setTextSize(16f)
        e.setSingleLine(true)
        val bg = GradientDrawable()
        bg.setColor(Color.parseColor("#232A34"))
        bg.cornerRadius = 18f
        e.background = bg
        e.setPadding(24, 16, 24, 16)
        col.addView(e, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        return e
    }

    private fun button(text: String, primary: Boolean): Button {
        val b = Button(this)
        b.text = text
        b.isAllCaps = false
        b.setTextColor(Color.WHITE)
        b.textSize = 15f
        b.gravity = Gravity.CENTER_VERTICAL or Gravity.START
        b.setPadding(28, 18, 28, 18)
        val bg = GradientDrawable()
        bg.setColor(Color.parseColor(if (primary) "#2B333F" else "#232A34"))
        bg.cornerRadius = 18f
        b.background = bg
        val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        lp.bottomMargin = 10
        b.layoutParams = lp
        return b
    }
}
