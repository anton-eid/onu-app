package com.hg8145v5.manager.web

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Bundle
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.hg8145v5.manager.data.CredStore
import com.hg8145v5.manager.net.RouterApi
import com.hg8145v5.manager.net.WriteResult
import kotlin.concurrent.thread

/**
 * Devices, on the router's own MAC filter.
 *
 * Everything here is read from, and written to, html/bbsp/macfilter/macfilter.asp using the same
 * calls the page itself makes. The filter's own rule is respected: in blacklist mode a listed device
 * is blocked, in whitelist mode only listed devices get internet - and switching to whitelist always
 * carries this phone's own MAC, exactly as the router's page does, so nobody is locked out.
 */
class WebOnlyActivity : Activity() {

    private val page = "html/bbsp/macfilter/macfilter.asp"
    private lateinit var col: LinearLayout
    private lateinit var api: RouterApi
    private var enabled = false
    private var whitelist = false
    private var rows: List<Row> = emptyList()
    private var status = ""
    private var live: Map<String, Boolean> = emptyMap()
    private var liveKnown = false

    data class Row(val index: String, val mac: String, val alias: String)

    private val devices = listOf(
        "Mama Magda" to "a8:9c:ed:31:1c:0b",
        "POCO-X3-NFC" to "a2:43:63:f6:f4:0c",
        "android-f4af0bfe9b1f0f31" to "94:e0:d6:37:2f:a2",
        "iPhone Dodo" to "c4:f7:c1:bd:22:ea",
        "10:3f:44:5b:26:71" to "10:3f:44:5b:26:71",
        "Eid" to "e4:b3:18:8b:59:70",
        "c2:82:81:1c:58:9d" to "c2:82:81:1c:58:9d",
        "96:3c:7f:9a:6b:9f" to "96:3c:7f:9a:6b:9f",
        "Eid Saleh" to "be:16:52:6c:c9:48",
        "Emad Assad" to "64:a2:00:a8:f0:12",
        "Bola" to "1e:67:10:43:47:6d",
        "Anton" to "7e:79:be:95:3a:bb",
        "Galaxy-A10s" to "6e:8b:f6:3f:27:1e",
        "OPPO-A16" to "22:b2:a2:bc:61:5e",
        "A07-alkhas-b-Anton" to "64:d0:d6:d4:54:b4"
    )

    override fun onCreate(saved: Bundle?) {
        super.onCreate(saved)
        val creds = CredStore(this).load()
        api = RouterApi(creds?.ip ?: "192.168.100.1", creds?.user ?: "admin", creds?.pass ?: "")
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        cm.allNetworks.firstOrNull {
            cm.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        }?.let { runCatching { api.useSockets(it.socketFactory) } }
        status = if (creds == null) "No saved router login. Sign in once in the app's own screens." else ""
        reload()
    }

    private fun reload() {
        thread {
            if (api.hasSession().not()) runCatching { api.login() }
            val body = runCatching { api.getPage(page) }.getOrElse {
                runOnUiThread { render("Could not read the router's filter page: " + (it.message ?: it.javaClass.simpleName)) }
                return@thread
            }
            enabled = Regex("""enableFilter\s*=\s*['"]?1""").containsMatchIn(body)
            whitelist = Regex("""(?:^|[^\w])Mode\s*=\s*['"]?1""").containsMatchIn(body)
            val macs = Regex("""(?:[0-9a-fA-F]{2}:){5}[0-9a-fA-F]{2}""").findAll(body).toList()
            val found = LinkedHashMap<String, Row>()
            for (m in macs) {
                val mac = m.value.lowercase()
                if (found.containsKey(mac)) continue
                val before = body.substring(maxOf(0, m.range.first - 600), m.range.first)
                val idx = Regex("""value\s*=\s*["'](\d+)["']""").findAll(before).lastOrNull()?.groupValues?.get(1) ?: ""
                found[mac] = Row(idx, mac, "")
            }
            rows = found.values.toList()
            // The router's own device list tells us who is on the network right now. If it does not
            // answer - this firmware 404s one of the sub-requests - we say so instead of guessing.
            val devicesNow = runCatching { api.getDevices() }
            liveKnown = devicesNow.isSuccess
            live = devicesNow.getOrDefault(emptyList()).associate { it.mac.lowercase() to it.online }
            runOnUiThread { render("") }
        }
    }

