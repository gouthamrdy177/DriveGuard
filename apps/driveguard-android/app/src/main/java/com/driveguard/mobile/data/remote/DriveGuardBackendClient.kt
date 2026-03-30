package com.driveguard.mobile.data.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okio.Buffer
import okio.BufferedSink
import okio.source
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException

class DriveGuardBackendClient(
    private val httpClient: OkHttpClient = OkHttpClient(),
) {
    suspend fun uploadVideo(
        baseUrl: String,
        clipFile: File,
        sourceOrigin: String = "android_upload",
        onProgress: (Int) -> Unit,
    ): UploadedVideoPayload = withContext(Dispatchers.IO) {
        if (!clipFile.exists()) {
            throw IOException("Local clip file does not exist anymore.")
        }

        val multipartBody = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("source_origin", sourceOrigin)
            .addFormDataPart(
                name = "file",
                filename = clipFile.name,
                body = ProgressRequestBody(
                    delegate = clipFile.asRequestBody("video/mp4".toMediaTypeOrNull()),
                    onProgress = onProgress,
                ),
            )
            .build()

        val request = Request.Builder()
            .url("${baseUrl.normalizeBaseUrl()}/videos")
            .post(multipartBody)
            .build()

        httpClient.newCall(request).execute().use { response ->
            val body = response.requireSuccessBody()
            onProgress(100)
            val json = JSONObject(body)
            UploadedVideoPayload(
                id = json.getString("id"),
                originalFilename = json.getString("original_filename"),
                storedPath = json.getString("stored_path"),
                sourceOrigin = json.getString("source_origin"),
                sizeBytes = json.optLong("size_bytes", clipFile.length()),
            )
        }
    }

    suspend fun createAnalysisJob(
        baseUrl: String,
        uploadedVideoId: String,
        configPath: String = "config.toml",
    ): AnalysisJobPayload = withContext(Dispatchers.IO) {
        val body = JSONObject()
            .put("source_type", "video")
            .put("source_origin", "android_upload")
            .put("uploaded_video_ids", JSONArray().put(uploadedVideoId))
            .put("config_path", configPath)
            .toString()
            .toRequestBody("application/json".toMediaTypeOrNull())

        val request = Request.Builder()
            .url("${baseUrl.normalizeBaseUrl()}/analysis-jobs")
            .post(body)
            .addHeader("Content-Type", "application/json")
            .build()

        httpClient.newCall(request).execute().use { response ->
            AnalysisJobPayload.fromJson(JSONObject(response.requireSuccessBody()))
        }
    }

    suspend fun fetchJob(
        baseUrl: String,
        jobId: String,
    ): AnalysisJobPayload = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("${baseUrl.normalizeBaseUrl()}/analysis-jobs/$jobId")
            .get()
            .build()

        httpClient.newCall(request).execute().use { response ->
            AnalysisJobPayload.fromJson(JSONObject(response.requireSuccessBody()))
        }
    }
}

data class UploadedVideoPayload(
    val id: String,
    val originalFilename: String,
    val storedPath: String,
    val sourceOrigin: String,
    val sizeBytes: Long,
)

data class AnalysisJobPayload(
    val id: String,
    val status: String,
    val sourceOrigin: String,
    val progressPercent: Float,
    val progressPhase: String,
    val progressMessage: String?,
    val errorMessage: String?,
    val sessionIds: List<String>,
) {
    companion object {
        fun fromJson(json: JSONObject): AnalysisJobPayload {
            val sessionsJson = json.optJSONArray("sessions")
            val sessionIds = buildList {
                if (sessionsJson != null) {
                    for (index in 0 until sessionsJson.length()) {
                        val item = sessionsJson.optJSONObject(index) ?: continue
                        add(item.optString("id"))
                    }
                }
            }.filter { it.isNotBlank() }

            return AnalysisJobPayload(
                id = json.getString("id"),
                status = json.getString("status"),
                sourceOrigin = json.optString("source_origin"),
                progressPercent = json.optDouble("progress_percent", 0.0).toFloat(),
                progressPhase = json.optString("progress_phase"),
                progressMessage = json.optString("progress_message").ifBlank { null },
                errorMessage = json.optString("error_message").ifBlank { null },
                sessionIds = sessionIds,
            )
        }
    }
}

private fun String.normalizeBaseUrl(): String = trim().trimEnd('/')

private fun Response.requireSuccessBody(): String {
    val bodyString = body?.string().orEmpty()
    if (isSuccessful) {
        return bodyString
    }

    val detail = try {
        JSONObject(bodyString).optString("detail").ifBlank { bodyString }
    } catch (_: Exception) {
        bodyString
    }
    throw IOException(detail.ifBlank { "Request failed with status $code." })
}

private class ProgressRequestBody(
    private val delegate: RequestBody,
    private val onProgress: (Int) -> Unit,
) : RequestBody() {
    override fun contentType() = delegate.contentType()

    override fun contentLength() = delegate.contentLength()

    override fun writeTo(sink: BufferedSink) {
        val contentLength = contentLength()
        val buffer = Buffer()
        delegate.writeTo(buffer)
        val source = buffer.inputStream().source()
        var totalRead = 0L
        var lastPercent = -1

        source.use { bufferedSource ->
            while (true) {
                val read = bufferedSource.read(sink.buffer, 8_192)
                if (read == -1L) {
                    break
                }
                totalRead += read
                sink.flush()

                if (contentLength > 0) {
                    val percent = ((totalRead * 100) / contentLength).toInt().coerceIn(0, 100)
                    if (percent != lastPercent) {
                        lastPercent = percent
                        onProgress(percent)
                    }
                }
            }
        }
    }
}
