package app.seamate.data

import android.content.Context
import app.seamate.core.ship.*
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.*
import java.time.*
import javax.inject.*

enum class Theme(val label: String) { SYSTEM("Like the phone"), LIGHT("Light"), DARK("Dark") }

/** What the user chose, kept between starts. */
@Singleton
class Settings @Inject constructor(@ApplicationContext context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    inner class Choice(private val key: String, default: Boolean) {
        private val state = MutableStateFlow(prefs.getBoolean(key, default))
        val now: StateFlow<Boolean> = state
        fun set(on: Boolean) { state.value = on; prefs.edit().putBoolean(key, on).apply() }
    }

    inner class Pick<T : Enum<T>>(private val key: String, all: List<T>) {
        private val state = MutableStateFlow(prefs.getString(key, null).let { n -> all.find { it.name == n } } ?: all.first())
        val now: StateFlow<T> = state
        fun set(to: T) { state.value = to; prefs.edit().putString(key, to.name).apply() }
    }

    val theme = Pick("theme", Theme.entries)
    val units = Pick("units", Units.entries)
    /** Company logos on the map and on ship cards. */
    val logos = Choice("logos", true)
    /** Buoys, lights and other marks from OpenSeaMap. */
    val seamarks = Choice("seamarks", false)
    /** Whether the reason for the location request was shown already. */
    val locationExplained = Choice("location-explained", false)

    /** Searches left at VesselAPI in the current month. */
    var vesselApiLeft: Int
        get() = if (prefs.getString("vesselapi-month", null) == month()) prefs.getInt("vesselapi-left", VESSEL_API_MONTHLY) else VESSEL_API_MONTHLY
        set(v) = prefs.edit().putInt("vesselapi-left", v.coerceAtLeast(0)).putString("vesselapi-month", month()).apply()
    private fun month() = YearMonth.now(ZoneOffset.UTC).toString()

    /** Ship categories the user switched off. */
    val hidden = MutableStateFlow(prefs.getStringSet("hidden", null).orEmpty().mapNotNull { n -> VesselCategory.entries.find { it.name == n } }.toSet())
    fun toggle(c: VesselCategory) = hide(hidden.value.let { if (c in it) it - c else it + c })
    fun hide(all: Set<VesselCategory>) { hidden.value = all; prefs.edit().putStringSet("hidden", all.map { it.name }.toSet()).apply() }

    /** Where the map was last: latitude, longitude, zoom. */
    var camera: Triple<Double, Double, Double>
        get() = prefs.getString("camera", null)?.split(',')?.mapNotNull(String::toDoubleOrNull)?.takeIf { it.size == 3 }?.let { Triple(it[0], it[1], it[2]) } ?: Triple(51.2, 2.4, 6.8)
        set(v) = prefs.edit().putString("camera", "${v.first},${v.second},${v.third}").apply()

    companion object { const val VESSEL_API_MONTHLY = 150 }
}
