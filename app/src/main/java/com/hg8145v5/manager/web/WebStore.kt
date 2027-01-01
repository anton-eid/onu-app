package com.hg8145v5.manager.web

import android.content.Context

/** The router address and the admin login, kept in the app's own storage and nowhere else. */
class WebStore(c: Context) {
    private val sp = c.applicationContext.getSharedPreferences("routerweb", Context.MODE_PRIVATE)

    var ip: String
        get() = sp.getString("ip", "192.168.100.1") ?: "192.168.100.1"
        set(v) { sp.edit().putString("ip", v.trim()).apply() }

    var user: String
        get() = sp.getString("user", "admin") ?: "admin"
        set(v) { sp.edit().putString("user", v.trim()).apply() }

    var pass: String
        get() = sp.getString("pass", "") ?: ""
        set(v) { sp.edit().putString("pass", v).apply() }

    fun hasLogin() = pass.isNotEmpty()

    fun forget() { sp.edit().remove("user").remove("pass").apply() }

    fun base() = "https://" + ip.trim().trimEnd('/')
}
