package com.lunatide.app

import android.content.Intent
import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Configurator
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.regex.Pattern

/**
 * Menjalankan semua fitur lewat layar sungguhan (UiAutomator), bukan lewat kode aplikasi.
 * Satu alur berurutan karena tiap fitur butuh profil yang sudah masuk. Rilis hanya terbit kalau ini lolos.
 */
class FiturTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val device = UiDevice.getInstance(instrumentation)
    private val pkg = "com.lunatide.app"

    @Before fun siapkan() {
        Configurator.getInstance().apply { waitForIdleTimeout = 0; waitForSelectorTimeout = 0 }
        instrumentation.uiAutomation.grantRuntimePermission(pkg, "android.permission.POST_NOTIFICATIONS")
        val ctx = instrumentation.context
        val intent = ctx.packageManager.getLaunchIntentForPackage(pkg)!!.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        ctx.startActivity(intent)
        device.wait(Until.hasObject(By.pkg(pkg).depth(0)), 20_000)
    }

    // ---- alat bantu ----
    private fun like(text: String) = Pattern.compile(".*" + Pattern.quote(text) + ".*", Pattern.CASE_INSENSITIVE or Pattern.DOTALL)

    private fun dump(): String {
        val out = ByteArrayOutputStream()
        runCatching { device.dumpWindowHierarchy(out) }
        return Regex("""(text|content-desc)="([^"]+)"""").findAll(out.toString()).map { it.groupValues[2] }.distinct().take(60).joinToString(" | ")
    }

    private fun find(text: String, exact: Boolean = false): UiObject2? =
        device.findObject(if (exact) By.text(text) else By.text(like(text)))
            ?: device.findObject(if (exact) By.desc(text) else By.desc(like(text)))

    private fun waitFor(text: String, ms: Long = 20_000, exact: Boolean = false): UiObject2 {
        val end = System.currentTimeMillis() + ms
        while (System.currentTimeMillis() < end) { find(text, exact)?.let { return it }; Thread.sleep(250) }
        fail("Tidak muncul: \"$text\". Layar berisi: ${dump()}")
        error("unreachable")
    }

    private fun waitRes(id: String, ms: Long = 20_000): UiObject2 {
        val end = System.currentTimeMillis() + ms
        while (System.currentTimeMillis() < end) { device.findObject(By.res(id))?.let { return it }; Thread.sleep(250) }
        fail("Tidak muncul: id \"$id\". Layar berisi: ${dump()}")
        error("unreachable")
    }

    /** Cari teks: tunggu sebentar (animasi masuk), lalu geser ke bawah, lalu ke atas. */
    private fun scrollTo(text: String, exact: Boolean = false): UiObject2 {
        val settle = System.currentTimeMillis() + 1_500
        while (System.currentTimeMillis() < settle) { find(text, exact)?.let { return it }; Thread.sleep(200) }
        val w = device.displayWidth; val h = device.displayHeight
        repeat(14) {
            device.swipe(w / 2, (h * 0.70).toInt(), w / 2, (h * 0.40).toInt(), 60); Thread.sleep(700)
            find(text, exact)?.let { return it }
        }
        repeat(20) {
            device.swipe(w / 2, (h * 0.40).toInt(), w / 2, (h * 0.70).toInt(), 60); Thread.sleep(700)
            find(text, exact)?.let { return it }
        }
        fail("Tidak ketemu setelah digeser: \"$text\". Layar berisi: ${dump()}")
        error("unreachable")
    }

    private fun tap(text: String, exact: Boolean = false) { scrollTo(text, exact).click(); Thread.sleep(400) }
    private fun tab(name: String) {
        // Layar diam bisa muncul kalau tes menunggu lama; sentuh untuk menutupnya.
        device.findObject(By.text("Sentuh untuk kembali"))?.click()
        waitRes("tab-$name").click(); Thread.sleep(500)
    }
    private fun type(value: String) {
        val field = device.wait(Until.findObject(By.clazz("android.widget.EditText")), 10_000)
        if (field == null) fail("Kolom teks tidak ditemukan. Layar berisi: ${dump()}")
        field!!.text = value; Thread.sleep(300)
    }
    private fun pin(code: String) = code.forEach { tap(it.toString(), exact = true) }

    private val gagal = mutableListOf<String>()

    /** Langkah yang gagal dicatat, lalu langkah berikutnya tetap dicoba supaya satu putaran memberi laporan lengkap. */
    private fun step(name: String, block: () -> Unit) {
        Log.i("FiturTest", "LANGKAH: $name")
        try { block(); Log.i("FiturTest", "LOLOS: $name") }
        catch (e: Throwable) { Log.e("FiturTest", "GAGAL: $name -> ${e.message}"); gagal += "$name: ${e.message}"; pulihkan() }
    }

    /** Langkah yang bergantung jaringan luar (YouTube/Audius): gagal hanya jadi peringatan di log, tidak menggagalkan rilis. */
    private fun stepOnline(name: String, block: () -> Unit) {
        Log.i("FiturTest", "LANGKAH ONLINE: $name")
        try { block(); Log.i("FiturTest", "LOLOS ONLINE: $name") }
        catch (e: Throwable) { Log.e("FiturTest", "PERINGATAN ONLINE: $name -> ${e.message}"); pulihkan() }
    }

    /** Tutup panel yang tertinggal supaya langkah berikutnya mulai dari layar utama. */
    private fun pulihkan() {
        runCatching {
            device.findObject(By.text("Sentuh untuk kembali"))?.click()
            device.findObject(By.text("Tutup"))?.click(); Thread.sleep(500)
            device.findObject(By.text("Batal"))?.click(); Thread.sleep(300)
            device.findObject(By.text("▼ Tutup"))?.click(); Thread.sleep(500)
        }
    }

    // ---- alur ----
    @Test fun semuaFitur() {
        step("daftar profil dan PIN") {
            waitFor("Nama panggilan baru", 30_000)
            type("Tes")
            pin("1234")
            waitRes("tab-HOME", 40_000)
        }
        step("beranda") {
            waitFor("Misi harian"); scrollTo("Rilisan malam")
        }
        step("putar lagu sintesis") {
            tap("Pasang Tengah Malam")
            waitFor("Jeda", 150_000, exact = true) // tombol jeda muncul saat audio benar-benar jalan
        }
        step("pemutar penuh") {
            waitRes("miniplayer").click()
            waitFor("▼ Tutup", exact = true)
        }
        step("timer tidur") {
            tap("☾ ")
            scrollTo("Timer tidur bulan")
            tap("+5", exact = true)
            tap("Mulai timer")
            tap("Matikan timer")
            tap("Tutup", exact = true)
        }
        step("suara dan equalizer") {
            tap("Suara", exact = true); scrollTo("Equalizer"); scrollTo("Kecepatan")
            tap("Tutup", exact = true)
        }
        step("antrean") {
            tap("Antrean", exact = true); scrollTo("Antrean (")
            tap("Tutup", exact = true)
        }
        step("menu lagu") {
            tap("⋮ Menu lagu"); scrollTo("Putar berikutnya"); tap("Tambah ke antrean")
        }
        step("bantuan") {
            tap("? Bantuan"); tap("Tutup", exact = true)
        }
        step("jeda lalu putar lagi") {
            tap("▼ Tutup", exact = true)
            waitFor("Jeda", exact = true).click()
            waitFor("Putar", 10_000, exact = true)
            find("Putar", exact = true)!!.click()
            waitFor("Jeda", 20_000, exact = true)
        }
        step("cari") {
            tab("SEARCH")
            waitFor("Judul atau artis")
            type("Kaca")
            waitFor("Hasil online")
        }
        stepOnline("putar lagu YouTube Music") {
            device.executeShellCommand("logcat -c")
            scrollTo("· YouTube Music").click()
            // Penanda dari pemutar: alamat audio berhasil dibuka (atau gagal dengan alasannya).
            val end = System.currentTimeMillis() + 120_000
            var hasil = ""
            while (System.currentTimeMillis() < end && !hasil.contains("LunatideStream")) {
                Thread.sleep(1_000); hasil = device.executeShellCommand("logcat -d -s LunatideStream:I")
            }
            Log.i("FiturTest", "Pemutar: ${hasil.trim().lines().lastOrNull()}")
            if (!hasil.contains(" ok ")) fail("Alamat audio YouTube gagal dibuka: ${hasil.trim().take(300)}")
            waitFor("Jeda", 60_000, exact = true)
            if (find("Coba lagi") != null) fail("Pemutar menampilkan Coba lagi")
        }
        step("pustaka dan playlist") {
            tab("LIBRARY")
            waitFor("Playlist baru")
            type("Uji")
            tap("Buat", exact = true)
            waitFor("+ Isi lagu")
            tap("+ Isi lagu")
            scrollTo("Isi Uji")
            tap("Kaca Biru")
            tap("Tutup", exact = true)
            waitFor("Kaca Biru")
            tap("◀ Pustaka")
        }
        step("ramalan nada") {
            tab("FORTUNE")
            waitFor("Pilih satu kartu")
            tap("Kocok ulang")
        }
        step("studio") {
            tab("STUDIO")
            waitFor("Judul lagumu")
            type("Karya Uji")
            tap("Simpan", exact = true)
            scrollTo("Karyaku")
            scrollTo("Menu Karya Uji") // karya masuk daftar Karyaku
        }
        step("profil dan pengaturan") {
            tab("PROFILE")
            waitFor("Pencapaian").let { scrollTo("Pengaturan") }
            tap("Coba mode diam")
            waitFor("Sentuh untuk kembali").click()
            Thread.sleep(600)
            scrollTo("Kunci / keluar")
        }
        step("keluar dan masuk lagi") {
            tap("Kunci / keluar")
            scrollTo("Konfirmasi")
            tap("Ya, keluar", exact = true)
            waitFor("Masukkan PIN", 20_000)
            pin("1234")
            waitRes("tab-HOME", 40_000)
        }
        if (gagal.isNotEmpty()) fail("${gagal.size} langkah gagal:\n" + gagal.joinToString("\n"))
    }
}
