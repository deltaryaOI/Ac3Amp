package com.ac3amp.player.data

import android.content.Context
import com.ac3amp.player.audio.EqSettings
import org.json.JSONArray
import org.json.JSONObject

class Prefs(context: Context) {
    private val p = context.applicationContext.getSharedPreferences("ac3amp", Context.MODE_PRIVATE)

    fun loadEq(): EqSettings {
        val bands = p.getString("bands", null)?.split(',')?.mapNotNull { it.toFloatOrNull() }
        return EqSettings(
            enabled = p.getBoolean("eqOn", true),
            preampDb = p.getFloat("preamp", 0f),
            bandsDb = if (bands?.size == 10) bands else List(10) { 0f },
            bassDb = p.getFloat("bass", 0f),
            trebleDb = p.getFloat("treble", 0f),
            balance = p.getFloat("balance", 0f),
            mono = p.getBoolean("mono", false),
        )
    }

    fun saveEq(s: EqSettings) {
        p.edit()
            .putBoolean("eqOn", s.enabled)
            .putFloat("preamp", s.preampDb)
            .putString("bands", s.bandsDb.joinToString(","))
            .putFloat("bass", s.bassDb)
            .putFloat("treble", s.trebleDb)
            .putFloat("balance", s.balance)
            .putBoolean("mono", s.mono)
            .apply()
    }

    var favorites: Set<String>
        get() = p.getStringSet("fav", emptySet())!!.toSet()
        set(v) = p.edit().putStringSet("fav", v).apply()

    var folders: Set<String>
        get() = p.getStringSet("folders", emptySet())!!.toSet()
        set(v) = p.edit().putStringSet("folders", v).apply()

    var bitPerfect: Boolean
        get() = p.getBoolean("bitPerfect", false)
        set(v) = p.edit().putBoolean("bitPerfect", v).apply()

    var shuffle: Boolean
        get() = p.getBoolean("shuffle", false)
        set(v) = p.edit().putBoolean("shuffle", v).apply()

    var repeat: Int
        get() = p.getInt("repeat", 0)
        set(v) = p.edit().putInt("repeat", v).apply()

    /** Antrean terakhir: daftar (uri, judul, artis), indeks, dan posisi. */
    fun saveQueue(items: List<Triple<String, String, String>>, index: Int, positionMs: Long) {
        val array = JSONArray()
        items.forEach { array.put(JSONObject().put("u", it.first).put("t", it.second).put("a", it.third)) }
        p.edit().putString("queue", array.toString()).putInt("qIndex", index).putLong("qPos", positionMs).apply()
    }

    fun loadQueue(): Triple<List<Triple<String, String, String>>, Int, Long> {
        val items = try {
            val array = JSONArray(p.getString("queue", "[]"))
            (0 until array.length()).map {
                val o = array.getJSONObject(it)
                Triple(o.getString("u"), o.optString("t"), o.optString("a"))
            }
        } catch (_: Exception) {
            emptyList()
        }
        return Triple(items, p.getInt("qIndex", 0), p.getLong("qPos", 0))
    }
}
