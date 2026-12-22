package com.hg8145v5.manager.data

import android.content.Context
import org.json.JSONObject

/**
 * Per-device "hours connected per 24 h" budgets, and the ledger that proves them.
 *
 * Everything lives on the phone (SharedPreferences, plain JSON — nothing secret here):
 *   budgets: MAC(upper) -> hours allowed in a rolling 24 h window (absent = no limit)
 *   buckets: MAC(upper) -> { hourEpoch -> seconds }, kept for 25 h so a window can roll
 *   seen:    MAC(upper) -> the router's own "connected for N minutes" reading at the last poll
 *   ours:    MACs this app itself put in the router's MAC filter because of a budget
 *
 * `seen` is what keeps the count honest while the app is closed or the phone is off: the router
 * counts a device's connected time itself, so the next poll adds the whole gap at once. It is
 * also why a reconnect (which resets that router counter) is never counted twice.
 */
class LimitStore(context: Context) {
    private val p = context.applicationContext.getSharedPreferences("petro_limits", Context.MODE_PRIVATE)
    private val hourMs = 3_600_000L

    @Synchronized
    private fun read(): JSONObject =
        runCatching { JSONObject(p.getString("state", "{}") ?: "{}") }.getOrDefault(JSONObject())

    @Synchronized
    private fun write(o: JSONObject) { p.edit().putString("state", o.toString()).apply() }

    private fun section(o: JSONObject, key: String): JSONObject = o.optJSONObject(key) ?: JSONObject()

    // ---- budgets ----
    @Synchronized
    fun budgets(): Map<String, Int> {
        val b = section(read(), "budgets")
        val out = LinkedHashMap<String, Int>()
        b.keys().forEach { k -> out[k] = b.optInt(k, 0) }
        return out
    }

    @Synchronized
    fun setBudget(mac: String, hours: Int) {
        val o = read()
        val b = section(o, "budgets")
        if (hours <= 0) b.remove(mac) else b.put(mac, hours)
        o.put("budgets", b)
        write(o)
    }

    // ---- usage ledger ----
    @Synchronized
    fun addSeconds(mac: String, secs: Long) {
        if (secs <= 0L) return
        val o = read()
        val all = section(o, "buckets")
        val mine = section(all, mac)
        val hour = System.currentTimeMillis() / hourMs
        mine.put(hour.toString(), mine.optLong(hour.toString(), 0L) + secs)
        val cut = hour - 25
        mine.keys().asSequence().toList().forEach { k ->
            if ((k.toLongOrNull() ?: 0L) < cut) mine.remove(k)
        }
        all.put(mac, mine)
        o.put("buckets", all)
        write(o)
    }

    /** Seconds counted for [mac] inside the last 24 hours. */
    @Synchronized
    fun usedSeconds(mac: String): Long {
        val mine = section(section(read(), "buckets"), mac)
        val cut = System.currentTimeMillis() / hourMs - 24
        var sum = 0L
        mine.keys().forEach { k ->
            if ((k.toLongOrNull() ?: 0L) >= cut) sum += mine.optLong(k, 0L)
        }
        return sum
    }

    @Synchronized
    fun resetUsage(mac: String) {
        val o = read()
        val all = section(o, "buckets")
        all.remove(mac)
        o.put("buckets", all)
        write(o)
    }

    // ---- the router's own counter, as last seen ----
    @Synchronized
    fun lastRouterMinutes(mac: String): Int? {
        val s = section(read(), "seen")
        return if (s.has(mac)) s.optInt(mac, -1) else null
    }

    @Synchronized
    fun setRouterMinutes(mac: String, minutes: Int) {
        val o = read()
        val s = section(o, "seen")
        s.put(mac, minutes)
        o.put("seen", s)
        write(o)
    }

    // ---- blocks this app created ----
    // ---- background watching toggle ----
    var watch: Boolean
        get() = p.getBoolean("watch", false)
        set(v) { p.edit().putBoolean("watch", v).apply() }

    var askedBattery: Boolean
        get() = p.getBoolean("asked_battery", false)
        set(v) { p.edit().putBoolean("asked_battery", v).apply() }

    @Synchronized
    fun isOurs(mac: String): Boolean = section(read(), "ours").optBoolean(mac, false)

    @Synchronized
    fun setOurs(mac: String, ours: Boolean) {
        val o = read()
        val s = section(o, "ours")
        if (ours) s.put(mac, true) else s.remove(mac)
        o.put("ours", s)
        write(o)
    }

    companion object {
        /** alias the router's MAC-filter entry carries when a time budget created it */
        const val LIMIT_ALIAS = "Petro limit"
    }
}