    private fun render(error: String) {
        val scroller = ScrollView(this)
        scroller.setBackgroundColor(Color.parseColor("#181D25"))
        col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(26, 30, 26, 40)
        scroller.addView(col)
        setContentView(scroller)

        title("Devices")

        val mode = when {
            !enabled -> "The MAC filter is off, so nothing on this list is blocked."
            whitelist -> "Whitelist: only the devices on this list get internet. Everything else is cut off."
            rows.isEmpty() -> "The filter is on, in blacklist mode, and the list is empty - so nothing is blocked right now."
            else -> "Blacklist: the " + rows.size + " devices on this list have no internet. Everything else works."
        }
        line(mode, if (enabled && !whitelist && rows.isEmpty()) "#FFD479" else "#A8B0BB", 13f)
        if (!liveKnown) line("The router did not return its device list, so who is online is unknown here.", "#FFD479", 12f)

        val flip = if (whitelist) "Switch to blacklist" else "Switch to whitelist"
        val b = button(flip)
        b.setOnClickListener { confirmMode(!whitelist) }
        col.addView(b)

        if (status.isNotEmpty()) line(status, "#FF6B6B", 12f)
        if (error.isNotEmpty()) line(error, "#FF6B6B", 12f)

        val head = TextView(this)
        head.text = "His devices"
        head.setTextColor(Color.WHITE)
        head.textSize = 18f
        head.setPadding(0, 22, 0, 8)
        col.addView(head)

        for (d in devices) {
            val mac = d.second.lowercase()
            val on = rows.any { it.mac == mac }
            val blocked = if (whitelist) !on else on
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            lp.bottomMargin = 8
            row.layoutParams = lp

            val where = when {
                !liveKnown -> ""
                live[mac] == true -> "   ·   on the network"
                live.containsKey(mac) -> "   ·   off the network"
                else -> "   ·   not on the network now"
            }
            val label = TextView(this)
            label.text = d.first + "\n" + mac + "   ·   " + (if (blocked) "no internet" else "allowed") + where
            label.setTextColor(if (blocked) Color.parseColor("#FF9A9A") else Color.parseColor("#ECEFF3"))
            label.textSize = 13f
            label.setPadding(0, 10, 0, 10)
            row.addView(label, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

            val act = button(if (blocked) "Unblock" else "Block")
            act.setOnClickListener { setBlocked(mac, d.first, !blocked) }
            row.addView(act)
            col.addView(row)
        }

        val head2 = TextView(this)
        head2.text = "Add a device by name and MAC"
        head2.setTextColor(Color.WHITE)
        head2.textSize = 16f
        head2.setPadding(0, 20, 0, 6)
        col.addView(head2)

        val nameField = field("Name")
        val macField = field("MAC address, aa:bb:cc:dd:ee:ff")
        val add = button("Add to the filter")
        add.setOnClickListener {
            val n = nameField.text.toString().trim()
            val m = macField.text.toString().trim().lowercase()
            if (!Regex("""(?:[0-9a-f]{2}:){5}[0-9a-f]{2}""").matches(m)) {
                render("That MAC address is not in the form aa:bb:cc:dd:ee:ff.")
                return@setOnClickListener
            }
            write("add", "InternetGatewayDevice.X_HW_Security.MacFilter",
                mapOf("x.SourceMACAddress" to m, "x.DeviceAlias" to n))
        }
        col.addView(add)
    }

    private fun setBlocked(mac: String, name: String, block: Boolean) {
        val row = rows.firstOrNull { it.mac == mac }
        // Blacklist: blocking means being on the list. Whitelist: blocking means being off it.
        val mustBeOnList = if (whitelist) !block else block
        if (mustBeOnList) {
            write("add", "InternetGatewayDevice.X_HW_Security.MacFilter",
                mapOf("x.SourceMACAddress" to mac, "x.DeviceAlias" to name))
        } else {
            if (row == null || row.index.isEmpty()) {
                render("This device is not on the router's list in a form I can remove safely. Open the router's own page for it.")
                return
            }
            write("del", "InternetGatewayDevice.X_HW_Security.MacFilter", mapOf(row.index to ""))
        }
    }

    private fun confirmMode(toWhitelist: Boolean) {
        if (toWhitelist && rows.isEmpty()) {
            render("Refused: the list is empty, so whitelist would cut the whole house off. Add devices first.")
            return
        }
        val text = if (toWhitelist)
            "Whitelist means only the " + rows.size + " devices on the list keep internet. Every other device in the house is cut off, including anything new that joins. This phone's own address is added with the switch so it cannot lock you out."
        else
            "Blacklist means the " + rows.size + " devices on the list lose internet and everything else works normally."
        AlertDialog.Builder(this)
            .setTitle(if (toWhitelist) "Switch to whitelist?" else "Switch to blacklist?")
            .setMessage(text)
            .setPositiveButton("Switch") { _, _ ->
                val params = HashMap<String, String>()
                params["x.MacFilterPolicy"] = if (toWhitelist) "1" else "0"
                if (toWhitelist) localMac()?.let { params["x.ClientMAC"] = it }
                write("set", "InternetGatewayDevice.X_HW_Security", params)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun write(cgi: String, node: String, params: Map<String, String>) {
        status = "Sending to the router..."
        thread {
            val r = runCatching { api.htmlWrite(cgi + ".cgi", node, page, params) }
            val msg = r.fold(
                onSuccess = { when (it) {
                    is WriteResult.Success -> "The router saved it."
                    is WriteResult.Denied -> "The router refused it (" + it.code + ")."
                    is WriteResult.ParamError -> "The router rejected a value (" + it.code + ")."
                    is WriteResult.Failed -> "The router did not take it: " + it.reason
                } },
                onFailure = { "Failed: " + (it.message ?: it.javaClass.simpleName) }
            )
            status = msg
            runOnUiThread { reload() }
        }
    }

    private fun localMac(): String? {
        return runCatching {
            java.net.NetworkInterface.getNetworkInterfaces().toList()
                .firstOrNull { it.name.equals("wlan0", true) }
                ?.hardwareAddress?.joinToString(":") { String.format("%02x", it) }
        }.getOrNull()
    }

    private fun title(t: String) {
        val v = TextView(this)
        v.text = t
        v.setTextColor(Color.WHITE)
        v.textSize = 24f
        col.addView(v)
    }

    private fun line(t: String, colour: String, size: Float) {
        val v = TextView(this)
        v.text = t
        v.setTextColor(Color.parseColor(colour))
        v.textSize = size
        v.setPadding(0, 6, 0, 8)
        col.addView(v)
    }

    private fun field(hint: String): EditText {
        val e = EditText(this)
        e.hint = hint
        e.setTextColor(Color.WHITE)
        e.setTextSize(15f)
        e.setSingleLine(true)
        val bg = GradientDrawable()
        bg.setColor(Color.parseColor("#232A34"))
        bg.cornerRadius = 16f
        e.background = bg
        e.setPadding(22, 14, 22, 14)
        val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        lp.bottomMargin = 8
        col.addView(e, lp)
        return e
    }

    private fun button(text: String): Button {
        val b = Button(this)
        b.text = text
        b.isAllCaps = false
        b.setTextColor(Color.WHITE)
        b.textSize = 14f
        b.setPadding(22, 12, 22, 12)
        val bg = GradientDrawable()
        bg.setColor(Color.parseColor("#2B333F"))
        bg.cornerRadius = 16f
        b.background = bg
        return b
    }
}
