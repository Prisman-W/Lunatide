package com.lunatide.app.data

enum class Mood(val label: String, val card: String) {
    TENANG("Tenang", "SANG BULAN"),
    SEMANGAT("Semangat", "SANG KOMET"),
    FOKUS("Fokus", "SANG MENARA JAM"),
    SENDU("Sendu", "SANG HUJAN"),
}

enum class Style(val label: String) { LOFI("Lo-fi"), POP("Pop"), DREAM("Mimpi"), DRIVE("Kencang") }

/** Lagu sintesis (uri == null) atau file audio dari perangkat. */
data class Track(
    val id: String,
    val title: String,
    val mood: Mood,
    val style: Style = Style.LOFI,
    val bpm: Int = 90,
    val root: Int = 57,
    val seed: Int = 1,
    val bars: Int = 24,
    val artist: String = "Lunatide Synth",
    val uri: String? = null,
    val localDurationMs: Long = 0,
    val artwork: String? = null,
) {
    val durationMs: Long get() = if (uri != null) localDurationMs else bars * 240_000L / bpm
    val isOnline: Boolean get() = uri?.startsWith("audius:") == true || uri?.startsWith("yt:") == true
    val sourceLabel: String? get() = when {
        uri?.startsWith("yt:") == true -> "YouTube Music"
        uri?.startsWith("audius:") == true -> "Audius"
        else -> null
    }
}

object Catalog {
    val songs = listOf(
        Track("s0", "Pasang Tengah Malam", Mood.TENANG, Style.LOFI, 92, 57, 3, 24),
        Track("s1", "Neon di Peron Terakhir", Mood.SEMANGAT, Style.POP, 118, 52, 10, 32),
        Track("s2", "Kaca Biru", Mood.TENANG, Style.DREAM, 76, 60, 17, 20),
        Track("s3", "Sprint Bulan Purnama", Mood.SEMANGAT, Style.DRIVE, 140, 50, 24, 40),
        Track("s4", "Hujan di Atap Asrama", Mood.SENDU, Style.LOFI, 84, 55, 31, 22),
        Track("s5", "Lift ke Dasar Laut", Mood.FOKUS, Style.DREAM, 100, 53, 38, 24),
        Track("s6", "Detak Kota Tidur", Mood.FOKUS, Style.POP, 108, 48, 45, 28),
        Track("s7", "Surat Tak Terkirim", Mood.SENDU, Style.DREAM, 70, 58, 52, 18),
    )
}

data class Profile(
    val name: String,
    val salt: String = "",
    val pinHash: String = "",
    val likes: List<String> = emptyList(),
    val playlists: Map<String, List<String>> = mapOf("Putaran Malam" to listOf("s0", "s4", "s2")),
    val history: List<String> = emptyList(),
    val playCounts: Map<String, Int> = emptyMap(),
    val dailySeconds: Map<String, Int> = emptyMap(),
    val studio: List<Track> = emptyList(),
    val xp: Int = 0,
    val calm: Boolean = false,
    val idleSeconds: Int = 45,
    val eqPreset: Int = 0,
    val logins: List<Long> = emptyList(),
    val questClaimed: String = "",
    val wifiOnly: Boolean = false,
    val guest: Boolean = false,
) {
    val level get() = xp / 100 + 1
    val rank get() = RANKS[((level - 1) / 2).coerceAtMost(RANKS.lastIndex)]
    val totalPlays get() = playCounts.values.sum()
    val totalSeconds get() = dailySeconds.values.sum()

    companion object {
        val RANKS = listOf("Pendengar Baru", "Penjaga Malam", "Pemburu Nada", "Penyelam Bunyi", "Penguasa Pasang", "Legenda Purnama")
    }
}

data class Achievement(val title: String, val hint: String, val done: Boolean)

fun achievements(p: Profile) = listOf(
    Achievement("Riak Pertama", "Putar 1 lagu", p.totalPlays >= 1),
    Achievement("Arus Deras", "Putar 25 lagu", p.totalPlays >= 25),
    Achievement("Kolektor Hati", "Sukai 5 lagu", p.likes.size >= 5),
    Achievement("Komposer Malam", "Buat 1 lagu di Studio", p.studio.isNotEmpty()),
    Achievement("Penyelam Dalam", "Dengarkan 30 menit", p.totalSeconds >= 1800),
    Achievement("Purnama", "Capai level 5", p.level >= 5),
)
