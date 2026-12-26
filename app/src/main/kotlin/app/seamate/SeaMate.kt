package app.seamate

import android.app.Application
import dagger.hilt.android.HiltAndroidApp
import coil3.*
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade
import okhttp3.OkHttpClient
import org.maplibre.android.MapLibre
import org.maplibre.android.module.http.HttpRequestUtil
import javax.inject.Inject

@HiltAndroidApp
class SeaMate : Application(), SingletonImageLoader.Factory {
    @Inject lateinit var http: OkHttpClient

    override fun onCreate() {
        super.onCreate()
        MapLibre.getInstance(this)
        // Map tiles go through the app's own client, so they carry its name as well. Open Waters refuses requests without one.
        HttpRequestUtil.setOkHttpClient(http)
    }

    override fun newImageLoader(context: PlatformContext) = ImageLoader.Builder(context).components { add(OkHttpNetworkFetcherFactory({ http })) }.crossfade(true).build()
}
