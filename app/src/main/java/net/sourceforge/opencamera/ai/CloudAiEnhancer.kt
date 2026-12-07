package net.sourceforge.opencamera.ai

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.Base64
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties

data class SceneRecommendation(
    val scene: String,
    val recommendedIso: Int,
    val recommendedShutterNs: Long,
    val recommendedKelvin: Int,
    val evOffset: Float,
)

enum class ReplicateModel(val label: String, val modelPath: String) {
    REAL_ESRGAN("Real-ESRGAN · detalle y paisajes", "nightmareai/real-esrgan"),
    CODEFORMER("CodeFormer · rostros", "sczhou/codeformer"),
}

object CloudAiEnhancer {
    private const val KEY_ALIAS = "camera_cloud_ai_key"
    private const val PREFS_NAME = "camera_cloud_ai"
    private const val PREF_ENCRYPTED_KEY = "encrypted_api_key"
    private const val GEMINI_MODEL = "gemini-2.5-flash"
    private const val MAX_POLL_TIME_MS = 25_000L

    fun storeApiKey(context: Context, apiKey: String) {
        val preferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (apiKey.isBlank()) {
            preferences.edit().remove(PREF_ENCRYPTED_KEY).apply()
            return
        }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
        val encrypted = cipher.doFinal(apiKey.toByteArray(Charsets.UTF_8))
        val encoded = Base64.encodeToString(cipher.iv + encrypted, Base64.NO_WRAP)
        preferences.edit().putString(PREF_ENCRYPTED_KEY, encoded).apply()
    }

