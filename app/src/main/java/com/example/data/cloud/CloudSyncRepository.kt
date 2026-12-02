package com.example.data.cloud

import android.content.Context
import com.example.R
import com.example.data.leaves.LeaveCalculator
import com.example.data.model.AttendanceRecord
import com.example.data.model.AttendanceSymbolItem
import com.example.data.model.Employee
import com.example.data.model.Holiday
import com.example.data.model.LeaveAdjustmentEntity
import com.example.data.model.LeaveBalanceEntity
import com.example.data.model.MonthlySalarySnapshot
import com.example.data.model.SalaryItemEntity
import com.example.data.model.SalaryProfile
import com.google.android.gms.tasks.Task
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

sealed class CloudSessionAuthResult {
    data class Authenticated(
        val role: String,
        val employeeCode: String,
        val displayName: String,
        val resetVersion: Long = 0L
    ) : CloudSessionAuthResult()
}

class CloudSyncRepository(private val context: Context) {

    private fun ensureFirebaseInitialized(): Boolean {
        return try {
            FirebaseApp.getApps(context).isNotEmpty() || FirebaseApp.initializeApp(context) != null
        } catch (_: Throwable) {
            false
        }
    }

    private val db: FirebaseFirestore by lazy {
        ensureFirebaseInitialized()
        val databaseId = context.getString(R.string.firestore_database_id)
        FirebaseFirestore.getInstance(databaseId)
    }

    private val auth: FirebaseAuth by lazy {
        ensureFirebaseInitialized()
        FirebaseAuth.getInstance()
    }

    fun currentFirebaseUser(): FirebaseUser? = try {
        if (ensureFirebaseInitialized()) auth.currentUser else null
    } catch (_: Throwable) {
        null
    }

