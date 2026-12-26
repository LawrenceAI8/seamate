package app.seamate.data

import android.content.Context
import app.seamate.core.ship.VesselCategory
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.*
import javax.inject.*

/** What the user chose, kept between starts. */
@Singleton
class Settings @Inject constructor(@ApplicationContext context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    inner class Choice(private val key: String, default: Boolean) {
        private val state = MutableStateFlow(prefs.getBoolean(key, default))
        val now: StateFlow<Boolean> = state
        fun set(on: Boolean) { state.value = on; prefs.edit().putBoolean(key, on).apply() }
    }

    /** Buoys, lights and other marks from OpenSeaMap. */
    val seamarks = Choice("seamarks", false)
    /** Whether the reason for the location request was shown already. */
    val locationExplained = Choice("location-explained", false)

    /** Calls left this month at VesselAPI, as it said last. -1 before the first answer. */
    val vesselApiLeft = MutableStateFlow(prefs.getInt("vesselapi-left", -1))

    init { vesselApiLeft.onEach { if (it >= 0) prefs.edit().putInt("vesselapi-left", it).apply() }.launchIn(kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Default)) }

    /** Ship categories the user switched off. */
    val hidden = MutableStateFlow(prefs.getStringSet("hidden", null).orEmpty().mapNotNull { n -> VesselCategory.entries.find { it.name == n } }.toSet())
    fun toggle(c: VesselCategory) = hide(hidden.value.let { if (c in it) it - c else it + c })
    fun hide(all: Set<VesselCategory>) { hidden.value = all; prefs.edit().putStringSet("hidden", all.map { it.name }.toSet()).apply() }

    /** Where the map was last: latitude, longitude, zoom. */
    var camera: Triple<Double, Double, Double>
        get() = prefs.getString("camera", null)?.split(',')?.mapNotNull(String::toDoubleOrNull)?.takeIf { it.size == 3 }?.let { Triple(it[0], it[1], it[2]) } ?: Triple(51.2, 2.4, 6.8)
        set(v) = prefs.edit().putString("camera", "${v.first},${v.second},${v.third}").apply()
}
