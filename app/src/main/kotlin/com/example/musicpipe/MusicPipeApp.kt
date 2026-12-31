package com.example.musicpipe

import android.app.Application
import com.example.musicpipe.data.DownloaderImpl
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization

class MusicPipeApp : Application() {
  override fun onCreate() {
    super.onCreate()
    // Initialize NewPipeExtractor with OkHttp downloader (zero Google Play Services)
    NewPipe.init(
      DownloaderImpl.getInstance(),
      Localization.DEFAULT,
      ContentCountry.DEFAULT,
    )
  }
}