    fun authUserFlow(): Flow<FirebaseUser?> = callbackFlow {
        if (!ensureFirebaseInitialized()) {
            trySend(null)
            awaitClose { }
            return@callbackFlow
        }
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            trySend(firebaseAuth.currentUser)
        }
        auth.addAuthStateListener(listener)
        trySend(auth.currentUser)
        awaitClose {
            try {
                auth.removeAuthStateListener(listener)
            } catch (_: Throwable) {
            }
        }
    }

    fun signOutFirebase() {
        try {
            auth.signOut()
        } catch (_: Exception) {
        }
    }

    suspend fun fetchUserLink(uid: String): CloudUserLink? {
        val path = "user_links/$uid"
        return try {
            val snap = db.collection("user_links").document(uid).get().awaitTask()
            if (!snap.exists()) null
            else snap.toObject(CloudUserLink::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.GET, path)
            null
        }
    }

    suspend fun verifyActiveEmployeeBinding(employeeCode: String, uid: String): CloudEmployeeAccount? {
        val code = CloudAuthCrypto.normalizeEmployeeCode(employeeCode)
        val path = "employee_accounts/$code"
        return try {
            val snap = db.collection("employee_accounts").document(code).get().awaitTask()
            if (!snap.exists()) return null
            val account = snap.toObject(
                CloudEmployeeAccount::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ) ?: return null
            if (account.active && account.claimedUid == uid && account.passwordHash.isNotBlank()) account else null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.GET, path)
            null
        }
    }

    suspend fun ensureAdmin1001AndUnbind441() {
        val user = auth.currentUser ?: return
        val adminRef = db.collection("admins").document(user.uid)
        val existingAdmin = adminRef.get().awaitTask()
        val existingAdminCode = existingAdmin.getString("adminCode")
        val existingPasswordHash = existingAdmin.getString("passwordHash")
        val finalHash = CloudAuthCrypto.ADMIN_PASSWORD_SHA256
        if (!existingAdmin.exists() ||
            existingAdminCode != CloudAuthCrypto.ADMIN_CODE ||
            existingPasswordHash != finalHash
        ) {
            val adminPayload = mutableMapOf<String, Any>(
                "email" to (user.email ?: CloudAuthCrypto.BOOTSTRAPPED_ADMIN_EMAIL),
                "adminCode" to CloudAuthCrypto.ADMIN_CODE,
                "displayName" to (user.displayName ?: existingAdmin.getString("displayName") ?: "Admin"),
                "passwordHash" to finalHash,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val createdAtVal = if (existingAdmin.exists()) existingAdmin.getTimestamp("createdAt") else null
            adminPayload["createdAt"] = createdAtVal ?: FieldValue.serverTimestamp()
            adminRef.set(adminPayload).awaitTask()
        }

        val linkRef = db.collection("user_links").document(user.uid)
        val existingLink = linkRef.get().awaitTask()
        if (!existingLink.exists() ||
            existingLink.getString("role") != CloudAuthCrypto.ROLE_ADMIN ||
            existingLink.getString("employeeCode") != CloudAuthCrypto.ADMIN_CODE
        ) {
            upsertUserLink(
                uid = user.uid,
                role = CloudAuthCrypto.ROLE_ADMIN,
                code = CloudAuthCrypto.ADMIN_CODE
            )
        }

        // Unbind code 441 if it was previously claimed by this admin UID
        try {
            val emp441Ref = db.collection("employee_accounts").document("441")
            val emp441Snap = emp441Ref.get().awaitTask()
            if (emp441Snap.exists() && emp441Snap.getString("claimedUid") == user.uid) {
                val currentVer = emp441Snap.getLong("resetVersion") ?: 0L
                emp441Ref.update(
                    mapOf(
                        "claimedUid" to "",
                        "resetVersion" to (currentVer + 1L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).awaitTask()
            }
        } catch (_: Exception) {
        }
    }

    suspend fun registerAdminSession(enteredCode: String, password: String = ""): Result<CloudSessionAuthResult.Authenticated> {
        val trimmed = LeaveCalculator.normalizeAsciiDigits(enteredCode.trim())
        if (trimmed != CloudAuthCrypto.ADMIN_CODE) {
            return Result.failure(IllegalArgumentException("الكود أو كلمة المرور غير صحيحة"))
        }
        val cleanPassword = LeaveCalculator.normalizeAsciiDigits(password.trim())
        if (!CloudAuthCrypto.isValidAdminPassword(cleanPassword)) {
            return Result.failure(IllegalArgumentException("كلمة المرور غير صحيحة"))
        }
        val user = auth.currentUser
            ?: return Result.failure(IllegalStateException("يرجى تسجيل الدخول بحساب Google أولاً"))

        val adminPath = "admins/${user.uid}"
        val linkPath = "user_links/${user.uid}"
        return try {
            ensureAdmin1001AndUnbind441()

            Result.success(
                CloudSessionAuthResult.Authenticated(
                    role = CloudAuthCrypto.ROLE_ADMIN,
                    employeeCode = CloudAuthCrypto.ADMIN_CODE,
                    displayName = user.displayName ?: "Admin",
                    resetVersion = 0L
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.WRITE, "$adminPath / $linkPath")
            val msg = if (e is FirebaseFirestoreException && e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                "هذا الحساب (${user.email ?: ""}) غير مصرح له بهذا الكود. تأكد من الكود وكلمة المرور أو استخدم حساب Google المصرح."
            } else {
                e.localizedMessage ?: "تعذر تسجيل الدخول"
            }
            Result.failure(Exception(msg, e))
        }
    }

    suspend fun loginOrClaimEmployee(rawCode: String, password: String): Result<CloudSessionAuthResult.Authenticated> {
        val code = CloudAuthCrypto.normalizeEmployeeCode(rawCode)
        if (!CloudAuthCrypto.isValidEmployeeCodeFormat(code)) {
            return Result.failure(IllegalArgumentException("كود الموظف غير صالح أو محجوز للأدمن"))
        }
        if (password.length < 4) {
            return Result.failure(IllegalArgumentException("كلمة المرور يجب أن لا تقل عن 4 أحرف أو أرقام"))
        }

        val user = auth.currentUser
            ?: return Result.failure(IllegalStateException("يرجى تسجيل الدخول بحساب Google أولاً"))

        if (code == "441" && user.email.orEmpty().trim().equals(CloudAuthCrypto.BOOTSTRAPPED_ADMIN_EMAIL, ignoreCase = true)) {
            return Result.failure(
                IllegalStateException("تم فك ارتباط كود 441 بحساب ${CloudAuthCrypto.BOOTSTRAPPED_ADMIN_EMAIL}. استخدم كود الأدمن (${CloudAuthCrypto.ADMIN_CODE}) للدخول كأدمن.")
            )
        }

        val accPath = "employee_accounts/$code"
        return try {
            val accRef = db.collection("employee_accounts").document(code)
            val snap = accRef.get().awaitTask()
            if (!snap.exists()) {
                return Result.failure(IllegalStateException("الكود ($code) غير موجود في النظام. تأكد أن الأدمن أضافك وقام بالمزامنة السحابية."))
            }

            val account = snap.toObject(
                CloudEmployeeAccount::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ) ?: return Result.failure(IllegalStateException("بيانات الحساب السحابي غير مكتملة"))

            if (!account.active) {
                return Result.failure(IllegalStateException("تم إيقاف هذا الموظف من قبل الأدمن"))
            }

            val enteredHash = CloudAuthCrypto.sha256Password(code, password)

            when {
                // First time claim (or Admin reset with open password)
                account.claimedUid.isEmpty() && account.passwordHash.isEmpty() -> {
                    accRef.update(
                        mapOf(
                            "claimedUid" to user.uid,
                            "passwordHash" to enteredHash,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).awaitTask()
                }
                // Admin set temporary password & cleared binding
                account.claimedUid.isEmpty() && account.passwordHash.isNotEmpty() -> {
                    if (enteredHash != account.passwordHash) {
                        return Result.failure(IllegalArgumentException("كلمة المرور المؤقتة غير صحيحة. راجع الأدمن لمعرفة كلمة المرور المؤقتة."))
                    }
                    accRef.update(
                        mapOf(
                            "claimedUid" to user.uid,
                            "passwordHash" to enteredHash,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).awaitTask()
                }
                // Claimed by this exact UID
                account.claimedUid == user.uid -> {
                    if (account.passwordHash.isEmpty()) {
                        accRef.update(
                            mapOf(
                                "passwordHash" to enteredHash,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).awaitTask()
                    } else if (enteredHash != account.passwordHash) {
                        return Result.failure(IllegalArgumentException("كلمة المرور غير صحيحة. إذا نسيتها اطلب من الأدمن إعادة ضبطها."))
                    }
                }
                else -> {
                    return Result.failure(IllegalStateException("هذا الكود مرتبط بحساب Google آخر. اطلب من الأدمن إعادة ضبط الحساب."))
                }
            }

            upsertUserLink(
                uid = user.uid,
                role = CloudAuthCrypto.ROLE_EMPLOYEE,
                code = code
            )

            Result.success(
                CloudSessionAuthResult.Authenticated(
                    role = CloudAuthCrypto.ROLE_EMPLOYEE,
                    employeeCode = code,
                    displayName = account.employeeName,
                    resetVersion = account.resetVersion
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.WRITE, accPath)
            val msg = if (e is FirebaseFirestoreException && e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                "هذا الكود ($code) مرتبط بالفعل بحساب Google آخر أو لا تملك صلاحية الوصول إليه. اطلب من الأدمن إعادة ضبط كلمة المرور والربط."
            } else {
                e.localizedMessage ?: "تعذر تسجيل دخول الموظف"
            }
            Result.failure(Exception(msg, e))
        }
    }

    private suspend fun upsertUserLink(uid: String, role: String, code: String) {
        val ref = db.collection("user_links").document(uid)
        val existing = ref.get().awaitTask()
        val payload = mutableMapOf<String, Any>(
            "userId" to uid,
            "role" to role,
            "employeeCode" to code,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (existing.exists()) {
            val existingCreatedAt = existing.getTimestamp("createdAt")
            if (existingCreatedAt != null) {
                payload["createdAt"] = existingCreatedAt
                ref.update(
                    mapOf(
                        "role" to role,
                        "employeeCode" to code,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).awaitTask()
                return
            }
        }
        payload["createdAt"] = FieldValue.serverTimestamp()
        ref.set(payload).awaitTask()
    }

    // ==================== ADMIN CLOUD SYNC ====================

    suspend fun pushEmployeeToCloud(employee: Employee): Result<Unit> {
        if (auth.currentUser == null) return Result.failure(IllegalStateException("Not signed in"))
        val code = CloudAuthCrypto.normalizeEmployeeCode(employee.code)
        if (!CloudAuthCrypto.isValidEmployeeCodeFormat(code)) {
            return Result.failure(IllegalArgumentException("Invalid or reserved code: $code"))
        }
        val path = "employee_accounts/$code"
        return try {
            val ref = db.collection("employee_accounts").document(code)
            val existing = ref.get().awaitTask()
            val payload = mutableMapOf<String, Any>(
                "employeeCode" to code,
                "localEmployeeId" to employee.id,
                "employeeName" to employee.name.trim().ifBlank { code }.take(100),
                "department" to employee.department.trim().take(80),
                "jobTitle" to employee.jobTitle.trim().take(80),
                "active" to employee.isActive,
                "photoBase64" to employee.photoBase64.trim().take(250_000),
                "section" to employee.section.trim().take(80),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (existing.exists()) {
                val createdAtVal = existing.getTimestamp("createdAt")
                payload["claimedUid"] = existing.getString("claimedUid") ?: ""
                payload["passwordHash"] = existing.getString("passwordHash") ?: ""
                payload["resetVersion"] = existing.getLong("resetVersion") ?: 0L
                payload["canEditSalary"] = existing.getBoolean("canEditSalary") ?: false
                payload["createdAt"] = createdAtVal ?: FieldValue.serverTimestamp()
            } else {
                payload["claimedUid"] = ""
                payload["passwordHash"] = ""
                payload["resetVersion"] = 0L
                payload["canEditSalary"] = false
                payload["createdAt"] = FieldValue.serverTimestamp()
            }
            ref.set(payload).awaitTask()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun setEmployeeSalaryEditAllowed(employee: Employee, allowed: Boolean): Result<Unit> {
        if (auth.currentUser == null) return Result.failure(IllegalStateException("غير مسجل الدخول للسحابة"))
        val code = CloudAuthCrypto.normalizeEmployeeCode(employee.code)
        if (!CloudAuthCrypto.isValidEmployeeCodeFormat(code)) {
            return Result.failure(IllegalArgumentException("كود الموظف غير صالح"))
        }
        val path = "employee_accounts/$code"
        return try {
            val ref = db.collection("employee_accounts").document(code)
            val existing = ref.get().awaitTask()
            if (!existing.exists()) {
                val pushRes = pushEmployeeToCloud(employee)
                if (pushRes.isFailure) return pushRes
            }
            ref.update(
                mapOf(
                    "canEditSalary" to allowed,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).awaitTask()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteEmployeeFromCloud(rawCode: String): Result<Unit> {
        if (auth.currentUser == null) return Result.failure(IllegalStateException("Not signed in"))
        val code = CloudAuthCrypto.normalizeEmployeeCode(rawCode)
        if (!CloudAuthCrypto.isValidEmployeeCodeFormat(code)) return Result.success(Unit)
        val path = "employee_accounts/$code"
        return try {
            db.collection("employee_accounts").document(code).delete().awaitTask()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun resetEmployeePassword(
        rawCode: String,
        newTempPassword: String?
    ): Result<Unit> {
        if (auth.currentUser == null) return Result.failure(IllegalStateException("Not signed in"))
        val code = CloudAuthCrypto.normalizeEmployeeCode(rawCode)
        if (!CloudAuthCrypto.isValidEmployeeCodeFormat(code)) {
            return Result.failure(IllegalArgumentException("كود الموظف غير صالح"))
        }
        val trimmedTemp = newTempPassword?.trim().orEmpty()
        if (trimmedTemp.isNotEmpty() && trimmedTemp.length < 4) {
            return Result.failure(IllegalArgumentException("كلمة المرور المؤقتة يجب أن لا تقل عن 4 أحرف أو أرقام"))
        }

        val path = "employee_accounts/$code"
        return try {
            val ref = db.collection("employee_accounts").document(code)
            val snap = ref.get().awaitTask()
            if (!snap.exists()) {
                return Result.failure(IllegalStateException("حساب الموظف غير مرفوع للسحابة بعد. قم بالمزامنة أولاً."))
            }
            val currentVer = snap.getLong("resetVersion") ?: 0L
            val nextHash = if (trimmedTemp.isNotEmpty()) {
                CloudAuthCrypto.sha256Password(code, trimmedTemp)
            } else {
                ""
            }
            ref.update(
                mapOf(
                    "claimedUid" to "",
                    "passwordHash" to nextHash,
                    "resetVersion" to (currentVer + 1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).awaitTask()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun unbindEmployeeDevice(rawCode: String): Result<Unit> {
        if (auth.currentUser == null) return Result.failure(IllegalStateException("Not signed in"))
        val code = CloudAuthCrypto.normalizeEmployeeCode(rawCode)
        if (!CloudAuthCrypto.isValidEmployeeCodeFormat(code)) {
            return Result.failure(IllegalArgumentException("كود الموظف غير صالح"))
        }
        val path = "employee_accounts/$code"
        return try {
            val ref = db.collection("employee_accounts").document(code)
            val snap = ref.get().awaitTask()
            if (!snap.exists()) {
                return Result.failure(IllegalStateException("حساب الموظف غير مرفوع للسحابة بعد. قم بالمزامنة أولاً."))
            }
            val currentVer = snap.getLong("resetVersion") ?: 0L
            ref.update(
                mapOf(
                    "claimedUid" to "",
                    "resetVersion" to (currentVer + 1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).awaitTask()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun pushEmployeeMonthToCloud(
        employee: Employee,
        month: String,
        records: List<AttendanceRecord>
    ): Result<Unit> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("Not signed in"))
        val code = CloudAuthCrypto.normalizeEmployeeCode(employee.code)
        if (!CloudAuthCrypto.isValidEmployeeCodeFormat(code)) return Result.success(Unit)
        if (!month.matches(Regex("^[0-9]{4}-[0-9]{2}$"))) return Result.success(Unit)

        val docId = "${code}_$month"
        val path = "employee_months/$docId"
        return try {
            val ref = db.collection("employee_months").document(docId)
            val existing = ref.get().awaitTask()
            val mappedRecords = records
                .sortedBy { it.date }
                .take(35)
                .map { CloudDayRecord.fromAttendanceRecord(it).toMap() }
            val payload = mutableMapOf<String, Any>(
                "employeeCode" to code,
                "employeeName" to employee.name.trim().ifBlank { code }.take(100),
                "month" to month,
                "records" to mappedRecords,
                "updatedByAdminUid" to user.uid,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            payload["createdAt"] = if (existing.exists()) {
                existing.getTimestamp("createdAt") ?: FieldValue.serverTimestamp()
            } else {
                FieldValue.serverTimestamp()
            }
            ref.set(payload).awaitTask()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun pushCompanyPolicy(
        companyName: String,
        standardCheckInTime: String,
        standardCheckOutTime: String,
        weeklyRestDays: Set<Int>,
        holidays: List<Holiday>,
        symbols: List<AttendanceSymbolItem>,
        adminAnnouncement: String = "",
        dismissedHolidayKeys: List<String> = emptyList(),
        lastHolidaySyncMs: Long = 0L
    ): Result<Unit> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "company_policies/default"
        return try {
            val ref = db.collection("company_policies").document("default")
            val existing = ref.get().awaitTask()
            val payload = mutableMapOf<String, Any>(
                "companyName" to companyName.trim().take(120),
                "standardCheckInTime" to standardCheckInTime.trim().take(10),
                "standardCheckOutTime" to standardCheckOutTime.trim().take(10),
                "weeklyRestDays" to weeklyRestDays.sorted().take(7),
                "holidays" to holidays.take(250).map { CloudHolidayItem.fromHoliday(it).toMap() },
                "symbols" to symbols.take(50).map {
                    CloudSymbolItem(
                        code = it.code,
                        titleAr = it.titleAr,
                        titleEn = it.titleEn,
                        description = it.descriptionAr,
                        colorHex = it.colorHex,
                        systemDefault = it.isSystem,
                        sortOrder = it.sortOrder,
                        category = it.resolveCategory()
                    ).toMap()
                },
                "adminAnnouncement" to adminAnnouncement.trim().take(500),
                "dismissedHolidayKeys" to dismissedHolidayKeys.distinct().take(200),
                "lastHolidaySyncMs" to lastHolidaySyncMs.coerceAtLeast(0L),
                "updatedByAdminUid" to user.uid,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            payload["createdAt"] = if (existing.exists()) {
                existing.getTimestamp("createdAt") ?: FieldValue.serverTimestamp()
            } else {
                FieldValue.serverTimestamp()
            }
            ref.set(payload).awaitTask()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun pushHolidayAuditLog(log: com.example.data.model.HolidayAuditLogEntity): Result<Unit> {
        if (auth.currentUser == null) return Result.success(Unit)
        val docId = log.id.ifBlank { "log_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}" }
            .replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(128)
        val path = "holiday_audit_logs/$docId"
        return try {
            val payload = mapOf(
                "holidayUidKey" to log.holidayUidKey.take(128),
                "holidayName" to log.holidayName.take(160),
                "holidayDate" to log.holidayDate.take(32),
                "action" to log.action.take(32),
                "adminName" to log.adminName.take(120),
                "details" to log.details.take(500),
                "previousValue" to log.previousValue.take(500),
                "newValue" to log.newValue.take(500),
                "timestamp" to log.timestamp.coerceAtLeast(0L),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("holiday_audit_logs").document(docId).set(payload).awaitTask()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    fun observeHolidayAuditLogs(): Flow<List<CloudHolidayAuditLog>> = callbackFlow {
        var hasEmitted = false
        val registration = db.collection("holiday_audit_logs")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    FirestoreErrorHandler.handleFirestoreError(error, OperationType.LIST, "holiday_audit_logs")
                    if (!hasEmitted) {
                        hasEmitted = true
                        trySend(emptyList())
                    }
                    return@addSnapshotListener
                }
                val list = snapshot?.documents?.mapNotNull { doc ->
                    doc.toObject(CloudHolidayAuditLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }.orEmpty().sortedByDescending { it.timestamp }
                hasEmitted = true
                trySend(list)
            }
        awaitClose { registration.remove() }
    }

    fun observeAllEmployeeAccounts(): Flow<List<CloudEmployeeAccount>> = callbackFlow {
        var hasEmitted = false
        val registration = db.collection("employee_accounts")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    FirestoreErrorHandler.handleFirestoreError(error, OperationType.LIST, "employee_accounts")
                    if (!hasEmitted) {
                        hasEmitted = true
                        trySend(emptyList())
                    }
                    return@addSnapshotListener
                }
                val list = snapshot?.documents?.mapNotNull { doc ->
                    doc.toObject(CloudEmployeeAccount::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }.orEmpty()
                hasEmitted = true
                trySend(list)
            }
        awaitClose { registration.remove() }
    }

    fun observeAllComments(): Flow<List<CloudDayComment>> = callbackFlow {
        var hasEmitted = false
        val registration = db.collection("day_comments")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    FirestoreErrorHandler.handleFirestoreError(error, OperationType.LIST, "day_comments")
                    if (!hasEmitted) {
                        hasEmitted = true
                        trySend(emptyList())
                    }
                    return@addSnapshotListener
                }
                val list = snapshot?.documents?.mapNotNull { doc ->
                    doc.toObject(CloudDayComment::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }.orEmpty().sortedWith(
                    compareByDescending<CloudDayComment> {
                        it.updatedAt?.toDate()?.time ?: it.createdAt?.toDate()?.time ?: 0L
                    }.thenByDescending { it.date }
                )
                hasEmitted = true
                trySend(list)
            }
        awaitClose { registration.remove() }
    }

    suspend fun replyToComment(
        commentId: String,
        adminReply: String,
        status: String = "RESOLVED"
    ): Result<Unit> {
        if (auth.currentUser == null) return Result.failure(IllegalStateException("Not signed in"))
        val safeStatus = if (status in setOf("PENDING", "REVIEWED", "RESOLVED")) status else "RESOLVED"
        val path = "day_comments/$commentId"
        return try {
            db.collection("day_comments").document(commentId)
                .update(
                    mapOf(
                        "adminReply" to adminReply.trim().take(500),
                        "status" to safeStatus,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).awaitTask()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteCommentAsAdmin(commentId: String): Result<Unit> {
        if (auth.currentUser == null) return Result.failure(IllegalStateException("Not signed in"))
        val path = "day_comments/$commentId"
        return try {
            db.collection("day_comments").document(commentId).delete().awaitTask()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // ==================== EMPLOYEE CLOUD READS & COMMENTS ====================

    fun observeMyEmployeeAccount(employeeCode: String): Flow<CloudEmployeeAccount?> = callbackFlow {
        var hasEmitted = false
        val code = CloudAuthCrypto.normalizeEmployeeCode(employeeCode)
        val registration = db.collection("employee_accounts").document(code)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    FirestoreErrorHandler.handleFirestoreError(error, OperationType.GET, "employee_accounts/$code")
                    if (!hasEmitted) {
                        hasEmitted = true
                        trySend(null)
                    }
                    return@addSnapshotListener
                }
                val account = snapshot?.toObject(
                    CloudEmployeeAccount::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
                hasEmitted = true
                trySend(account)
            }
        awaitClose { registration.remove() }
    }

    fun observeMyAllMonths(employeeCode: String): Flow<List<CloudEmployeeMonth>> = callbackFlow {
        var hasEmitted = false
        val code = CloudAuthCrypto.normalizeEmployeeCode(employeeCode)
        val registration = db.collection("employee_months")
            .whereEqualTo("employeeCode", code)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    FirestoreErrorHandler.handleFirestoreError(error, OperationType.LIST, "employee_months")
                    if (!hasEmitted) {
                        hasEmitted = true
                        trySend(emptyList())
                    }
                    return@addSnapshotListener
                }
                val list = snapshot?.documents?.mapNotNull { doc ->
                    doc.toObject(CloudEmployeeMonth::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }.orEmpty()
                hasEmitted = true
                trySend(list)
            }
        awaitClose { registration.remove() }
    }

    fun observeCompanyPolicy(): Flow<CloudCompanyPolicy?> = callbackFlow {
        var hasEmitted = false
        val registration = db.collection("company_policies").document("default")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    FirestoreErrorHandler.handleFirestoreError(error, OperationType.GET, "company_policies/default")
                    if (!hasEmitted) {
                        hasEmitted = true
                        trySend(null)
                    }
                    return@addSnapshotListener
                }
                val policy = snapshot?.toObject(
                    CloudCompanyPolicy::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
                hasEmitted = true
                trySend(policy)
            }
        awaitClose { registration.remove() }
    }

    fun observeMyComments(uid: String): Flow<List<CloudDayComment>> = callbackFlow {
        var hasEmitted = false
        val registration = db.collection("day_comments")
            .whereEqualTo("employeeUid", uid)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    FirestoreErrorHandler.handleFirestoreError(error, OperationType.LIST, "day_comments")
                    if (!hasEmitted) {
                        hasEmitted = true
                        trySend(emptyList())
                    }
                    return@addSnapshotListener
                }
                val list = snapshot?.documents?.mapNotNull { doc ->
                    doc.toObject(CloudDayComment::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }.orEmpty().sortedWith(
                    compareByDescending<CloudDayComment> {
                        it.updatedAt?.toDate()?.time ?: it.createdAt?.toDate()?.time ?: 0L
                    }.thenByDescending { it.date }
                )
                hasEmitted = true
                trySend(list)
            }
        awaitClose { registration.remove() }
    }

    suspend fun submitDayComment(
        employeeCode: String,
        employeeName: String,
        date: String,
        commentText: String
    ): Result<Unit> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("غير مسجل الدخول"))
        val code = CloudAuthCrypto.normalizeEmployeeCode(employeeCode)
        val cleanText = commentText.trim()
        if (cleanText.isEmpty() || cleanText.length > 500) {
            return Result.failure(IllegalArgumentException("التعليق يجب أن يكون بين 1 و 500 حرف"))
        }
        val month = if (date.length >= 7) date.take(7) else return Result.failure(IllegalArgumentException("صيغة التاريخ غير صحيحة"))
        val docId = "${code}_${date}_${UUID.randomUUID().toString().take(8)}"
        val path = "day_comments/$docId"
        return try {
            val payload = mapOf(
                "employeeCode" to code,
                "employeeName" to employeeName.trim().ifBlank { code }.take(100),
                "employeeUid" to user.uid,
                "date" to date,
                "month" to month,
                "commentText" to cleanText,
                "adminReply" to "",
                "status" to "PENDING",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("day_comments").document(docId).set(payload).awaitTask()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deletePendingComment(commentId: String): Result<Unit> {
        if (auth.currentUser == null) return Result.failure(IllegalStateException("Not signed in"))
        val path = "day_comments/$commentId"
        return try {
            db.collection("day_comments").document(commentId).delete().awaitTask()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun changeOwnPassword(rawCode: String, newPassword: String): Result<Unit> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("غير مسجل الدخول"))
        val code = CloudAuthCrypto.normalizeEmployeeCode(rawCode)
        if (newPassword.length < 4) {
            return Result.failure(IllegalArgumentException("كلمة المرور يجب أن لا تقل عن 4 أحرف أو أرقام"))
        }
        val path = "employee_accounts/$code"
        return try {
            val newHash = CloudAuthCrypto.sha256Password(code, newPassword)
            db.collection("employee_accounts").document(code)
                .update(
                    mapOf(
                        "claimedUid" to user.uid,
                        "passwordHash" to newHash,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).awaitTask()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // ==================== PAYROLL CLOUD SYNC (ADMIN & PERMITTED EMPLOYEES) ====================

    suspend fun pushSalaryProfile(
        employeeCode: String,
        profile: SalaryProfile
    ): Result<Unit> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("غير مسجل الدخول للسحابة"))
        val code = CloudAuthCrypto.salaryScopeCodeForEmployee(employeeCode)
        val path = "salary_profiles_cloud/$code"
        return try {
            val ref = db.collection("salary_profiles_cloud").document(code)
            val existing = ref.get().awaitTask()
            val payload = CloudSalaryProfile.fromSalaryProfile(code, profile, user.uid).toMutableMap()
            payload["updatedAt"] = FieldValue.serverTimestamp()
            payload["createdAt"] = if (existing.exists()) {
                existing.getTimestamp("createdAt") ?: FieldValue.serverTimestamp()
            } else {
                FieldValue.serverTimestamp()
            }
            ref.set(payload).awaitTask()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun pushSalaryItem(
        scopeCode: String,
        item: SalaryItemEntity,
        docId: String
    ): Result<Unit> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("غير مسجل الدخول للسحابة"))
        val cleanDocId = docId.trim().replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
        if (cleanDocId.isEmpty()) return Result.failure(IllegalArgumentException("Invalid salary item id"))
        val path = "salary_items_cloud/$cleanDocId"
        return try {
            val ref = db.collection("salary_items_cloud").document(cleanDocId)
            val existing = ref.get().awaitTask()
            val payload = CloudSalaryItem.fromSalaryItem(scopeCode, item, user.uid).toMutableMap()
            payload["updatedAt"] = FieldValue.serverTimestamp()
            payload["createdAt"] = if (existing.exists()) {
                existing.getTimestamp("createdAt") ?: FieldValue.serverTimestamp()
            } else {
                FieldValue.serverTimestamp()
            }
            ref.set(payload).awaitTask()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteSalaryItemFromCloud(cloudId: String): Result<Unit> {
        if (auth.currentUser == null || cloudId.isBlank()) return Result.success(Unit)
        val path = "salary_items_cloud/$cloudId"
        return try {
            db.collection("salary_items_cloud").document(cloudId).delete().awaitTask()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun pushSalarySnapshot(
        employeeCode: String,
        snapshot: MonthlySalarySnapshot
    ): Result<Unit> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("غير مسجل الدخول للسحابة"))
        val code = CloudAuthCrypto.salaryScopeCodeForEmployee(employeeCode)
        if (!snapshot.month.matches(Regex("^[0-9]{4}-[0-9]{2}$"))) return Result.success(Unit)
        val docId = "${code}_${snapshot.month}"
        val path = "salary_snapshots_cloud/$docId"
        return try {
            val ref = db.collection("salary_snapshots_cloud").document(docId)
            val existing = ref.get().awaitTask()
            val payload = CloudSalarySnapshot.fromMonthlySnapshot(code, snapshot, user.uid).toMutableMap()
            payload["updatedAt"] = FieldValue.serverTimestamp()
            payload["createdAt"] = if (existing.exists()) {
                existing.getTimestamp("createdAt") ?: FieldValue.serverTimestamp()
            } else {
                FieldValue.serverTimestamp()
            }
            ref.set(payload).awaitTask()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun observeAllEmployeeMonths(): Flow<List<CloudEmployeeMonth>> = callbackFlow {
        var hasEmitted = false
        val registration = db.collection("employee_months")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    FirestoreErrorHandler.handleFirestoreError(error, OperationType.LIST, "employee_months")
                    if (!hasEmitted) {
                        hasEmitted = true
                        trySend(emptyList())
                    }
                    return@addSnapshotListener
                }
                val list = snapshot?.documents?.mapNotNull { doc ->
                    doc.toObject(CloudEmployeeMonth::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }.orEmpty()
                hasEmitted = true
                trySend(list)
            }
        awaitClose { registration.remove() }
    }

    fun observeAllSalaryProfiles(): Flow<List<CloudSalaryProfile>> = callbackFlow {
        var hasEmitted = false
        val registration = db.collection("salary_profiles_cloud")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    FirestoreErrorHandler.handleFirestoreError(error, OperationType.LIST, "salary_profiles_cloud")
                    if (!hasEmitted) {
                        hasEmitted = true
                        trySend(emptyList())
                    }
                    return@addSnapshotListener
                }
                val list = snapshot?.documents?.mapNotNull { doc ->
                    doc.toObject(CloudSalaryProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }.orEmpty()
                hasEmitted = true
                trySend(list)
            }
        awaitClose { registration.remove() }
    }

    fun observeAllSalaryItems(): Flow<List<CloudSalaryItem>> = callbackFlow {
        var hasEmitted = false
        val registration = db.collection("salary_items_cloud")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    FirestoreErrorHandler.handleFirestoreError(error, OperationType.LIST, "salary_items_cloud")
                    if (!hasEmitted) {
                        hasEmitted = true
                        trySend(emptyList())
                    }
                    return@addSnapshotListener
                }
                val list = snapshot?.documents?.mapNotNull { doc ->
                    doc.toObject(CloudSalaryItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }.orEmpty()
                hasEmitted = true
                trySend(list)
            }
        awaitClose { registration.remove() }
    }

    fun observeAllSalarySnapshots(): Flow<List<CloudSalarySnapshot>> = callbackFlow {
        var hasEmitted = false
        val registration = db.collection("salary_snapshots_cloud")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    FirestoreErrorHandler.handleFirestoreError(error, OperationType.LIST, "salary_snapshots_cloud")
                    if (!hasEmitted) {
                        hasEmitted = true
                        trySend(emptyList())
                    }
                    return@addSnapshotListener
                }
                val list = snapshot?.documents?.mapNotNull { doc ->
                    doc.toObject(CloudSalarySnapshot::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }.orEmpty()
                hasEmitted = true
                trySend(list)
            }
        awaitClose { registration.remove() }
    }

    fun observeMySalaryProfile(employeeCode: String): Flow<CloudSalaryProfile?> = callbackFlow {
        var hasEmitted = false
        val code = CloudAuthCrypto.normalizeEmployeeCode(employeeCode)
        val registration = db.collection("salary_profiles_cloud").document(code)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    FirestoreErrorHandler.handleFirestoreError(error, OperationType.GET, "salary_profiles_cloud/$code")
                    if (!hasEmitted) {
                        hasEmitted = true
                        trySend(null)
                    }
                    return@addSnapshotListener
                }
                val prof = snapshot?.takeIf { it.exists() }?.toObject(
                    CloudSalaryProfile::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
                hasEmitted = true
                trySend(prof)
            }
        awaitClose { registration.remove() }
    }

    fun observeMySalaryItems(employeeCode: String): Flow<List<CloudSalaryItem>> = callbackFlow {
        var hasEmitted = false
        val code = CloudAuthCrypto.normalizeEmployeeCode(employeeCode)
        val registration = db.collection("salary_items_cloud")
            .whereIn("employeeCode", listOf(CloudAuthCrypto.ALL_SCOPE_CODE, code))
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    FirestoreErrorHandler.handleFirestoreError(error, OperationType.LIST, "salary_items_cloud")
                    if (!hasEmitted) {
                        hasEmitted = true
                        trySend(emptyList())
                    }
                    return@addSnapshotListener
                }
                val list = snapshot?.documents?.mapNotNull { doc ->
                    doc.toObject(CloudSalaryItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }.orEmpty()
                hasEmitted = true
                trySend(list)
            }
        awaitClose { registration.remove() }
    }

    fun observeMySalarySnapshots(employeeCode: String): Flow<List<CloudSalarySnapshot>> = callbackFlow {
        var hasEmitted = false
        val code = CloudAuthCrypto.normalizeEmployeeCode(employeeCode)
        val registration = db.collection("salary_snapshots_cloud")
            .whereEqualTo("employeeCode", code)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    FirestoreErrorHandler.handleFirestoreError(error, OperationType.LIST, "salary_snapshots_cloud")
                    if (!hasEmitted) {
                        hasEmitted = true
                        trySend(emptyList())
                    }
                    return@addSnapshotListener
                }
                val list = snapshot?.documents?.mapNotNull { doc ->
                    doc.toObject(CloudSalarySnapshot::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }.orEmpty()
                hasEmitted = true
                trySend(list)
            }
        awaitClose { registration.remove() }
    }

    // ==================== LEAVE MANAGEMENT (REQUESTS, BALANCES, ADJUSTMENTS) ====================

    fun observeAllLeaveRequests(): Flow<List<CloudLeaveRequest>> = callbackFlow {
        var hasEmitted = false
        val registration = db.collection("leave_requests")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    FirestoreErrorHandler.handleFirestoreError(error, OperationType.LIST, "leave_requests")
                    if (!hasEmitted) {
                        hasEmitted = true
                        trySend(emptyList())
                    }
                    return@addSnapshotListener
                }
                val list = snapshot?.documents?.mapNotNull { doc ->
                    doc.toObject(CloudLeaveRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }.orEmpty().sortedWith(
                    compareBy<CloudLeaveRequest> { if (it.status == "PENDING") 0 else 1 }
                        .thenByDescending { it.updatedAt?.toDate()?.time ?: it.createdAt?.toDate()?.time ?: 0L }
                        .thenByDescending { it.startDate }
                )
                hasEmitted = true
                trySend(list)
            }
        awaitClose { registration.remove() }
    }

    fun observeMyLeaveRequests(employeeCode: String): Flow<List<CloudLeaveRequest>> = callbackFlow {
        var hasEmitted = false
        val code = CloudAuthCrypto.normalizeEmployeeCode(employeeCode)
        val registration = db.collection("leave_requests")
            .whereEqualTo("employeeCode", code)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    FirestoreErrorHandler.handleFirestoreError(error, OperationType.LIST, "leave_requests")
                    if (!hasEmitted) {
                        hasEmitted = true
                        trySend(emptyList())
                    }
                    return@addSnapshotListener
                }
                val list = snapshot?.documents?.mapNotNull { doc ->
                    doc.toObject(CloudLeaveRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }.orEmpty().sortedWith(
                    compareByDescending<CloudLeaveRequest> {
                        it.updatedAt?.toDate()?.time ?: it.createdAt?.toDate()?.time ?: 0L
                    }.thenByDescending { it.startDate }
                )
                hasEmitted = true
                trySend(list)
            }
        awaitClose { registration.remove() }
    }

    fun observeAllLeaveBalances(): Flow<List<CloudLeaveBalance>> = callbackFlow {
        var hasEmitted = false
        val registration = db.collection("leave_balances")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    FirestoreErrorHandler.handleFirestoreError(error, OperationType.LIST, "leave_balances")
                    if (!hasEmitted) {
                        hasEmitted = true
                        trySend(emptyList())
                    }
                    return@addSnapshotListener
                }
                val list = snapshot?.documents?.mapNotNull { doc ->
                    doc.toObject(CloudLeaveBalance::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }.orEmpty()
                hasEmitted = true
                trySend(list)
            }
        awaitClose { registration.remove() }
    }

    fun observeMyLeaveBalances(employeeCode: String): Flow<List<CloudLeaveBalance>> = callbackFlow {
        var hasEmitted = false
        val code = CloudAuthCrypto.normalizeEmployeeCode(employeeCode)
        val registration = db.collection("leave_balances")
            .whereEqualTo("employeeCode", code)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    FirestoreErrorHandler.handleFirestoreError(error, OperationType.LIST, "leave_balances")
                    if (!hasEmitted) {
                        hasEmitted = true
                        trySend(emptyList())
                    }
                    return@addSnapshotListener
                }
                val list = snapshot?.documents?.mapNotNull { doc ->
                    doc.toObject(CloudLeaveBalance::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }.orEmpty()
                hasEmitted = true
                trySend(list)
            }
        awaitClose { registration.remove() }
    }

    fun observeAllLeaveAdjustments(): Flow<List<CloudLeaveAdjustment>> = callbackFlow {
        var hasEmitted = false
        val registration = db.collection("leave_adjustments")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    FirestoreErrorHandler.handleFirestoreError(error, OperationType.LIST, "leave_adjustments")
                    if (!hasEmitted) {
                        hasEmitted = true
                        trySend(emptyList())
                    }
                    return@addSnapshotListener
                }
                val list = snapshot?.documents?.mapNotNull { doc ->
                    doc.toObject(CloudLeaveAdjustment::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }.orEmpty().sortedByDescending { it.adjustmentDate }
                hasEmitted = true
                trySend(list)
            }
        awaitClose { registration.remove() }
    }

    fun observeMyLeaveAdjustments(employeeCode: String): Flow<List<CloudLeaveAdjustment>> = callbackFlow {
        var hasEmitted = false
        val code = CloudAuthCrypto.normalizeEmployeeCode(employeeCode)
        val registration = db.collection("leave_adjustments")
            .whereEqualTo("employeeCode", code)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    FirestoreErrorHandler.handleFirestoreError(error, OperationType.LIST, "leave_adjustments")
                    if (!hasEmitted) {
                        hasEmitted = true
                        trySend(emptyList())
                    }
                    return@addSnapshotListener
                }
                val list = snapshot?.documents?.mapNotNull { doc ->
                    doc.toObject(CloudLeaveAdjustment::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }.orEmpty().sortedByDescending { it.adjustmentDate }
                hasEmitted = true
                trySend(list)
            }
        awaitClose { registration.remove() }
    }

    suspend fun submitLeaveRequest(
        employeeCode: String,
        employeeName: String,
        startDate: String,
        endDate: String,
        notes: String = "",
        attachmentImageBase64: String = "",
        docIdOverride: String? = null,
        weeklyRestDays: Set<Int> = LeaveCalculator.DEFAULT_WEEKLY_REST_DAYS,
        holidays: List<Holiday> = emptyList()
    ): Result<String> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("غير مسجل الدخول"))
        val code = LeaveCalculator.normalizeCode(employeeCode)
        if (!CloudAuthCrypto.isValidEmployeeCodeFormat(code)) {
            return Result.failure(IllegalArgumentException("كود الموظف ($code) غير صالح للمزامنة"))
        }
        val cleanStart = LeaveCalculator.normalizeAsciiDigits(startDate.trim())
        val cleanEnd = LeaveCalculator.normalizeAsciiDigits(endDate.trim().ifBlank { cleanStart })
        val cleanNotes = notes.trim().take(500)
        val cleanAttachment = attachmentImageBase64.trim()
        if (cleanAttachment.length > 400_000) {
            return Result.failure(IllegalArgumentException("حجم الصورة المرفقة أكبر من الحد المسموح"))
        }
        if (!LeaveCalculator.isValidDate(cleanStart) || !LeaveCalculator.isValidDate(cleanEnd) || cleanEnd < cleanStart) {
            return Result.failure(IllegalArgumentException("صيغة تاريخ الإجازة غير صحيحة"))
        }
        val breakdown = LeaveCalculator.computeLeaveDayBreakdown(cleanStart, cleanEnd, weeklyRestDays, holidays)
        val daysCount = breakdown.totalDays.coerceAtLeast(1)
        val rawDocId = docIdOverride?.takeIf { it.isNotBlank() } ?: "${code}_${cleanStart}_${UUID.randomUUID().toString().take(8)}"
        val docId = rawDocId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(128)
        val path = "leave_requests/$docId"
        return try {
            val payload = mutableMapOf<String, Any>(
                "employeeCode" to code,
                "employeeName" to employeeName.trim().ifBlank { code }.take(100),
                "employeeUid" to user.uid,
                "leaveType" to LeaveCalculator.TYPE_UNASSIGNED,
                "startDate" to cleanStart,
                "endDate" to cleanEnd,
                "daysCount" to daysCount,
                "deductedDays" to breakdown.workingDeductibleDays,
                "weekendDaysCount" to breakdown.weekendDays,
                "officialHolidayDaysCount" to breakdown.officialHolidayDays,
                "reason" to cleanNotes,
                "status" to LeaveCalculator.STATUS_PENDING,
                "adminReply" to "",
                "reviewedByUid" to "",
                "reviewedByName" to "",
                "reviewedAtMs" to 0L,
                "exceptionOverride" to false,
                "lastEditedByName" to "",
                "lastEditedAtMs" to 0L,
                "editHistory" to "",
                "createdByRole" to "EMPLOYEE",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (cleanAttachment.isNotBlank()) {
                payload["attachmentImageBase64"] = cleanAttachment
            }
            db.collection("leave_requests").document(docId).set(payload).awaitTask()
            Result.success(docId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.CREATE, path)
            val wrapped = if (e is FirebaseFirestoreException && e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                Exception("تم رفض الصلاحية السحابية لطلب الإجازة. تأكد من ربط الحساب والمزامنة.", e)
            } else e
            Result.failure(wrapped)
        }
    }

    suspend fun createDirectAdminLeave(
        employeeCode: String,
        employeeName: String,
        leaveType: String,
        startDate: String,
        endDate: String,
        notes: String = "",
        adminName: String = "",
        exceptionOverride: Boolean = false,
        replacingEmployeeName: String = "",
        directManagerName: String = "",
        directSupervisorName: String = "",
        returnToWorkDate: String = "",
        docIdOverride: String? = null,
        weeklyRestDays: Set<Int> = LeaveCalculator.DEFAULT_WEEKLY_REST_DAYS,
        holidays: List<Holiday> = emptyList()
    ): Result<String> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("غير مسجل الدخول"))
        val code = LeaveCalculator.normalizeCode(employeeCode)
        if (!CloudAuthCrypto.isValidEmployeeCodeFormat(code)) {
            return Result.failure(
                IllegalArgumentException("كود الموظف ($code) غير صالح للحفظ السحابي (يجب أن يكون أرقام أو حروف إنجليزية بدون مسافات وألا يكون ${CloudAuthCrypto.ADMIN_CODE})")
            )
        }
        val cleanStart = LeaveCalculator.normalizeAsciiDigits(startDate.trim())
        val cleanEnd = LeaveCalculator.normalizeAsciiDigits(endDate.trim().ifBlank { cleanStart })
        if (!LeaveCalculator.isValidDate(cleanStart) || !LeaveCalculator.isValidDate(cleanEnd) || cleanEnd < cleanStart) {
            return Result.failure(IllegalArgumentException("صيغة تاريخ الإجازة غير صحيحة"))
        }
        val cleanReturn = LeaveCalculator.normalizeAsciiDigits(returnToWorkDate.trim())
        val safeType = leaveType.trim().takeIf { it.isNotBlank() && it.length <= 16 } ?: LeaveCalculator.TYPE_ANNUAL
        val breakdown = LeaveCalculator.computeLeaveDayBreakdown(cleanStart, cleanEnd, weeklyRestDays, holidays)
        val daysCount = breakdown.totalDays.coerceAtLeast(1)
        val rawDocId = docIdOverride?.takeIf { it.isNotBlank() } ?: "${code}_${cleanStart}_${UUID.randomUUID().toString().take(8)}"
        val docId = rawDocId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(128)
        val path = "leave_requests/$docId"
        val nowMs = System.currentTimeMillis()
        val resolvedAdminName = adminName.trim().ifBlank { user.displayName ?: user.email ?: "المسؤول" }.take(100)
        return try {
            val payload = mutableMapOf<String, Any>(
                "employeeCode" to code,
                "employeeName" to employeeName.trim().ifBlank { code }.take(100),
                "employeeUid" to "",
                "leaveType" to safeType,
                "startDate" to cleanStart,
                "endDate" to cleanEnd,
                "daysCount" to daysCount,
                "deductedDays" to breakdown.workingDeductibleDays,
                "weekendDaysCount" to breakdown.weekendDays,
                "officialHolidayDaysCount" to breakdown.officialHolidayDays,
                "reason" to notes.trim().take(500),
                "status" to LeaveCalculator.STATUS_APPROVED,
                "adminReply" to "إضافة مباشرة بواسطة المسؤول",
                "reviewedByUid" to user.uid,
                "reviewedByName" to resolvedAdminName,
                "reviewedAtMs" to nowMs,
                "exceptionOverride" to exceptionOverride,
                "lastEditedByName" to "",
                "lastEditedAtMs" to 0L,
                "editHistory" to "",
                "createdByRole" to "ADMIN",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (replacingEmployeeName.isNotBlank()) payload["replacingEmployeeName"] = replacingEmployeeName.trim().take(100)
            if (directManagerName.isNotBlank()) payload["directManagerName"] = directManagerName.trim().take(100)
            if (directSupervisorName.isNotBlank()) payload["directSupervisorName"] = directSupervisorName.trim().take(100)
            if (cleanReturn.isNotBlank()) payload["returnToWorkDate"] = cleanReturn.take(16)
            db.collection("leave_requests").document(docId).set(payload).awaitTask()
            Result.success(docId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.CREATE, path)
            val wrapped = if (e is FirebaseFirestoreException && e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                Exception("تعذر حفظ الإجازة: تم رفض الصلاحية السحابية (${user.email ?: "حساب غير موثق"})", e)
            } else e
            Result.failure(wrapped)
        }
    }

    suspend fun respondToLeaveRequest(
        requestId: String,
        status: String,
        adminReply: String = "",
        assignedLeaveType: String? = null,
        reviewedByName: String = "",
        exceptionOverride: Boolean = false,
        startDate: String? = null,
        endDate: String? = null,
        reason: String? = null,
        editHistoryAppend: String? = null,
        replacingEmployeeName: String? = null,
        directManagerName: String? = null,
        directSupervisorName: String? = null,
        returnToWorkDate: String? = null,
        weeklyRestDays: Set<Int> = LeaveCalculator.DEFAULT_WEEKLY_REST_DAYS,
        holidays: List<Holiday> = emptyList()
    ): Result<Unit> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("غير مسجل الدخول"))
        val safeStatus = if (status in setOf("APPROVED", "REJECTED", "PENDING", "CANCELLED")) status else "APPROVED"
        val cleanRequestId = requestId.trim()
        val path = "leave_requests/$cleanRequestId"
        val nowMs = System.currentTimeMillis()
        val resolvedAdminName = reviewedByName.trim().ifBlank { user.displayName ?: user.email ?: "المسؤول" }.take(100)
        return try {
            val updates = mutableMapOf<String, Any>(
                "status" to safeStatus,
                "adminReply" to adminReply.trim().take(500),
                "reviewedByUid" to user.uid,
                "reviewedByName" to resolvedAdminName,
                "reviewedAtMs" to nowMs,
                "exceptionOverride" to exceptionOverride,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val cleanAssigned = assignedLeaveType?.trim()
            if (!cleanAssigned.isNullOrBlank() && cleanAssigned.length <= 16) {
                updates["leaveType"] = cleanAssigned
            }
            val cleanStart = startDate?.let { LeaveCalculator.normalizeAsciiDigits(it.trim()) }
            val cleanEnd = endDate?.let { LeaveCalculator.normalizeAsciiDigits(it.trim()) }
            if (!cleanStart.isNullOrBlank() && !cleanEnd.isNullOrBlank() &&
                LeaveCalculator.isValidDate(cleanStart) && LeaveCalculator.isValidDate(cleanEnd) && cleanEnd >= cleanStart
            ) {
                val breakdown = LeaveCalculator.computeLeaveDayBreakdown(cleanStart, cleanEnd, weeklyRestDays, holidays)
                updates["startDate"] = cleanStart
                updates["endDate"] = cleanEnd
                updates["daysCount"] = breakdown.totalDays.coerceAtLeast(1)
                updates["deductedDays"] = breakdown.workingDeductibleDays
                updates["weekendDaysCount"] = breakdown.weekendDays
                updates["officialHolidayDaysCount"] = breakdown.officialHolidayDays
            }
            if (reason != null) {
                updates["reason"] = reason.trim().take(500)
            }
            if (!editHistoryAppend.isNullOrBlank()) {
                updates["lastEditedByName"] = resolvedAdminName
                updates["lastEditedAtMs"] = nowMs
                updates["editHistory"] = editHistoryAppend.take(1000)
            }
            if (replacingEmployeeName != null) updates["replacingEmployeeName"] = replacingEmployeeName.trim().take(100)
            if (directManagerName != null) updates["directManagerName"] = directManagerName.trim().take(100)
            if (directSupervisorName != null) updates["directSupervisorName"] = directSupervisorName.trim().take(100)
            val cleanReturn = returnToWorkDate?.let { LeaveCalculator.normalizeAsciiDigits(it.trim()) }
            if (!cleanReturn.isNullOrBlank()) updates["returnToWorkDate"] = cleanReturn.take(16)
            db.collection("leave_requests").document(cleanRequestId).update(updates).awaitTask()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.UPDATE, path)
            val wrapped = if (e is FirebaseFirestoreException && e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                Exception("تعذر تحديث الإجازة: تم رفض الصلاحية السحابية (${user.email ?: "حساب غير موثق"})", e)
            } else e
            Result.failure(wrapped)
        }
    }

    suspend fun deleteLeaveRequest(requestId: String): Result<Unit> {
        if (auth.currentUser == null) return Result.failure(IllegalStateException("Not signed in"))
        val path = "leave_requests/$requestId"
        return try {
            db.collection("leave_requests").document(requestId).delete().awaitTask()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun pushLeaveBalance(balance: LeaveBalanceEntity, adminName: String): Result<Unit> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("غير مسجل الدخول"))
        val code = CloudAuthCrypto.normalizeEmployeeCode(balance.employeeCode)
        val docId = LeaveBalanceEntity.keyFor(code, balance.year)
        val path = "leave_balances/$docId"
        val resolvedAdminName = adminName.trim().ifBlank { user.displayName ?: user.email ?: "المسؤول" }.take(100)
        return try {
            val ref = db.collection("leave_balances").document(docId)
            val existing = ref.get().awaitTask()
            val payload = mutableMapOf<String, Any>(
                "employeeCode" to code,
                "year" to balance.year,
                "annualQuota" to balance.annualQuota.coerceIn(0.0, 365.0),
                "casualQuota" to balance.casualQuota.coerceIn(0.0, 365.0),
                "updatedByAdminUid" to user.uid,
                "updatedByAdminName" to resolvedAdminName,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            payload["createdAt"] = if (existing.exists()) {
                existing.getTimestamp("createdAt") ?: FieldValue.serverTimestamp()
            } else {
                FieldValue.serverTimestamp()
            }
            ref.set(payload).awaitTask()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun pushLeaveAdjustment(adjustment: LeaveAdjustmentEntity): Result<Unit> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("غير مسجل الدخول"))
        val code = CloudAuthCrypto.normalizeEmployeeCode(adjustment.employeeCode)
        val docId = adjustment.id.ifBlank { "${code}_${adjustment.year}_${UUID.randomUUID().toString().take(8)}" }
        val path = "leave_adjustments/$docId"
        return try {
            val safeAdjType = adjustment.leaveType.trim().takeIf { it.isNotBlank() && it.length <= 16 } ?: LeaveCalculator.TYPE_ANNUAL
            val payload = mapOf(
                "employeeCode" to code,
                "year" to adjustment.year,
                "leaveType" to safeAdjType,
                "deltaDays" to adjustment.deltaDays,
                "reason" to adjustment.reason.trim().ifBlank { "تسوية يدوية" }.take(300),
                "adjustmentDate" to adjustment.adjustmentDate,
                "adminUid" to user.uid,
                "adminName" to adjustment.adminName.trim().ifBlank { user.displayName ?: user.email ?: "المسؤول" }.take(100),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("leave_adjustments").document(docId).set(payload).awaitTask()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteLeaveAdjustmentFromCloud(adjustmentId: String): Result<Unit> {
        if (auth.currentUser == null || adjustmentId.isBlank()) return Result.success(Unit)
        val path = "leave_adjustments/$adjustmentId"
        return try {
            db.collection("leave_adjustments").document(adjustmentId).delete().awaitTask()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun renameLeaveTypeInCloud(oldCode: String, newCode: String): Result<Unit> {
        if (auth.currentUser == null) return Result.success(Unit)
        val cleanOld = oldCode.trim()
        val cleanNew = newCode.trim().take(16)
        if (cleanOld.isBlank() || cleanNew.isBlank() || cleanOld == cleanNew) {
            return Result.success(Unit)
        }
        return try {
            val requestsSnap = db.collection("leave_requests").get().awaitTask()
            val reqDocs = requestsSnap.documents.filter { doc ->
                val lt = doc.getString("leaveType")?.trim().orEmpty()
                lt.equals(cleanOld, ignoreCase = true)
            }
            reqDocs.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { doc ->
                    batch.update(
                        doc.reference,
                        mapOf(
                            "leaveType" to cleanNew,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                batch.commit().awaitTask()
            }

            val adjSnap = db.collection("leave_adjustments").get().awaitTask()
            val adjDocs = adjSnap.documents.filter { doc ->
                val lt = doc.getString("leaveType")?.trim().orEmpty()
                lt.equals(cleanOld, ignoreCase = true)
            }
            adjDocs.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { doc ->
                    batch.update(
                        doc.reference,
                        mapOf(
                            "leaveType" to cleanNew,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                batch.commit().awaitTask()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.UPDATE, "leave_requests/rename")
            Result.failure(e)
        }
    }

    // ==================== ONE-SHOT NOTIFICATION SNAPSHOT FETCHERS (BACKGROUND SYNC) ====================

    data class AdminCloudNotificationSnapshot(
        val leaveRequests: List<CloudLeaveRequest>,
        val dayComments: List<CloudDayComment>
    )

    data class EmployeeCloudNotificationSnapshot(
        val account: CloudEmployeeAccount?,
        val months: List<CloudEmployeeMonth>,
        val policy: CloudCompanyPolicy?,
        val leaveRequests: List<CloudLeaveRequest>,
        val leaveBalances: List<CloudLeaveBalance>,
        val leaveAdjustments: List<CloudLeaveAdjustment>,
        val dayComments: List<CloudDayComment>,
        val salaryProfile: CloudSalaryProfile?,
        val salaryItems: List<CloudSalaryItem>,
        val salarySnapshots: List<CloudSalarySnapshot>
    )

    suspend fun fetchAdminNotificationSnapshotOneShot(): AdminCloudNotificationSnapshot? {
        if (!ensureFirebaseInitialized() || auth.currentUser == null) return null
        return try {
            val leaves = runCatching {
                db.collection("leave_requests").get().awaitTask().documents.mapNotNull { doc ->
                    doc.toObject(CloudLeaveRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
            }.getOrElse { emptyList() }
            val comments = runCatching {
                db.collection("day_comments").get().awaitTask().documents.mapNotNull { doc ->
                    doc.toObject(CloudDayComment::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
            }.getOrElse { emptyList() }
            AdminCloudNotificationSnapshot(leaveRequests = leaves, dayComments = comments)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    suspend fun fetchEmployeeNotificationSnapshotOneShot(
        uid: String,
        employeeCode: String
    ): EmployeeCloudNotificationSnapshot? {
        if (!ensureFirebaseInitialized() || auth.currentUser == null) return null
        val code = CloudAuthCrypto.normalizeEmployeeCode(employeeCode)
        if (!CloudAuthCrypto.isValidEmployeeCodeFormat(code)) return null
        return try {
            val accountSnap = db.collection("employee_accounts").document(code).get().awaitTask()
            val account = accountSnap.takeIf { it.exists() }?.toObject(
                CloudEmployeeAccount::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )
            if (account == null || !account.active || account.claimedUid != uid) {
                return null
            }

            val months = runCatching {
                db.collection("employee_months").whereEqualTo("employeeCode", code).get().awaitTask()
                    .documents.mapNotNull {
                        it.toObject(CloudEmployeeMonth::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    }
            }.getOrElse { emptyList() }

            val policy = runCatching {
                db.collection("company_policies").document("default").get().awaitTask()
                    .takeIf { it.exists() }
                    ?.toObject(CloudCompanyPolicy::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }.getOrNull()

            val leaves = runCatching {
                db.collection("leave_requests").whereEqualTo("employeeCode", code).get().awaitTask()
                    .documents.mapNotNull {
                        it.toObject(CloudLeaveRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    }
            }.getOrElse { emptyList() }

            val balances = runCatching {
                db.collection("leave_balances").whereEqualTo("employeeCode", code).get().awaitTask()
                    .documents.mapNotNull {
                        it.toObject(CloudLeaveBalance::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    }
            }.getOrElse { emptyList() }

            val adjustments = runCatching {
                db.collection("leave_adjustments").whereEqualTo("employeeCode", code).get().awaitTask()
                    .documents.mapNotNull {
                        it.toObject(CloudLeaveAdjustment::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    }
            }.getOrElse { emptyList() }

            val comments = runCatching {
                db.collection("day_comments").whereEqualTo("employeeUid", uid).get().awaitTask()
                    .documents.mapNotNull {
                        it.toObject(CloudDayComment::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    }
            }.getOrElse { emptyList() }

            val salProf = runCatching {
                db.collection("salary_profiles_cloud").document(code).get().awaitTask()
                    .takeIf { it.exists() }
                    ?.toObject(CloudSalaryProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }.getOrNull()

            val salItems = runCatching {
                db.collection("salary_items_cloud")
                    .whereIn("employeeCode", listOf(CloudAuthCrypto.ALL_SCOPE_CODE, code))
                    .get().awaitTask().documents.mapNotNull {
                        it.toObject(CloudSalaryItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    }
            }.getOrElse { emptyList() }

            val salSnaps = runCatching {
                db.collection("salary_snapshots_cloud").whereEqualTo("employeeCode", code).get().awaitTask()
                    .documents.mapNotNull {
                        it.toObject(CloudSalarySnapshot::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    }
            }.getOrElse { emptyList() }

            EmployeeCloudNotificationSnapshot(
                account = account,
                months = months,
                policy = policy,
                leaveRequests = leaves,
                leaveBalances = balances,
                leaveAdjustments = adjustments,
                dayComments = comments,
                salaryProfile = salProf,
                salaryItems = salItems,
                salarySnapshots = salSnaps
            )
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }
}

private suspend fun <T> Task<T>.awaitTask(): T = suspendCancellableCoroutine { cont ->
    addOnSuccessListener { result ->
        if (cont.isActive) cont.resume(result)
    }
    addOnFailureListener { exc ->
        if (cont.isActive) cont.resumeWithException(exc)
    }
    addOnCanceledListener {
        cont.cancel()
    }
}
