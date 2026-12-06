package com.fajralarm.core

import android.content.Context
import android.content.SharedPreferences

data class Place(val lat: Double, val lng: Double)

/** Named Fajr conventions. [angle] = degrees the sun is below the horizon. */
enum class Method(val label: String, val angle: Double?) {
    MWL("Muslim World League · 18°", 18.0),
    ISNA("ISNA (North America) · 15°", 15.0),
    EGYPT("Egyptian Authority · 19.5°", 19.5),
    MAKKAH("Umm al-Qura (Makkah) · 18.5°", 18.5),
    KARACHI("Univ. of Islamic Sciences, Karachi · 18°", 18.0),
    TEHRAN("Univ. of Tehran · 17.7°", 17.7),
    CUSTOM("Custom degree", null),
}

/** All user settings in one small SharedPreferences file (no extra libraries). */
class Settings(context: Context) {
    private val p: SharedPreferences =
        context.applicationContext.getSharedPreferences("fajr_settings", Context.MODE_PRIVATE)

    var enabled: Boolean
        get() = p.getBoolean("enabled", true)
        set(v) = p.edit().putBoolean("enabled", v).apply()

    var method: Method
        get() = runCatching { Method.valueOf(p.getString("method", Method.MWL.name)!!) }.getOrDefault(Method.MWL)
        set(v) = p.edit().putString("method", v.name).apply()

    var customAngle: Float
        get() = p.getFloat("custom_angle", 18f)
        set(v) = p.edit().putFloat("custom_angle", v).apply()

    val fajrAngle: Double get() = method.angle ?: customAngle.toDouble()

    var alarmCount: Int
        get() = p.getInt("alarm_count", FajrPlan.DEFAULT_ALARMS)
        set(v) = p.edit().putInt("alarm_count", v.coerceIn(1, FajrPlan.MAX_ALARMS)).apply()

    var sentencesToSolve: Int
        get() = p.getInt("sentences", 2)
        set(v) = p.edit().putInt("sentences", v.coerceIn(1, 5)).apply()

    var soundId: String
        get() = p.getString("sound", Tracks.all.first().id)!!
        set(v) = p.edit().putString("sound", v).apply()

    var autoLocation: Boolean
        get() = p.getBoolean("auto_location", true)
        set(v) = p.edit().putBoolean("auto_location", v).apply()

    /** Last location fetched automatically (cached so background rescheduling never needs GPS). */
    var autoPlace: Place?
        get() = readPlace("auto")
        set(v) = writePlace("auto", v)

    var manualPlace: Place?
        get() = readPlace("manual")
        set(v) = writePlace("manual", v)

    /** The place actually used for calculations. */
    val place: Place? get() = if (autoLocation) autoPlace ?: manualPlace else manualPlace ?: autoPlace

    /** ISO date (yyyy-MM-dd) of the latest Fajr whose challenge was solved; that day's remaining alarms are cancelled. */
    var solvedDay: String
        get() = p.getString("solved_day", "")!!
        set(v) = p.edit().putString("solved_day", v).apply()

    /** True when the system refused to schedule exact alarms (permission missing). Shown as a setup item. */
    var alarmsBlocked: Boolean
        get() = p.getBoolean("alarms_blocked", false)
        set(v) = p.edit().putBoolean("alarms_blocked", v).apply()

    private fun readPlace(k: String): Place? =
        if (p.contains("${k}_lat")) Place(p.getFloat("${k}_lat", 0f).toDouble(), p.getFloat("${k}_lng", 0f).toDouble()) else null

    private fun writePlace(k: String, v: Place?) {
        val e = p.edit()
        if (v == null) e.remove("${k}_lat").remove("${k}_lng")
        else e.putFloat("${k}_lat", v.lat.toFloat()).putFloat("${k}_lng", v.lng.toFloat())
        e.apply()
    }
}
