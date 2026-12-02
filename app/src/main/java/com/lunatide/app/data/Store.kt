package com.lunatide.app.data

import android.content.Context
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

data class Session(val user: String, val expiresAt: Long)

object Pin {
    fun newSalt(): String = Base64.encodeToString(ByteArray(16).also { SecureRandom().nextBytes(it) }, Base64.NO_WRAP)

    fun hash(pin: String, salt: String): String {
        val spec = PBEKeySpec(pin.toCharArray(), Base64.decode(salt, Base64.NO_WRAP), 60_000, 256)
        val bytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        return Base64.encodeToString(bytes, Base64.NO_WRAP)
    }
}

class Store(context: Context) {
    private val prefs = context.getSharedPreferences("lunatide", Context.MODE_PRIVATE)

    fun profiles(): List<Profile> {
        val root = JSONObject(prefs.getString("profiles", "{}") ?: "{}")
        return root.keys().asSequence().map { decode(root.getJSONObject(it)) }.sortedBy { it.name }.toList()
    }

    fun save(p: Profile) {
        if (p.guest) return
        val root = JSONObject(prefs.getString("profiles", "{}") ?: "{}")
        root.put(p.name, encode(p))
        prefs.edit().putString("profiles", root.toString()).apply()
    }

    fun delete(name: String) {
        val root = JSONObject(prefs.getString("profiles", "{}") ?: "{}")
        root.remove(name)
        prefs.edit().putString("profiles", root.toString()).apply()
    }

    var session: Session?
        get() = prefs.getString("session_user", null)?.let { Session(it, prefs.getLong("session_exp", 0)) }
        set(v) {
            val e = prefs.edit()
            if (v == null) e.remove("session_user").remove("session_exp")
            else e.putString("session_user", v.user).putLong("session_exp", v.expiresAt)
            e.apply()
        }

    /** Disimpan agar penguncian tidak hilang saat aplikasi ditutup. */
    var lockUntil: Long
        get() = prefs.getLong("lock_until", 0)
        set(v) = prefs.edit().putLong("lock_until", v).apply()
    var failedTries: Int
        get() = prefs.getInt("fails", 0)
        set(v) = prefs.edit().putInt("fails", v).apply()

    private fun <T> map(m: Map<String, T>, f: (T) -> Any) = JSONObject().also { o -> m.forEach { (k, v) -> o.put(k, f(v)) } }
    private fun JSONArray.strings() = List(length()) { getString(it) }
    private fun JSONObject.intMap() = keys().asSequence().associateWith { getInt(it) }

    private fun encode(p: Profile) = JSONObject()
        .put("name", p.name).put("salt", p.salt).put("pin", p.pinHash)
        .put("likes", JSONArray(p.likes))
        .put("playlists", map(p.playlists) { JSONArray(it) })
        .put("history", JSONArray(p.history))
        .put("counts", map(p.playCounts) { it })
        .put("daily", map(p.dailySeconds) { it })
        .put("studio", JSONArray().also { a ->
            p.studio.forEach {
                a.put(JSONObject().put("id", it.id).put("title", it.title).put("mood", it.mood.name)
                    .put("style", it.style.name).put("bpm", it.bpm).put("root", it.root)
                    .put("seed", it.seed).put("bars", it.bars))
            }
        })
        .put("xp", p.xp).put("calm", p.calm).put("idle", p.idleSeconds).put("eq", p.eqPreset)
        .put("logins", JSONArray(p.logins)).put("quest", p.questClaimed).put("wifiOnly", p.wifiOnly)

    private fun decode(o: JSONObject): Profile {
        val lists = o.getJSONObject("playlists")
        val studio = o.getJSONArray("studio")
        val logins = o.getJSONArray("logins")
        return Profile(
            name = o.getString("name"), salt = o.getString("salt"), pinHash = o.getString("pin"),
            likes = o.getJSONArray("likes").strings(),
            playlists = lists.keys().asSequence().associateWith { lists.getJSONArray(it).strings() },
            history = o.getJSONArray("history").strings(),
            playCounts = o.getJSONObject("counts").intMap(),
            dailySeconds = o.getJSONObject("daily").intMap(),
            studio = List(studio.length()) { i ->
                val t = studio.getJSONObject(i)
                Track(t.getString("id"), t.getString("title"), Mood.valueOf(t.getString("mood")),
                    Style.valueOf(t.getString("style")), t.getInt("bpm"), t.getInt("root"),
                    t.getInt("seed"), t.getInt("bars"), artist = "Studiomu")
            },
            xp = o.getInt("xp"), calm = o.getBoolean("calm"), idleSeconds = o.getInt("idle"),
            eqPreset = o.getInt("eq"), logins = List(logins.length()) { logins.getLong(it) },
            questClaimed = o.getString("quest"),
            wifiOnly = o.optBoolean("wifiOnly", false),
        )
    }
}