    fun readApiKey(context: Context): String {
        val encoded = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(PREF_ENCRYPTED_KEY, null) ?: return ""
        val stored = Base64.decode(encoded, Base64.NO_WRAP)
        require(stored.size > 12) { "La clave de IA guardada está dañada." }
        val iv = stored.copyOfRange(0, 12)
        val encrypted = stored.copyOfRange(12, stored.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), GCMParameterSpec(128, iv))
        return String(cipher.doFinal(encrypted), Charsets.UTF_8)
    }

    private fun getOrCreateSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build(),
        )
        return generator.generateKey()
    }

    suspend fun analyzeSceneForPro(bitmap: Bitmap, apiKey: String): SceneRecommendation =
        withContext(Dispatchers.IO) {
            try {
                require(apiKey.isNotBlank()) { "Configura una API Key de Google Gemini." }
                val requestBitmap = scaleBitmap(bitmap, 512)
                val imageBytes = try {
                    ByteArrayOutputStream().use { output ->
                        if (!requestBitmap.compress(Bitmap.CompressFormat.JPEG, 82, output)) {
                            throw IOException("No se pudo preparar la vista previa para Gemini.")
                        }
                        output.toByteArray()
                    }
                } finally {
                    if (requestBitmap !== bitmap) requestBitmap.recycle()
                }
                val imageBase64 = Base64.encodeToString(imageBytes, Base64.NO_WRAP)
                val prompt = "Analiza la escena para una cámara móvil. Responde solo JSON con " +
                    "scene (texto breve), recommendedIso (entero), recommendedShutterNs (entero), " +
                    "recommendedKelvin (entero) y evOffset (número entre -2 y 2). " +
                    "Recomienda una exposición segura y evita tiempos largos si la escena parece en movimiento."
                val body = JSONObject()
                    .put(
                        "contents",
                        JSONArray().put(
                            JSONObject().put(
                                "parts",
                                JSONArray()
                                    .put(JSONObject().put("text", prompt))
                                    .put(
                                        JSONObject().put(
                                            "inline_data",
                                            JSONObject().put("mime_type", "image/jpeg").put("data", imageBase64),
                                        ),
                                    ),
                            ),
                        ),
                    )
                    .put("generationConfig", JSONObject().put("responseMimeType", "application/json"))
                val apiKeyEncoded = URLEncoder.encode(apiKey, Charsets.UTF_8.name())
                val response = requestJson(
                    URL("https://generativelanguage.googleapis.com/v1beta/models/$GEMINI_MODEL:generateContent?key=$apiKeyEncoded"),
                    "POST",
                    body,
                )
                val text = response.getJSONArray("candidates")
                    .getJSONObject(0)
                    .getJSONObject("content")
                    .getJSONArray("parts")
                    .getJSONObject(0)
                    .getString("text")
                val json = JSONObject(text)
                SceneRecommendation(
                    scene = json.getString("scene").take(100),
                    recommendedIso = json.getInt("recommendedIso").coerceIn(25, 102_400),
                    recommendedShutterNs = json.getLong("recommendedShutterNs").coerceIn(100_000L, 30_000_000_000L),
                    recommendedKelvin = json.getInt("recommendedKelvin").coerceIn(1000, 15_000),
                    evOffset = json.getDouble("evOffset").toFloat().coerceIn(-2f, 2f),
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                throw IOException("No se pudo analizar la escena. Revisa conexión y API Key.", error)
            }
        }

    suspend fun enhancePhoto(
        context: Context,
        sourceUri: Uri,
        apiKey: String,
        model: ReplicateModel,
    ): Uri = withContext(Dispatchers.IO) {
        try {
            require(apiKey.isNotBlank()) { "Configura una API Key de Replicate." }
            val imageBytes = readScaledJpeg(context, sourceUri, 1600)
            val uploadedImage = uploadImage(imageBytes, apiKey)
            val latestVersion = requestJson(
                URL("https://api.replicate.com/v1/models/${model.modelPath}"),
                "GET",
                bearerToken = apiKey,
            ).getJSONObject("latest_version").getString("id")
            val input = JSONObject().put("image", uploadedImage)
            when (model) {
                ReplicateModel.REAL_ESRGAN -> input.put("scale", 2).put("face_enhance", false)
                ReplicateModel.CODEFORMER -> input
                    .put("upscale", 1)
                    .put("face_upsample", true)
                    .put("background_enhance", false)
                    .put("codeformer_fidelity", 0.7)
            }
            val prediction = requestJson(
                URL("https://api.replicate.com/v1/predictions"),
                "POST",
                JSONObject().put("version", latestVersion).put("input", input),
                apiKey,
            )
            val pollUrl = prediction.optJSONObject("urls")?.optString("get")
                ?.takeIf { it.startsWith("https://api.replicate.com/") }
                ?: throw IOException("Replicate no devolvió una URL de seguimiento válida.")
            val startedAt = System.currentTimeMillis()
            var result: JSONObject
            while (true) {
                val remainingMs = MAX_POLL_TIME_MS - (System.currentTimeMillis() - startedAt)
                if (remainingMs <= 0L) {
                    throw IOException("La mejora de IA superó el límite de 25 segundos.")
                }
                delay(minOf(1500L, remainingMs))
                val pollTimeout = (MAX_POLL_TIME_MS - (System.currentTimeMillis() - startedAt))
                    .coerceAtLeast(1L)
                    .coerceAtMost(Int.MAX_VALUE.toLong())
                    .toInt()
                result = requestJson(URL(pollUrl), "GET", bearerToken = apiKey, timeoutMs = pollTimeout)
                when (result.optString("status")) {
                    "succeeded" -> break
                    "failed", "canceled" -> throw IOException("Replicate no pudo mejorar esta foto.")
                }
            }
            val outputUrl = outputUrl(result.opt("output"))
            saveEnhancedImage(context, sourceUri, outputUrl)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            throw IOException(error.message ?: "No se pudo mejorar la foto.", error)
        }
    }

    private fun scaleBitmap(bitmap: Bitmap, maxSide: Int): Bitmap {
        val longest = maxOf(bitmap.width, bitmap.height)
        if (longest <= maxSide) return bitmap
        val scale = maxSide.toFloat() / longest
        return Bitmap.createScaledBitmap(
            bitmap,
            (bitmap.width * scale).toInt().coerceAtLeast(1),
            (bitmap.height * scale).toInt().coerceAtLeast(1),
            true,
        )
    }

    private fun readScaledJpeg(context: Context, uri: Uri, maxSide: Int): ByteArray {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            ?: throw IOException("No se pudo abrir la foto original.")
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw IOException("La imagen no es válida.")
        var sampleSize = 1
        while (maxOf(bounds.outWidth / sampleSize, bounds.outHeight / sampleSize) > maxSide * 2) {
            sampleSize *= 2
        }
        val options = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val bitmap = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
            ?: throw IOException("No se pudo decodificar la foto.")
        val scaled = scaleBitmap(bitmap, maxSide)
        if (scaled !== bitmap) bitmap.recycle()
        return try {
            ByteArrayOutputStream().use { output ->
                if (!scaled.compress(Bitmap.CompressFormat.JPEG, 88, output)) {
                    throw IOException("No se pudo preparar la foto para Replicate.")
                }
                output.toByteArray()
            }
        } finally {
            scaled.recycle()
        }
    }

    private fun uploadImage(bytes: ByteArray, apiKey: String): String {
        val boundary = "CameraUpload-${System.nanoTime()}"
        val connection = (URL("https://api.replicate.com/v1/files").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 10_000
            readTimeout = 15_000
            doOutput = true
            setRequestProperty("Authorization", "Bearer $apiKey")
            setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
        }
        try {
            DataOutputStream(connection.outputStream).use { output ->
                output.writeBytes("--$boundary\r\n")
                output.writeBytes("Content-Disposition: form-data; name=\"content\"; filename=\"camera.jpg\"\r\n")
                output.writeBytes("Content-Type: image/jpeg\r\n\r\n")
                output.write(bytes)
                output.writeBytes("\r\n--$boundary--\r\n")
            }
            val response = readResponse(connection)
            return response.optJSONObject("urls")?.optString("get")
                ?.takeIf { it.startsWith("https://") }
                ?: response.optString("url").takeIf { it.startsWith("https://") }
                ?: throw IOException("Replicate no devolvió una URL segura para la imagen.")
        } finally {
            connection.disconnect()
        }
    }

    private fun requestJson(
        url: URL,
        method: String,
        body: JSONObject? = null,
        bearerToken: String? = null,
        timeoutMs: Int = 15_000,
    ): JSONObject {
        val connection = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = timeoutMs.coerceAtMost(10_000)
            readTimeout = timeoutMs
            setRequestProperty("Accept", "application/json")
            if (bearerToken != null) setRequestProperty("Authorization", "Bearer $bearerToken")
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
        }
        try {
            if (body != null) {
                connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            }
            return readResponse(connection)
        } finally {
            connection.disconnect()
        }
    }

    private fun readResponse(connection: HttpURLConnection): JSONObject {
        val status = connection.responseCode
        val stream = if (status in 200..299) connection.inputStream else connection.errorStream
        val responseText = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
        if (status !in 200..299) throw IOException("El servicio de IA respondió con error HTTP $status.")
        return JSONObject(responseText)
    }

    private fun outputUrl(output: Any?): String {
        val candidate = when (output) {
            is String -> output
            is JSONArray -> output.optString(0)
            else -> null
        }?.takeIf { it.startsWith("https://") }
        return candidate ?: throw IOException("Replicate no devolvió una imagen de salida válida.")
    }

    private fun saveEnhancedImage(context: Context, sourceUri: Uri, imageUrl: String): Uri {
        val connection = (URL(imageUrl).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 15_000
        }
        var destination: Uri? = null
        val downloadedFile = File.createTempFile("replicate-output-", ".image", context.cacheDir)
        try {
            connection.inputStream.use { input ->
                downloadedFile.outputStream().use { output -> input.copyTo(output) }
            }
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(downloadedFile.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                throw IOException("Replicate devolvió una imagen que no se pudo decodificar.")
            }
            var sampleSize = 1
            while (maxOf(bounds.outWidth / sampleSize, bounds.outHeight / sampleSize) > 1600) {
                sampleSize *= 2
            }
            val bitmap = BitmapFactory.decodeFile(
                downloadedFile.absolutePath,
                BitmapFactory.Options().apply { inSampleSize = sampleSize },
            ) ?: throw IOException("Replicate devolvió una imagen que no se pudo decodificar.")
            try {
                val name = sourceDisplayName(context, sourceUri)
                val baseName = name.substringBeforeLast('.', name).ifBlank { "IMG" }
                val fileName = "${baseName}_${System.currentTimeMillis()}_AI.jpg"
                val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                } else {
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                }
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Camera")
                        put(MediaStore.Images.Media.IS_PENDING, 1)
                    }
                }
                val outputUri = context.contentResolver.insert(collection, values)
                    ?: throw IOException("No se pudo crear el archivo mejorado en la galería.")
                destination = outputUri
                val output = context.contentResolver.openOutputStream(outputUri, "w")
                    ?: throw IOException("No se pudo guardar la copia mejorada.")
                output.use { destinationStream ->
                    if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 92, destinationStream)) {
                        throw IOException("No se pudo codificar la copia mejorada como JPEG.")
                    }
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    context.contentResolver.update(
                        outputUri,
                        ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) },
                        null,
                        null,
                    )
                }
                return outputUri
            } finally {
                bitmap.recycle()
            }
        } catch (error: Exception) {
            destination?.let { context.contentResolver.delete(it, null, null) }
            throw error
        } catch (error: OutOfMemoryError) {
            destination?.let { context.contentResolver.delete(it, null, null) }
            throw IOException("La imagen mejorada es demasiado grande para procesarla.", error)
        } finally {
            downloadedFile.delete()
            connection.disconnect()
        }
    }

    private fun sourceDisplayName(context: Context, uri: Uri): String {
        if (uri.scheme == "file") {
            return uri.path?.let { File(it).name }?.ifBlank { "IMG" } ?: "IMG"
        }
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index >= 0) return cursor.getString(index)
            }
        }
        return "IMG"
    }
}
