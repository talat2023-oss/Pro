package com.example.data.cloud

import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import org.json.JSONArray
import org.json.JSONObject

enum class OperationType {
    CREATE,
    UPDATE,
    DELETE,
    LIST,
    GET,
    WRITE
}

object FirestoreErrorHandler {
    private const val TAG = "FirestoreError"

    fun handleFirestoreError(
        error: Exception,
        operationType: OperationType,
        path: String?
    ) {
        val currentUser = try {
            FirebaseAuth.getInstance().currentUser
        } catch (_: Exception) {
            null
        }

        val payload = JSONObject().apply {
            put("error", error.message ?: error.javaClass.simpleName)
            put("operationType", operationType.name.lowercase())
            put("path", path ?: JSONObject.NULL)
            put(
                "authInfo",
                JSONObject().apply {
                    put("userId", currentUser?.uid ?: JSONObject.NULL)
                    put("email", currentUser?.email ?: JSONObject.NULL)
                    put("emailVerified", currentUser?.isEmailVerified ?: false)
                    val providers = JSONArray()
                    currentUser?.providerData?.forEach { info ->
                        providers.put(
                            JSONObject().apply {
                                put("providerId", info.providerId)
                                put("displayName", info.displayName ?: JSONObject.NULL)
                            }
                        )
                    }
                    put("providerInfo", providers)
                }
            )
        }

        Log.e(TAG, "Firestore Security Error: $payload", error)
    }
}
