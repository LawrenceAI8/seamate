package app.seamate

import android.app.Application
import dagger.hilt.android.HiltAndroidApp
import okhttp3.OkHttpClient
import org.maplibre.android.MapLibre
import org.maplibre.android.module.http.HttpRequestUtil
import javax.inject.Inject

@HiltAndroidApp
class SeaMate : Application() {
    @Inject lateinit var http: OkHttpClient

    override fun onCreate() {
        super.onCreate()
        MapLibre.getInstance(this)
        // Map tiles go through the app's own client, so they carry its name as well. Open Waters refuses requests without one.
        HttpRequestUtil.setOkHttpClient(http)
    }
}
