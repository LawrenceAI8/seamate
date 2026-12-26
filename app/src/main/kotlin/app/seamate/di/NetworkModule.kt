package app.seamate.di

import app.seamate.BuildConfig
import dagger.*
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import okhttp3.*
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

/** Names the app and a page where its author can be reached. It says nothing about the user. */
const val USER_AGENT = "SeaMate/${BuildConfig.VERSION_NAME} (${BuildConfig.CONTACT})"

@Module @InstallIn(SingletonComponent::class)
object NetworkModule {
    @Provides @Singleton
    fun http(): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS).readTimeout(30, TimeUnit.SECONDS)
        .dispatcher(Dispatcher().apply { maxRequestsPerHost = 12 })
        .addInterceptor { it.proceed(it.request().newBuilder().header("User-Agent", USER_AGENT).build()) }
        .build()
}
