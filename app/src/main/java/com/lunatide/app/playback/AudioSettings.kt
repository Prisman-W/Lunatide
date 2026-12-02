package com.lunatide.app.playback

import kotlinx.coroutines.flow.MutableStateFlow

sealed interface SleepMode {
    data object Off : SleepMode
    data object EndOfTrack : SleepMode
    data class At(val deadline: Long, val minutes: Int, val finishSong: Boolean, val fade: Boolean) : SleepMode
}

/** Dibagi antara UI dan service (satu proses). Timer tetap jalan saat layar mati. */
object AudioSettings {
    val sleep = MutableStateFlow<SleepMode>(SleepMode.Off)
    val eqPreset = MutableStateFlow(0)
    val eqNames = listOf("Datar", "Dentum", "Jernih", "Hangat")

    /** Penguatan (dB) untuk frekuensi rendah, tengah, tinggi. */
    val eqGains = listOf(
        Triple(0, 0, 0), Triple(8, 0, 0), Triple(-3, 0, 7), Triple(4, 1, -6),
    )
}
