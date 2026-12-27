package app.seamate.di

import app.seamate.BuildConfig
import app.seamate.core.source.*
import app.seamate.data.*
import app.seamate.data.net.*
import android.content.Context
import androidx.room.Room
import app.seamate.data.db.ShipDb
import dagger.*
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

/** Names the app and a page where its author can be reached. It says nothing about the user. */
const val USER_AGENT = "SeaMate/${BuildConfig.VERSION_NAME} (${BuildConfig.CONTACT})"

@Module @InstallIn(SingletonComponent::class)
object NetworkModule {
    @Provides @Singleton
    fun http(keys: KeyVault, calls: Calls): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS).readTimeout(30, TimeUnit.SECONDS)
        .dispatcher(Dispatcher().apply { maxRequestsPerHost = 12 })
        .addInterceptor { chain ->
            val r = chain.request().newBuilder().header("User-Agent", USER_AGENT)
            // A key travels only to the service it belongs to, and never as part of an address. A key under test comes with the request.
            if (chain.request().header("Authorization") == null) Service.entries.find { chain.request().url.host in it.hosts }?.let(keys::read)?.let { r.header("Authorization", "Bearer $it") }
            calls.counted(chain.request()) { chain.proceed(r.build()) }
        }.build()

    private fun retrofit(http: OkHttpClient, base: String) = Retrofit.Builder().baseUrl(base).client(http)
        .addConverterFactory(OpenWaters.json.asConverterFactory("application/json".toMediaType())).build()

    @Provides @Singleton fun openWaters(http: OkHttpClient): OpenWatersApi = retrofit(http, OpenWatersSource.BASE + "/").create(OpenWatersApi::class.java)
    @Provides @Singleton fun registers(http: OkHttpClient): RegistersApi = retrofit(http, OpenWatersSource.BASE + "/").create(RegistersApi::class.java)
    @Provides @Singleton fun source(s: OpenWatersSource): VesselDataSource = s
    @Provides @Singleton fun area(s: PelyrArea): AreaSource = s

    @Provides @Singleton fun db(@ApplicationContext context: Context): ShipDb = Room.databaseBuilder(context, ShipDb::class.java, "ships.db").build()
}
