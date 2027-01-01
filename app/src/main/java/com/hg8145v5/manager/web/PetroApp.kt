package com.hg8145v5.manager.web

import android.app.Application

/**
 * If anything dies before a screen can be drawn, the trace is kept and shown on the next open.
 * A white screen tells nobody anything; a stack trace tells us what to fix.
 */
class PetroApp : Application() {

    override fun onCreate() {
        super.onCreate()
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            runCatching {
                val sp = getSharedPreferences("crash", MODE_PRIVATE)
                sp.edit().putString("last", e.stackTraceToString()).apply()
            }
            if (previous != null) previous.uncaughtException(t, e) else android.os.Process.killProcess(android.os.Process.myPid())
        }
    }
}
