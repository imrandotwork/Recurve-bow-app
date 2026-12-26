package com.example.data

import com.google.firebase.Firebase
import com.google.firebase.Timestamp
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
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class CompetitionRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        check(!uid.isNullOrBlank()) { "User must be signed in with Google before accessing Firestore." }
        return uid
    }

    private fun competitionsRef(userId: String) =
        db.collection("users").document(userId).collection("competitions")

    fun observeCompetitions(userId: String): Flow<List<Competition>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user changed; refusing cross-user read." }
        val path = "users/$uid/competitions"
        emitAll(
            competitionsRef(uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.documents.mapNotNull { doc -> doc.toCompetitionSafe() }
                        .sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun createCompetition(competition: Competition): Result<String> {
        val docId = sanitizeDocId(competition.id.ifBlank { generateCompetitionId() })
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/competitions/$docId"
        return try {
            val uid = requireUserId()
            require(competition.archers.size in 1..10) { "Competition requires 1 to 10 archers." }
            require(competition.ends in 1..36) { "Ends must be between 1 and 36." }
            require(competition.apE == 3 || competition.apE == 6) { "Arrows per end must be 3 or 6." }

            val docRef = competitionsRef(uid).document(docId)
            docPath = docRef.path
            docRef.set(buildCreatePayload(uid, competition)).await()
            Result.success(docId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateCompetitionProgress(competition: Competition): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/competitions/${competition.id}"
        return try {
            val uid = requireUserId()
            require(competition.id.isNotBlank()) { "Competition ID must not be blank." }
            val docRef = competitionsRef(uid).document(competition.id)
            docPath = docRef.path
            val payload = mapOf(
                "scoresMap" to encodeScoresMap(competition.scoresMap),
                "ptsMap" to encodePointsMap(competition.ptsMap),
                "activeEnd" to competition.activeEnd.coerceIn(0, (competition.ends - 1).coerceAtLeast(0)),
                "activeArcher" to competition.activeArcher.coerceIn(0, (competition.archers.size - 1).coerceAtLeast(0)),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun finishCompetition(competition: Competition): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/competitions/${competition.id}"
        return try {
            val uid = requireUserId()
            require(competition.id.isNotBlank()) { "Competition ID must not be blank." }
            val docRef = competitionsRef(uid).document(competition.id)
            docPath = docRef.path
            val payload = mapOf(
                "status" to Competition.STATUS_FINISHED,
                "scoresMap" to encodeScoresMap(competition.scoresMap),
                "ptsMap" to encodePointsMap(competition.ptsMap),
                "activeEnd" to competition.activeEnd.coerceIn(0, (competition.ends - 1).coerceAtLeast(0)),
                "activeArcher" to competition.activeArcher.coerceIn(0, (competition.archers.size - 1).coerceAtLeast(0)),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteCompetition(competitionId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/competitions/$competitionId"
        return try {
            val uid = requireUserId()
            require(competitionId.isNotBlank()) { "Competition ID must not be blank." }
            val docRef = competitionsRef(uid).document(competitionId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun importCompetitions(
        items: List<Competition>,
        existingIds: Set<String>
    ): Result<Int> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/competitions"
        return try {
            val uid = requireUserId()
            val toAdd = items.filter { it.id !in existingIds }
            toAdd.forEach { comp ->
                val docId = sanitizeDocId(comp.id)
                val docRef = competitionsRef(uid).document(docId)
                docPath = docRef.path
                docRef.set(buildCreatePayload(uid, comp.copy(status = Competition.STATUS_FINISHED))).await()
            }
            Result.success(toAdd.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    private fun buildCreatePayload(uid: String, comp: Competition): Map<String, Any> {
        val status = if (comp.status == Competition.STATUS_FINISHED) {
            Competition.STATUS_FINISHED
        } else {
            Competition.STATUS_ACTIVE
        }
        return mapOf(
            "userId" to uid,
            "name" to comp.name.trim().ifEmpty { "Recurve competition" }.take(100),
            "date" to comp.date.trim().ifEmpty { todayIsoDate() }.take(20),
            "dist" to comp.dist.coerceIn(1, 200),
            "ends" to comp.ends.coerceIn(1, 36),
            "apE" to if (comp.apE == 3) 3 else 6,
            "archers" to comp.archers.map { mapOf("name" to it.name.trim().take(30), "cat" to if (it.cat == "F") "F" else "M") },
            "scoresMap" to encodeScoresMap(comp.scoresMap),
            "ptsMap" to encodePointsMap(comp.ptsMap),
            "activeEnd" to comp.activeEnd.coerceIn(0, (comp.ends - 1).coerceAtLeast(0)),
            "activeArcher" to comp.activeArcher.coerceIn(0, (comp.archers.size - 1).coerceAtLeast(0)),
            "status" to status,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
    }

    private fun encodeScoresMap(raw: Map<String, Map<String, List<String>>>): Map<String, Map<String, List<String>>> =
        raw.mapValues { (_, endsMap) -> endsMap.mapValues { (_, list) -> list.toList() } }

    private fun encodePointsMap(raw: Map<String, Map<String, List<ArrowPoint>>>): Map<String, Map<String, List<Map<String, Any>>>> =
        raw.mapValues { (_, endsMap) ->
            endsMap.mapValues { (_, list) ->
                list.map { p -> mapOf("x" to p.x, "y" to p.y, "k" to p.k) }
            }
        }

    // Safe explicit deserialization with Number coercion and ServerTimestampBehavior.ESTIMATE
    @Suppress("UNCHECKED_CAST")
    private fun DocumentSnapshot.toCompetitionSafe(): Competition? {
        val data = data ?: return null
        val archersRaw = data["archers"] as? List<*> ?: return null
        val archers = archersRaw.mapNotNull { entry ->
            val m = entry as? Map<*, *> ?: return@mapNotNull null
            Archer(
                name = m["name"] as? String ?: "",
                cat = if (m["cat"] == "F") "F" else "M"
            )
        }
        if (archers.isEmpty()) return null

        val scoresRaw = data["scoresMap"] as? Map<*, *> ?: emptyMap<String, Any>()
        val scoresMap = scoresRaw.entries.associate { (aKey, endVal) ->
            val endsRaw = endVal as? Map<*, *> ?: emptyMap<String, Any>()
            aKey.toString() to endsRaw.entries.associate { (eKey, listVal) ->
                val list = (listVal as? List<*>)?.mapNotNull { it as? String } ?: emptyList()
                eKey.toString() to list
            }
        }

        val ptsRaw = data["ptsMap"] as? Map<*, *> ?: emptyMap<String, Any>()
        val ptsMap = ptsRaw.entries.associate { (aKey, endVal) ->
            val endsRaw = endVal as? Map<*, *> ?: emptyMap<String, Any>()
            aKey.toString() to endsRaw.entries.associate { (eKey, listVal) ->
                val list = (listVal as? List<*>)?.mapNotNull { item ->
                    val m = item as? Map<*, *> ?: return@mapNotNull null
                    ArrowPoint(
                        x = (m["x"] as? Number)?.toDouble() ?: 0.0,
                        y = (m["y"] as? Number)?.toDouble() ?: 0.0,
                        k = m["k"] as? String ?: "M"
                    )
                } ?: emptyList()
                eKey.toString() to list
            }
        }

        val endsCount = ((data["ends"] as? Number)?.toInt() ?: 6).coerceIn(1, 36)
        val statusRaw = data["status"] as? String
        val status = if (statusRaw == Competition.STATUS_FINISHED) {
            Competition.STATUS_FINISHED
        } else {
            Competition.STATUS_ACTIVE
        }

        return Competition(
            id = id,
            userId = data["userId"] as? String ?: "",
            name = data["name"] as? String ?: "Recurve competition",
            date = data["date"] as? String ?: todayIsoDate(),
            dist = ((data["dist"] as? Number)?.toInt() ?: 70).coerceIn(1, 200),
            ends = endsCount,
            apE = if ((data["apE"] as? Number)?.toInt() == 3) 3 else 6,
            archers = archers,
            scoresMap = scoresMap,
            ptsMap = ptsMap,
            activeEnd = ((data["activeEnd"] as? Number)?.toInt() ?: 0).coerceIn(0, endsCount - 1),
            activeArcher = ((data["activeArcher"] as? Number)?.toInt() ?: 0).coerceIn(0, archers.size - 1),
            status = status,
            createdAt = getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
            updatedAt = getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        )
    }
}
