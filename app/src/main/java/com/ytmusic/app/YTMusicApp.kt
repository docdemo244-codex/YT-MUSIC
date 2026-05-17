package com.ytmusic.app

import android.app.Application
import com.ytmusic.app.data.api.YTMusicDownloader
import com.ytmusic.app.di.appModule
import com.ytmusic.app.utils.ErrorReporter
import com.ytmusic.app.utils.GlobalExceptionHandler
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import org.schabi.newpipe.extractor.NewPipe

class YTMusicApp : Application() {
    override fun onCreate() {
        super.onCreate()
        ErrorReporter.init(this)
        GlobalExceptionHandler.register(this)
        
        // Inicializar NewPipeExtractor con nuestro downloader OkHttp personalizado
        // CRÍTICO: debe hacerse antes de cualquier llamada a la API de YouTube
        NewPipe.init(
            YTMusicDownloader.getInstance(),
            org.schabi.newpipe.extractor.localization.Localization.fromLocale(java.util.Locale("es", "CL")),
            org.schabi.newpipe.extractor.localization.ContentCountry("CL")
        )

        // Setup Coil with headers
        val imageLoader = coil.ImageLoader.Builder(this)
            .okHttpClient {
                okhttp3.OkHttpClient.Builder()
                    .addInterceptor { chain ->
                        val request = chain.request().newBuilder()
                            .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36")
                            .header("Referer", "https://music.youtube.com/")
                            .build()
                        chain.proceed(request)
                    }
                    .build()
            }
            .build()
        coil.Coil.setImageLoader(imageLoader)

        startKoin {
            androidContext(this@YTMusicApp)
            modules(appModule)
        }
    }
}
