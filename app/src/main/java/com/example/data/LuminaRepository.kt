package com.example.data

import android.content.Context
import com.example.R
import com.example.firebase.OperationType
import com.example.firebase.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

private const val ADMIN_EMAIL = "shazamanbutt786@gmail.com"

class LuminaRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    fun isCurrentUserAdmin(): Boolean {
        val user = auth.currentUser ?: return false
        return user.email.equals(ADMIN_EMAIL, ignoreCase = true) && user.isEmailVerified
    }

    suspend fun ensureUserProfile(): Result<Unit> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("Not authenticated"))
        val uid = user.uid
        val path = "users/$uid"
        return try {
            val docRef = db.collection("users").document(uid)
            val snapshot = docRef.get().await()
            if (!snapshot.exists()) {
                val safeName = (user.displayName?.takeIf { it.isNotBlank() } ?: "Creator").take(80)
                val payload = buildMap<String, Any> {
                    put("userId", uid)
                    put("displayName", safeName)
                    user.email?.takeIf { it.isNotBlank() }?.let { put("email", it.take(120)) }
                    put("aiCredits", 5L)
                    put("proActive", false)
                    put("createdAt", FieldValue.serverTimestamp())
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        if (userId.isBlank()) {
            emit(null)
            return@flow
        }
        val path = "users/$userId"
        db.collection("users").document(userId)
            .snapshots()
            .map { snapshot ->
                snapshot.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == userId) {
                    handleFirestoreError(firestoreError ?: error, OperationType.GET, path)
                }
                throw error
            }
            .collect { emit(it) }
    }

    fun observeUserWallpapers(userId: String): Flow<List<WallpaperRecord>> = flow {
        if (userId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "users/$userId/wallpapers"
        db.collection("users").document(userId).collection("wallpapers")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(WallpaperRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.seconds ?: Long.MAX_VALUE }
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == userId) {
                    handleFirestoreError(firestoreError ?: error, OperationType.LIST, path)
                }
                throw error
            }
            .collect { emit(it) }
    }

    suspend fun saveWallpaperRecord(
        title: String,
        prompt: String,
        category: String,
        localFileName: String,
        width: Int,
        height: Int,
        upscaled: Boolean
    ): Result<String> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/wallpapers"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("wallpapers").document()
            path = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "title" to title.trim().ifBlank { "Custom Wallpaper" }.take(100),
                "prompt" to prompt.trim().take(1000),
                "category" to category.trim().ifBlank { "AI Studio" }.take(40),
                "localFileName" to localFileName.take(200),
                "width" to width.coerceIn(64, 16384),
                "height" to height.coerceIn(64, 16384),
                "upscaled" to upscaled,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteWallpaperRecord(wallpaperId: String): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/wallpapers/$wallpaperId"
        return try {
            val uid = requireUserId()
            require(wallpaperId.isNotBlank()) { "Wallpaper ID required" }
            val docRef = db.collection("users").document(uid).collection("wallpapers").document(wallpaperId)
            path = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    fun observePublishedPrompts(): Flow<List<PromptItem>> {
        val path = "prompts"
        return db.collection(path)
            .whereEqualTo("status", "published")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(PromptItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.usageCount }
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                if (auth.currentUser != null) {
                    handleFirestoreError(firestoreError ?: error, OperationType.LIST, path)
                }
                throw error
            }
    }

    fun observeMyPrompts(userId: String): Flow<List<PromptItem>> {
        val path = "prompts"
        return db.collection(path)
            .whereEqualTo("authorId", userId)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(PromptItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.seconds ?: Long.MAX_VALUE }
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == userId) {
                    handleFirestoreError(firestoreError ?: error, OperationType.LIST, path)
                }
                throw error
            }
    }

    fun observePendingPromptsForAdmin(): Flow<List<PromptItem>> {
        val path = "prompts"
        return db.collection(path)
            .whereEqualTo("status", "pending")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(PromptItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.seconds ?: Long.MAX_VALUE }
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                if (isCurrentUserAdmin()) {
                    handleFirestoreError(firestoreError ?: error, OperationType.LIST, path)
                }
                throw error
            }
    }

    suspend fun createPrompt(
        title: String,
        promptText: String,
        category: String,
        aspectRatio: String,
        submitToPublicAdmin: Boolean
    ): Result<Unit> {
        var path = "prompts"
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim()
            val cleanPrompt = promptText.trim()
            require(cleanTitle.length in 2..80) { "Title must be between 2 and 80 characters." }
            require(cleanPrompt.length in 10..1000) { "Prompt must be between 10 and 1000 characters." }

            val isAdmin = isCurrentUserAdmin()
            val targetStatus = when {
                isAdmin && submitToPublicAdmin -> "published"
                submitToPublicAdmin -> "pending"
                else -> "private"
            }

            val docRef = db.collection("prompts").document()
            path = docRef.path
            val authorName = (auth.currentUser?.displayName?.takeIf { it.isNotBlank() } ?: "Creator").take(80)
            val safeRatio = if (aspectRatio in CuratedCatalog.aspectRatios) aspectRatio else "9:16"

            val payload = mapOf(
                "authorId" to uid,
                "authorName" to authorName,
                "title" to cleanTitle,
                "promptText" to cleanPrompt,
                "category" to category.trim().ifBlank { "Abstract" }.take(40),
                "aspectRatio" to safeRatio,
                "status" to targetStatus,
                "officialAdmin" to (isAdmin && targetStatus == "published"),
                "usageCount" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun submitPrivatePromptToAdmin(promptId: String): Result<Unit> {
        val path = "prompts/$promptId"
        return try {
            requireUserId()
            val targetStatus = if (isCurrentUserAdmin()) "published" else "pending"
            db.collection("prompts").document(promptId).update(
                mapOf(
                    "status" to targetStatus,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun moderatePrompt(promptId: String, approve: Boolean): Result<Unit> {
        val path = "prompts/$promptId"
        return try {
            requireUserId()
            check(isCurrentUserAdmin()) { "Only verified admins can moderate community prompts." }
            val newStatus = if (approve) "published" else "rejected"
            db.collection("prompts").document(promptId).update(
                mapOf(
                    "status" to newStatus,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun incrementPromptUsage(promptId: String): Result<Unit> {
        if (promptId.startsWith("admin_prebuilt_")) return Result.success(Unit)
        val path = "prompts/$promptId"
        return try {
            requireUserId()
            db.collection("prompts").document(promptId).update(
                mapOf(
                    "usageCount" to FieldValue.increment(1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateCreditsAndPro(deltaCredits: Long, proActive: Boolean? = null): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid"
        return try {
            val docRef = db.collection("users").document(uid)
            db.runTransaction { tx ->
                val snap = tx.get(docRef)
                val currentCredits = snap.getLong("aiCredits") ?: 5L
                val nextCredits = (currentCredits + deltaCredits).coerceIn(0L, 100000L)
                val updates = mutableMapOf<String, Any>(
                    "aiCredits" to nextCredits,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (proActive != null) {
                    updates["proActive"] = proActive
                }
                tx.update(docRef, updates)
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }
}
