package com.meta.wearable.dat.externalsampleapps.cameraaccess.wound

import android.util.Log
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

object WoundConfig {
  // Physical phone via `adb reverse tcp:8787 tcp:8787` — works over USB regardless of Wi-Fi.
  // For Wi-Fi without USB, change to "http://<laptop-lan-ip>:8787".
  // For emulator, change to "http://10.0.2.2:8787".
  var baseUrl: String = "http://localhost:8787"
}

class WoundApi(private val baseUrl: String = WoundConfig.baseUrl) {
  private val tag = "WoundApi"

  suspend fun createSession(): String =
      withContext(Dispatchers.IO) {
        val response = postJson("/session", "{}")
        JSONObject(response).getString("sessionId")
      }

  suspend fun postPhoto(sessionId: String, jpegBase64: String, note: String? = null) =
      withContext(Dispatchers.IO) {
        val body =
            JSONObject().apply {
              put("base64", jpegBase64)
              put("mediaType", "image/jpeg")
              if (note != null) put("note", note)
            }
        postJson("/session/$sessionId/photo", body.toString())
      }

  suspend fun postTranscript(sessionId: String, text: String) =
      withContext(Dispatchers.IO) {
        val body = JSONObject().put("text", text)
        postJson("/session/$sessionId/transcript", body.toString())
      }

  suspend fun escalate(sessionId: String, reason: String) =
      withContext(Dispatchers.IO) {
        val body = JSONObject().put("reason", reason)
        postJson("/session/$sessionId/escalate", body.toString())
      }

  suspend fun synthesize(sessionId: String) =
      withContext(Dispatchers.IO) {
        postJson("/session/$sessionId/synthesize", "{}")
      }

  suspend fun getNext(sessionId: String): String =
      withContext(Dispatchers.IO) {
        val conn = (URL("$baseUrl/session/$sessionId/next").openConnection() as HttpURLConnection)
            .apply { requestMethod = "GET"; connectTimeout = 5000; readTimeout = 10000 }
        try {
          val body = conn.inputStream.bufferedReader().use { it.readText() }
          JSONObject(body).optString("sentence", "I don't have a reminder yet.")
        } finally {
          conn.disconnect()
        }
      }

  // Fire-and-await: returns after the backend's `say` subprocess exits, so the
  // caller can use it as a "speech finished" signal (e.g., to gate STT startup).
  suspend fun postSpeak(text: String) =
      withContext(Dispatchers.IO) {
        runCatching {
          val body = JSONObject().put("text", text)
          postJson("/speak", body.toString())
        }.onFailure { Log.w(tag, "speak failed: ${it.message}") }
        Unit
      }

  suspend fun fetchTtsMp3(text: String): ByteArray =
      withContext(Dispatchers.IO) {
        val conn = openPost("/tts")
        try {
          val body = JSONObject().put("text", text).toString()
          conn.outputStream.use { it.write(body.toByteArray()) }
          val code = conn.responseCode
          if (code !in 200..299) {
            Log.w(tag, "tts response $code")
            return@withContext ByteArray(0)
          }
          conn.inputStream.use { it.readBytes() }
        } finally {
          conn.disconnect()
        }
      }

  fun streamChartNote(
      scope: CoroutineScope,
      sessionId: String,
  ): Pair<ReceiveChannel<ChartNote>, Job> {
    val channel = Channel<ChartNote>(Channel.UNLIMITED)
    val job =
        scope.launch(Dispatchers.IO) {
          try {
            val url = URL("$baseUrl/session/$sessionId/stream")
            val conn = (url.openConnection() as HttpURLConnection).apply {
              setRequestProperty("Accept", "text/event-stream")
              connectTimeout = 5000
              readTimeout = 0
            }
            BufferedReader(InputStreamReader(conn.inputStream)).use { reader ->
              val buffer = StringBuilder()
              var line: String?
              while (reader.readLine().also { line = it } != null) {
                ensureActive()
                val ln = line!!
                if (ln.isEmpty()) {
                  if (buffer.isNotEmpty()) {
                    val payload = buffer.toString()
                    buffer.clear()
                    runCatching { ChartNote.fromJson(JSONObject(payload)) }
                        .onSuccess { channel.trySend(it) }
                        .onFailure { Log.w(tag, "bad SSE payload: $payload", it) }
                  }
                } else if (ln.startsWith("data:")) {
                  buffer.append(ln.removePrefix("data:").trimStart())
                }
              }
            }
          } catch (e: Exception) {
            Log.w(tag, "SSE stream ended: ${e.message}")
          } finally {
            channel.close()
          }
        }
    return channel to job
  }

  private fun openPost(path: String): HttpURLConnection {
    val url = URL("$baseUrl$path")
    return (url.openConnection() as HttpURLConnection).apply {
      requestMethod = "POST"
      doOutput = true
      setRequestProperty("Content-Type", "application/json")
      connectTimeout = 5000
      readTimeout = 60000
    }
  }

  @Throws(IOException::class)
  private fun postJson(path: String, bodyJson: String): String {
    val conn = openPost(path)
    return try {
      conn.outputStream.use { it.write(bodyJson.toByteArray()) }
      val code = conn.responseCode
      val stream = if (code in 200..299) conn.inputStream else conn.errorStream
      val body = stream?.bufferedReader()?.use { it.readText() } ?: ""
      if (code !in 200..299) throw IOException("HTTP $code on $path: $body")
      body
    } finally {
      conn.disconnect()
    }
  }
}
