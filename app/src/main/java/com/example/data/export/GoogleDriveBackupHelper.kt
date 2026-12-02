package com.example.data.export

import android.accounts.Account
import android.content.Context
import android.content.Intent
import com.google.android.gms.auth.GoogleAuthUtil
import com.google.android.gms.auth.UserRecoverableAuthException
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

data class DriveBackupItem(
    val id: String,
    val name: String,
    val modifiedTime: String,
    val sizeBytes: Long
)

sealed class DriveSilentTokenResult {
    data class Success(val token: String, val email: String) : DriveSilentTokenResult()
    data class NeedsConsentIntent(val intent: Intent, val email: String) : DriveSilentTokenResult()
    data class Failure(val message: String, val cause: Throwable? = null) : DriveSilentTokenResult()
}

object GoogleDriveBackupHelper {
    const val DRIVE_FILE_SCOPE = "https://www.googleapis.com/auth/drive.file"
    const val OAUTH2_DRIVE_SCOPE = "oauth2:$DRIVE_FILE_SCOPE"
    private const val FOLDER_NAME = "Attendance Pro Backups"
    private const val DRIVE_FILES_API = "https://www.googleapis.com/drive/v3/files"
    private const val DRIVE_UPLOAD_API = "https://www.googleapis.com/upload/drive/v3/files"

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .writeTimeout(45, TimeUnit.SECONDS)
            .build()
    }

    /**
     * Acquires an OAuth2 access token without showing UI if permission was already granted.
     * Tries Identity AuthorizationClient first, then falls back cleanly to GoogleAuthUtil.getToken.
     */
    suspend fun acquireSilentAccessToken(
        context: Context,
        accountEmail: String
    ): DriveSilentTokenResult = withContext(Dispatchers.IO) {
        val cleanEmail = accountEmail.trim()

        // 1) Try Play Services Identity AuthorizationClient (quiet check)
        val identityResult = runCatching {
            val builder = AuthorizationRequest.builder()
                .setRequestedScopes(listOf(Scope(DRIVE_FILE_SCOPE)))
            if (cleanEmail.isNotBlank()) {
                builder.setAccount(Account(cleanEmail, "com.google"))
            }
            suspendCancellableCoroutine<String?> { cont ->
                Identity.getAuthorizationClient(context)
                    .authorize(builder.build())
                    .addOnSuccessListener { res ->
                        if (cont.isActive) {
                            cont.resume(if (!res.hasResolution()) res.accessToken else null)
                        }
                    }
                    .addOnFailureListener {
                        if (cont.isActive) cont.resume(null)
                    }
            }
        }.getOrNull()

        if (!identityResult.isNullOrBlank()) {
            return@withContext DriveSilentTokenResult.Success(identityResult, cleanEmail)
        }

        // 2) Fallback to GoogleAuthUtil.getToken using the known Google account
        if (cleanEmail.isBlank()) {
            return@withContext DriveSilentTokenResult.Failure(
                "يرجى اختيار وربط حساب Google Drive أولاً من الإعدادات"
            )
        }

        return@withContext try {
            val account = Account(cleanEmail, "com.google")
            val token = GoogleAuthUtil.getToken(context, account, OAUTH2_DRIVE_SCOPE)
            if (!token.isNullOrBlank()) {
                DriveSilentTokenResult.Success(token, cleanEmail)
            } else {
                DriveSilentTokenResult.Failure("لم يتم الحصول على رمز دخول Google Drive")
            }
        } catch (recoverable: UserRecoverableAuthException) {
            val intent = recoverable.intent
            if (intent != null) {
                DriveSilentTokenResult.NeedsConsentIntent(intent, cleanEmail)
            } else {
                DriveSilentTokenResult.Failure(
                    "مطلوب الموافقة على صلاحية Google Drive من الإعدادات",
                    recoverable
                )
            }
        } catch (t: Throwable) {
            DriveSilentTokenResult.Failure(formatDriveError(t), t)
        }
    }

    suspend fun invalidateToken(context: Context, token: String) = withContext(Dispatchers.IO) {
        if (token.isBlank()) return@withContext
        runCatching { GoogleAuthUtil.clearToken(context, token) }
    }

    suspend fun uploadJsonBackup(
        accessToken: String,
        fileName: String,
        jsonContent: String
    ): Result<DriveBackupItem> = withContext(Dispatchers.IO) {
        runCatching {
            val folderId = findOrCreateBackupFolder(accessToken)
            val safeName = if (fileName.endsWith(".json")) fileName else "$fileName.json"

            val metadata = JSONObject().apply {
                put("name", safeName)
                put("mimeType", "application/json")
                put("parents", JSONArray().apply { put(folderId) })
            }

            // CRITICAL: Google Drive v3 uploadType=multipart strictly requires multipart/related
            val boundary = "attendance_pro_drive_${System.currentTimeMillis()}"
            val body = MultipartBody.Builder(boundary)
                .setType("multipart/related".toMediaType())
                .addPart(
                    metadata.toString().toRequestBody("application/json; charset=utf-8".toMediaType())
                )
                .addPart(
                    jsonContent.toRequestBody("application/json; charset=utf-8".toMediaType())
                )
                .build()

            val request = Request.Builder()
                .url("$DRIVE_UPLOAD_API?uploadType=multipart&fields=id,name,modifiedTime,size")
                .addHeader("Authorization", "Bearer $accessToken")
                .post(body)
                .build()

            client.newCall(request).execute().use { response ->
                val respStr = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw DriveHttpException(
                        response.code,
                        "Google Drive upload error (${response.code}): $respStr"
                    )
                }
                val json = JSONObject(respStr)
                DriveBackupItem(
                    id = json.optString("id"),
                    name = json.optString("name", safeName),
                    modifiedTime = json.optString("modifiedTime"),
                    sizeBytes = json.optString("size", "0").toLongOrNull() ?: jsonContent.length.toLong()
                )
            }
        }
    }

    suspend fun uploadJsonBackupWithRefresh(
        context: Context,
        accountEmail: String,
        initialToken: String,
        fileName: String,
        jsonContent: String
    ): Result<Pair<DriveBackupItem, String>> {
        val firstAttempt = uploadJsonBackup(initialToken, fileName, jsonContent)
        if (firstAttempt.isSuccess) {
            return Result.success(firstAttempt.getOrThrow() to initialToken)
        }
        val err = firstAttempt.exceptionOrNull()
        if (err is DriveHttpException && err.statusCode == 401 && accountEmail.isNotBlank()) {
            invalidateToken(context, initialToken)
            when (val refreshed = acquireSilentAccessToken(context, accountEmail)) {
                is DriveSilentTokenResult.Success -> {
                    val second = uploadJsonBackup(refreshed.token, fileName, jsonContent)
                    return second.map { it to refreshed.token }
                }
                is DriveSilentTokenResult.Failure -> {
                    return Result.failure(IllegalStateException(refreshed.message, refreshed.cause))
                }
                is DriveSilentTokenResult.NeedsConsentIntent -> {
                    return Result.failure(UserRecoverableAuthException("مطلوب تجديد صلاحية Google Drive", refreshed.intent))
                }
            }
        }
        return Result.failure(err ?: IllegalStateException("تعذر رفع النسخة إلى Google Drive"))
    }

    suspend fun listBackups(accessToken: String): Result<List<DriveBackupItem>> = withContext(Dispatchers.IO) {
        runCatching {
            val folderId = findBackupFolderId(accessToken) ?: return@runCatching emptyList()
            val query = "'$folderId' in parents and trashed = false and mimeType = 'application/json'"
            val encodedQuery = URLEncoder.encode(query, "UTF-8")
            val url = "$DRIVE_FILES_API?q=$encodedQuery&orderBy=modifiedTime%20desc&pageSize=30&fields=files(id,name,modifiedTime,size)"

            val request = Request.Builder()
                .url(url)
                .addHeader("Authorization", "Bearer $accessToken")
                .get()
                .build()

            client.newCall(request).execute().use { response ->
                val respStr = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw DriveHttpException(
                        response.code,
                        "Google Drive list error (${response.code}): $respStr"
                    )
                }
                val json = JSONObject(respStr)
                val files = json.optJSONArray("files") ?: JSONArray()
                buildList {
                    for (i in 0 until files.length()) {
                        val obj = files.getJSONObject(i)
                        add(
                            DriveBackupItem(
                                id = obj.optString("id"),
                                name = obj.optString("name"),
                                modifiedTime = obj.optString("modifiedTime"),
                                sizeBytes = obj.optString("size", "0").toLongOrNull() ?: 0L
                            )
                        )
                    }
                }
            }
        }
    }

    suspend fun downloadBackupContent(
        accessToken: String,
        fileId: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder()
                .url("$DRIVE_FILES_API/$fileId?alt=media")
                .addHeader("Authorization", "Bearer $accessToken")
                .get()
                .build()

            client.newCall(request).execute().use { response ->
                val respStr = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw DriveHttpException(
                        response.code,
                        "Google Drive download error (${response.code}): $respStr"
                    )
                }
                respStr
            }
        }
    }

    suspend fun pruneOldDriveAutoBackups(
        accessToken: String,
        maxKeep: Int = 14
    ) = withContext(Dispatchers.IO) {
        runCatching {
            val items = listBackups(accessToken).getOrNull() ?: return@runCatching
            val autoItems = items.filter {
                it.name.startsWith("AttendancePro_Auto_") || it.name.startsWith("auto_backup_")
            }
            if (autoItems.size <= maxKeep) return@runCatching
            autoItems.drop(maxKeep).forEach { old ->
                runCatching {
                    val req = Request.Builder()
                        .url("$DRIVE_FILES_API/${old.id}")
                        .addHeader("Authorization", "Bearer $accessToken")
                        .delete()
                        .build()
                    client.newCall(req).execute().close()
                }
            }
        }
    }

    private fun findBackupFolderId(accessToken: String): String? {
        val query = "name = '$FOLDER_NAME' and mimeType = 'application/vnd.google-apps.folder' and trashed = false"
        val encodedQuery = URLEncoder.encode(query, "UTF-8")
        val request = Request.Builder()
            .url("$DRIVE_FILES_API?q=$encodedQuery&spaces=drive&fields=files(id,name)")
            .addHeader("Authorization", "Bearer $accessToken")
            .get()
            .build()

        client.newCall(request).execute().use { response ->
            val respStr = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw DriveHttpException(
                    response.code,
                    "Google Drive folder lookup error (${response.code}): $respStr"
                )
            }
            val files = JSONObject(respStr).optJSONArray("files") ?: return null
            if (files.length() == 0) return null
            return files.getJSONObject(0).optString("id").takeIf { it.isNotBlank() }
        }
    }

    private fun findOrCreateBackupFolder(accessToken: String): String {
        findBackupFolderId(accessToken)?.let { return it }

        val metadata = JSONObject().apply {
            put("name", FOLDER_NAME)
            put("mimeType", "application/vnd.google-apps.folder")
        }
        val request = Request.Builder()
            .url("$DRIVE_FILES_API?fields=id")
            .addHeader("Authorization", "Bearer $accessToken")
            .post(metadata.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        client.newCall(request).execute().use { response ->
            val respStr = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw DriveHttpException(
                    response.code,
                    "Google Drive folder create error (${response.code}): $respStr"
                )
            }
            return JSONObject(respStr).getString("id")
        }
    }

    fun formatDriveError(err: Throwable?): String {
        if (err == null) return "حدث خطأ غير معروف في Google Drive"
        if (err is DriveHttpException) {
            return when (err.statusCode) {
                401 -> "انتهت صلاحية جلسة Google Drive — اضغط إعادة ربط الحساب"
                403 -> "صلاحية Google Drive غير مفعلة لهذا الحساب أو المشروع (403)"
                else -> "خطأ من Google Drive (${err.statusCode})"
            }
        }
        if (err is ApiException) {
            return when (err.statusCode) {
                10 -> "إعداد OAuth لتطبيق الأندرويد يحتاج تفعيل Google Drive API أو مطابقة SHA-1 (رمز 10)"
                4, 8 -> "يلزم تسجيل الدخول بحساب Google على الجهاز (رمز ${err.statusCode})"
                7 -> "لا يوجد اتصال مستقر بالإنترنت"
                else -> err.localizedMessage ?: "خطأ Google Play Services (${err.statusCode})"
            }
        }
        val msg = err.localizedMessage ?: err.message ?: ""
        return msg.ifBlank { "تعذر الاتصال بـ Google Drive" }
    }
}

class DriveHttpException(val statusCode: Int, message: String) : IllegalStateException(message)
