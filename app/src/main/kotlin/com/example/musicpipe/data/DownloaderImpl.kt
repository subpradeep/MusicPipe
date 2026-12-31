package com.example.musicpipe.data

import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * OkHttp-backed Downloader for NewPipeExtractor, modeled on TeamNewPipe/NewPipe's DownloaderImpl.
 * Operates completely independently of Google Play Services.
 */
class DownloaderImpl private constructor() : Downloader() {

  val client: OkHttpClient = OkHttpClient.Builder()
    .readTimeout(30, TimeUnit.SECONDS)
    .connectTimeout(20, TimeUnit.SECONDS)
    .followRedirects(true)
    .followSslRedirects(true)
    .build()

  @Throws(IOException::class, ReCaptchaException::class)
  override fun execute(request: Request): Response {
    val httpMethod = request.httpMethod()
    val url = request.url()
    val headers = request.headers()
    val dataToSend = request.dataToSend()

    val body = when {
      dataToSend != null -> {
        val contentType = headers.entries
          .firstOrNull { it.key.equals("Content-Type", ignoreCase = true) }
          ?.value?.firstOrNull()
          ?.toMediaTypeOrNull()
        dataToSend.toRequestBody(contentType)
      }
      httpMethod == "POST" || httpMethod == "PUT" -> ByteArray(0).toRequestBody(null)
      else -> null
    }

    val okBuilder = okhttp3.Request.Builder()
      .method(httpMethod, body)
      .url(url)
      .header("User-Agent", USER_AGENT)

    var hasAcceptLanguage = false
    for ((name, values) in headers) {
      if (name.equals("Accept-Language", ignoreCase = true)) hasAcceptLanguage = true
      if (values.size > 1) {
        okBuilder.removeHeader(name)
        for (value in values) okBuilder.addHeader(name, value)
      } else if (values.size == 1) {
        okBuilder.header(name, values[0])
      }
    }

    if (!hasAcceptLanguage) {
      okBuilder.addHeader("Accept-Language", "en-US,en;q=0.9")
    }

    // Pass YouTube consent cookie so EU/regional endpoints return full streams directly
    if (url.contains("youtube.com", ignoreCase = true) && !headers.containsKey("Cookie")) {
      okBuilder.header("Cookie", YOUTUBE_CONSENT_COOKIE)
    }

    client.newCall(okBuilder.build()).execute().use { okResponse ->
      if (okResponse.code == 429) {
        throw ReCaptchaException("reCaptcha Challenge requested", url)
      }

      val responseBody = okResponse.body?.string().orEmpty()
      val responseHeaders = mutableMapOf<String, List<String>>()
      for (name in okResponse.headers.names()) {
        responseHeaders[name] = okResponse.headers.values(name)
      }

      return Response(
        okResponse.code,
        okResponse.message,
        responseHeaders,
        responseBody,
        okResponse.request.url.toString(),
      )
    }
  }

  companion object {
    const val USER_AGENT =
      "Mozilla/5.0 (Windows NT 10.0; rv:128.0) Gecko/20100101 Firefox/128.0"
    private const val YOUTUBE_CONSENT_COOKIE = "SOCS=CAI"

    @Volatile
    private var instance: DownloaderImpl? = null

    fun getInstance(): DownloaderImpl =
      instance ?: synchronized(this) {
        instance ?: DownloaderImpl().also { instance = it }
      }
  }
}
