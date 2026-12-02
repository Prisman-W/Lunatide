package com.lunatide.app

import android.app.Application
import android.content.Context
import android.os.Build
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter

/** Simpan jejak crash ke file supaya bisa ditampilkan saat aplikasi dibuka lagi. */
object CrashReport {
    private fun file(context: Context) = File(context.filesDir, "crash.txt")

    fun install(app: Application) {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                val trace = StringWriter().also { error.printStackTrace(PrintWriter(it)) }.toString()
                file(app).writeText(
                    "Lunatide ${runCatching { app.packageManager.getPackageInfo(app.packageName, 0).versionName }.getOrNull()} · ${Build.MANUFACTURER} ${Build.MODEL} · Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})\n" +
                        "Thread: ${thread.name}\n\n${trace.take(6000)}",
                )
            }
            previous?.uncaughtException(thread, error)
        }
    }

    /** Baca lalu hapus laporan terakhir. Null kalau tidak ada. */
    fun take(context: Context): String? {
        val f = file(context)
        if (!f.exists()) return null
        return runCatching { f.readText() }.getOrNull().also { f.delete() }
    }
}

class LunatideApp : Application() {
    override fun onCreate() {
        super.onCreate()
        CrashReport.install(this)
    }
}
