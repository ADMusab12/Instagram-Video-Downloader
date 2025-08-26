package com.codetech.instagramvideodownloader.presentation.viewmodel

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.util.Log
import android.widget.Toast
import androidx.lifecycle.ViewModel
import com.codetech.instagramvideodownloader.abstraction.DownloadUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

class DownloadViewModel: ViewModel() {
    companion object {
        const val BASE_URL = "https://script.google.com/macros/s/AKfycbyHQ9twIO2CKf4TFsPDHrB2JARDK66yVDlUrmPukDefHnWsAAnRuFjE8DR1R-qU-nC9/"
    }

    private val _uiState = MutableStateFlow(DownloadUiState())
    val uiState: StateFlow<DownloadUiState> = _uiState.asStateFlow()

    suspend fun downloadVideo(instagramUrl: String, context: Context) {
        _uiState.value = DownloadUiState(isLoading = true)

        try {
            Log.d("instadown", "downloadVideo: instagramUrl $instagramUrl")
            // Validate Instagram URL
            if (!isValidInstagramUrl(instagramUrl)) {
                _uiState.value = DownloadUiState(
                    message = "Please enter a valid Instagram URL",
                    isError = true
                )
                return
            }

            // Get video download URL from the API
            val downloadUrl = getVideoDownloadUrl(instagramUrl)
            Log.d("instadown", "downloadVideo: downloadUrl $downloadUrl")
            if (downloadUrl != null) {
                // Start download using DownloadManager
                startDownload(downloadUrl, context)
                _uiState.value = DownloadUiState(
                    message = "Download started! Check your notifications.",
                    isError = false
                )
            } else {
                _uiState.value = DownloadUiState(
                    message = "Failed to get download URL. Please check the Instagram URL and try again.",
                    isError = true
                )
            }
        } catch (e: Exception) {
            Log.e("instadown", "downloadVideo: Exception ${e.message}")
            _uiState.value = DownloadUiState(
                message = "Error: ${e.message ?: "Unknown error occurred"}",
                isError = true
            )
        }
    }

    private fun isValidInstagramUrl(url: String): Boolean {
        return url.contains("instagram.com") &&
                (url.contains("/p/") || url.contains("/reel/") || url.contains("/tv/"))
    }

    private suspend fun getVideoDownloadUrl(instagramUrl: String): String? {
        return withContext(Dispatchers.IO) {
            try {
                val encodedUrl = URLEncoder.encode(instagramUrl, "UTF-8")
                val apiUrl = "${BASE_URL}exec?u=$encodedUrl"

                val url = URL(apiUrl)
                val connection = url.openConnection() as HttpURLConnection
                connection.requestMethod = "GET"
                connection.connectTimeout = 30000
                connection.readTimeout = 30000

                val responseCode = connection.responseCode
                Log.d("instadown", "getVideoDownloadUrl: responseCode $responseCode")

                if (responseCode == HttpURLConnection.HTTP_OK) {
                    val reader = BufferedReader(InputStreamReader(connection.inputStream))
                    val response = reader.readText()
                    reader.close()

                    Log.d("instadown", "API Response: $response")

                    return@withContext parseDownloadUrl(response)
                } else {
                    null
                }
            } catch (e: Exception) {
                Log.e("instadown", "getVideoDownloadUrl Exception: ${e.message}")
                e.printStackTrace()
                null
            }
        }
    }

    private fun parseDownloadUrl(response: String): String? {
        return try {
            val json = JSONObject(response)

            when {
                json.has("downloadUrl") -> json.getString("downloadUrl")
                json.has("url") -> json.getString("url")
                json.has("link") -> json.getString("link")
                json.has("hd") -> json.getString("hd")
                json.has("sd") -> json.getString("sd")
                json.has("data") -> {
                    when (val data = json.get("data")) {
                        is JSONObject -> data.optString("url", null)
                        is JSONArray -> {
                            if (data.length() > 0) {
                                (data.get(0) as? JSONObject)?.optString("url", null)
                            } else null
                        }
                        else -> null
                    }
                }
                else -> null
            }
        } catch (e: Exception) {
            Log.e("instadown", "parseDownloadUrl Exception: ${e.message}")
            null
        }
    }

    suspend fun getPreviewUrl(instagramUrl: String, callback: (String?) -> Unit) {
        try {
            if (!isValidInstagramUrl(instagramUrl)) {
                callback(null)
                return
            }

            val videoUrl = getVideoDownloadUrl(instagramUrl)
            callback(videoUrl)
        } catch (e: Exception) {
            e.printStackTrace()
            callback(null)
        }
    }

    private fun startDownload(downloadUrl: String, context: Context) {
        try {
            val downloadManager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            val request = DownloadManager.Request(Uri.parse(downloadUrl))

            // Set download destination
            val fileName = "instagram_video_${System.currentTimeMillis()}.mp4"
            request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)

            // Set request properties
            request.setTitle("Instagram Video Download")
            request.setDescription("Downloading Instagram video...")
            request.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            request.setAllowedOverMetered(true)
            request.setAllowedOverRoaming(true)

            // Add headers
            request.addRequestHeader("User-Agent", "Mozilla/5.0 (Android; Mobile)")

            // Start download
            downloadManager.enqueue(request)

        } catch (e: Exception) {
            Log.e("instadown", "startDownload: Exception ${e.message}")
            Toast.makeText(context, "Download failed: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }
}