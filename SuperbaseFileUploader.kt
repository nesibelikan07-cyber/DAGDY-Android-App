package com.example.dagdy

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.DataOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

data class UploadedFile(
    val path: String,
    val fileName: String,
    val mimeType: String,
    val sizeBytes: Long
)

object SupabaseFileUploader {

    private const val ENDPOINT =
        "https://ropaklflgrzeozrgkokj.supabase.co/functions/v1/dagdy-file-access"

    private const val MAX_FILE_SIZE = 20L * 1024 * 1024

    suspend fun upload(
        context: Context,
        uri: Uri,
        chatId: String,
        onProgress: (Int) -> Unit = {}
    ): UploadedFile = withContext(Dispatchers.IO) {

        val user = FirebaseAuth.getInstance().currentUser
            ?: throw Exception("Алдымен аккаунтқа кіріңіз")

        val firebaseToken = user.getIdToken(true).await().token
            ?: throw Exception("Firebase токенін алу мүмкін болмады")

        val resolver = context.contentResolver

        val mimeType = resolver.getType(uri)
            ?: "application/octet-stream"

        var fileName = "file"
        var fileSize = -1L

        resolver.query(
            uri,
            arrayOf(
                OpenableColumns.DISPLAY_NAME,
                OpenableColumns.SIZE
            ),
            null,
            null,
            null
        )?.use { cursor ->

            if (cursor.moveToFirst()) {

                val nameIndex =
                    cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)

                val sizeIndex =
                    cursor.getColumnIndex(OpenableColumns.SIZE)

                if (nameIndex >= 0) {
                    fileName =
                        cursor.getString(nameIndex) ?: "file"
                }

                if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) {
                    fileSize = cursor.getLong(sizeIndex)
                }
            }
        }

        if (fileSize > MAX_FILE_SIZE) {
            throw Exception("Файл көлемі 20 МБ-тан аспауы керек")
        }

        val safeName =
            fileName.replace(Regex("[^\\p{L}\\p{N}._-]"), "_")

        val boundary = "DAGDY_${UUID.randomUUID()}"

        val connection =
            URL(ENDPOINT).openConnection() as HttpURLConnection

        try {

            connection.requestMethod = "POST"
            connection.connectTimeout = 30000
            connection.readTimeout = 60000
            connection.doOutput = true
            connection.useCaches = false

            connection.setRequestProperty(
                "apikey",
                BuildConfig.SUPABASE_PUBLISHABLE_KEY
            )

            connection.setRequestProperty(
                "Authorization",
                "Bearer $firebaseToken"
            )

            connection.setRequestProperty(
                "X-DAGDY-Action",
                "upload"
            )

            connection.setRequestProperty(
                "Content-Type",
                "multipart/form-data; boundary=$boundary"
            )

            connection.setRequestProperty(
                "Accept",
                "application/json"
            )

            onProgress(0)

            var uploadedSize = 0L
            var lastPercent = -1

            DataOutputStream(connection.outputStream).use { output ->

                fun writeField(name: String, value: String) {
                    output.writeBytes("--$boundary\r\n")
                    output.writeBytes(
                        "Content-Disposition: form-data; name=\"$name\"\r\n\r\n"
                    )
                    output.write(value.toByteArray(Charsets.UTF_8))
                    output.writeBytes("\r\n")
                }

                writeField("chatId", chatId)

                output.writeBytes("--$boundary\r\n")
                output.writeBytes(
                    "Content-Disposition: form-data; " +
                            "name=\"file\"; filename=\"$safeName\"\r\n"
                )
                output.writeBytes(
                    "Content-Type: $mimeType\r\n\r\n"
                )

                resolver.openInputStream(uri)?.use { input ->

                    val buffer = ByteArray(8192)

                    while (true) {

                        val count = input.read(buffer)

                        if (count == -1) break

                        uploadedSize += count

                        if (uploadedSize > MAX_FILE_SIZE) {
                            throw Exception(
                                "Файл көлемі 20 МБ-тан аспауы керек"
                            )
                        }

                        output.write(buffer, 0, count)

                        if (fileSize > 0) {

                            val percent = (
                                    uploadedSize * 100 / fileSize
                                    ).toInt().coerceIn(0, 99)

                            if (percent != lastPercent) {
                                lastPercent = percent

                                withContext(Dispatchers.Main) {
                                    onProgress(percent)
                                }
                            }
                        }
                    }

                } ?: throw Exception("Файлды оқу мүмкін болмады")

                output.writeBytes("\r\n--$boundary--\r\n")
                output.flush()
            }

            val status = connection.responseCode

            val responseStream =
                if (status in 200..299) {
                    connection.inputStream
                } else {
                    connection.errorStream
                }

            val responseText = responseStream
                ?.bufferedReader()
                ?.use { it.readText() }
                ?: ""

            val json = try {
                JSONObject(responseText)
            } catch (_: Exception) {
                throw Exception(
                    "Сервер жауабы түсініксіз: HTTP $status"
                )
            }

            if (status !in 200..299 || !json.optBoolean("success")) {
                throw Exception(
                    json.optString(
                        "error",
                        "Файл жүктелмеді: HTTP $status"
                    )
                )
            }

            withContext(Dispatchers.Main) {
                onProgress(100)
            }

            UploadedFile(
                path = json.getString("path"),
                fileName = json.optString("fileName", fileName),
                mimeType = json.optString("mimeType", mimeType),
                sizeBytes = json.optLong("fileSize", uploadedSize)
            )

        } finally {
            connection.disconnect()
        }
    }
}