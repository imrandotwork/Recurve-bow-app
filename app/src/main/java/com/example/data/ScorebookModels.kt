package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.hypot

val SCORE_KEYS = listOf("X", "10", "9", "8", "7", "6", "5", "4", "3", "2", "1", "M")
val DISTANCE_OPTIONS = listOf(25, 30, 70)
val ARROWS_PER_END_OPTIONS = listOf(3, 6)

fun todayIsoDate(): String {
    val formatter = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    return formatter.format(Date())
}

@Keep
@IgnoreExtraProperties
data class Archer(
    val name: String = "",
    val cat: String = "M" // "M" or "F"
)

@Keep
@IgnoreExtraProperties
data class ArrowPoint(
    val x: Double = 0.0,
    val y: Double = 0.0,
    val k: String = "M"
)

@Keep
@IgnoreExtraProperties
data class Competition(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "Recurve competition",
    val date: String = todayIsoDate(),
    val dist: Int = 70,
    val ends: Int = 6,
    val apE: Int = 6,
    val archers: List<Archer> = emptyList(),
    val scoresMap: Map<String, Map<String, List<String>>> = emptyMap(),
    val ptsMap: Map<String, Map<String, List<ArrowPoint>>> = emptyMap(),
    val activeEnd: Int = 0,
    val activeArcher: Int = 0,
    val status: String = STATUS_ACTIVE,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    companion object {
        const val STATUS_ACTIVE = "active"
        const val STATUS_FINISHED = "finished"
    }

    fun finished(): Boolean = status == STATUS_FINISHED

    fun endScores(archerIndex: Int, endIndex: Int): List<String> =
        scoresMap[archerIndex.toString()]?.get(endIndex.toString()) ?: emptyList()

    fun endPoints(archerIndex: Int, endIndex: Int): List<ArrowPoint> =
        ptsMap[archerIndex.toString()]?.get(endIndex.toString()) ?: emptyList()

    fun endTotal(archerIndex: Int, endIndex: Int): Int =
        endScores(archerIndex, endIndex).sumOf { arrowValue(it) }

    fun allScores(archerIndex: Int): List<String> =
        (0 until ends).flatMap { endScores(archerIndex, it) }

    fun total(archerIndex: Int): Int =
        allScores(archerIndex).sumOf { arrowValue(it) }

    fun tens(archerIndex: Int): Int =
        allScores(archerIndex).count { it == "X" || it == "10" }

    fun xs(archerIndex: Int): Int =
        allScores(archerIndex).count { it == "X" }

    fun hasAnyPoints(): Boolean =
        archers.indices.any { a -> (0 until ends).any { e -> endPoints(a, e).isNotEmpty() } }

    fun allEndsScored(): Boolean =
        archers.isNotEmpty() && archers.indices.all { a ->
            (0 until ends).all { e -> endScores(a, e).size == apE }
        }

    fun rankedForCategory(cat: String): List<RankedArcher> {
        val sorted = archers.mapIndexedNotNull { idx, archer ->
            if (archer.cat == cat) {
                RankedArcher(
                    archerIndex = idx,
                    archer = archer,
                    total = total(idx),
                    tens = tens(idx),
                    xs = xs(idx),
                    rank = 1
                )
            } else {
                null
            }
        }.sortedWith(
            compareByDescending<RankedArcher> { it.total }
                .thenByDescending { it.tens }
                .thenByDescending { it.xs }
        )

        val result = mutableListOf<RankedArcher>()
        sorted.forEachIndexed { idx, entry ->
            val prev = result.lastOrNull()
            val rank = if (prev != null && prev.total == entry.total && prev.tens == entry.tens && prev.xs == entry.xs) {
                prev.rank
            } else {
                idx + 1
            }
            result.add(entry.copy(rank = rank))
        }
        return result
    }

    fun withEndUpdated(
        archerIndex: Int,
        endIndex: Int,
        newScores: List<String>,
        newPoints: List<ArrowPoint>,
        nextArcher: Int = activeArcher,
        nextEnd: Int = activeEnd
    ): Competition {
        val aKey = archerIndex.toString()
        val eKey = endIndex.toString()

        val newScoresMap = scoresMap.toMutableMap()
        val archerScores = (newScoresMap[aKey] ?: emptyMap()).toMutableMap()
        archerScores[eKey] = newScores
        newScoresMap[aKey] = archerScores

        val newPtsMap = ptsMap.toMutableMap()
        val archerPts = (newPtsMap[aKey] ?: emptyMap()).toMutableMap()
        archerPts[eKey] = newPoints
        newPtsMap[aKey] = archerPts

        return copy(
            scoresMap = newScoresMap,
            ptsMap = newPtsMap,
            activeArcher = nextArcher.coerceIn(0, (archers.size - 1).coerceAtLeast(0)),
            activeEnd = nextEnd.coerceIn(0, (ends - 1).coerceAtLeast(0))
        )
    }
}

data class RankedArcher(
    val archerIndex: Int,
    val archer: Archer,
    val total: Int,
    val tens: Int,
    val xs: Int,
    val rank: Int
)

fun arrowValue(key: String): Int = when (key) {
    "X" -> 10
    "M" -> 0
    else -> key.toIntOrNull() ?: 0
}

fun arrowRank(key: String): Int = when (key) {
    "X" -> 11
    else -> arrowValue(key)
}

fun categoryLabel(cat: String): String = if (cat == "M") "Male" else "Female"

fun scoreAtTarget(x: Float, y: Float): String {
    val d = hypot(x.toDouble(), y.toDouble())
    return when {
        d > 100.0 -> "M"
        d <= 5.0 -> "X"
        else -> (11 - ceil(d / 10.0).toInt()).coerceIn(1, 10).toString()
    }
}

fun dropLastPointMatching(points: MutableList<ArrowPoint>, scoreKey: String) {
    for (i in points.lastIndex downTo 0) {
        if (points[i].k == scoreKey) {
            points.removeAt(i)
            return
        }
    }
}

fun generateCompetitionId(): String {
    val base = System.currentTimeMillis().toString(36)
    val suffix = (1000..9999).random().toString(36)
    return "c_${base}_${suffix}"
}

fun sanitizeDocId(raw: String?): String {
    val cleaned = raw.orEmpty().replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
    return if (cleaned.isNotBlank() && cleaned.length <= 128) cleaned else generateCompetitionId()
}

fun formatCompetitionCsv(c: Competition): String {
    fun q(s: String): String = "\"" + s.replace("\"", "\"\"") + "\""
    val header = buildList {
        add("Rank")
        add("Category")
        add("Archer")
        for (e in 0 until c.ends) add("End ${e + 1}")
        add("Total")
        add("10s+Xs")
        add("Xs")
    }
    val rows = listOf("M", "F").flatMap { cat ->
        c.rankedForCategory(cat).map { r ->
            buildList {
                add(r.rank.toString())
                add(categoryLabel(cat))
                add(r.archer.name)
                for (e in 0 until c.ends) add(c.endScores(r.archerIndex, e).joinToString(" "))
                add(r.total.toString())
                add(r.tens.toString())
                add(r.xs.toString())
            }.joinToString(",") { q(it) }
        }
    }
    return buildList {
        add("${q(c.name)},${q(c.date)},${q("${c.dist} m Recurve")}")
        add(header.joinToString(",") { q(it) })
        addAll(rows)
    }.joinToString("\n")
}

fun exportCompetitionsJson(list: List<Competition>): String {
    val historyArr = JSONArray()
    list.forEach { c ->
        val archersArr = JSONArray()
        c.archers.forEach { a ->
            archersArr.put(JSONObject().apply {
                put("name", a.name)
                put("cat", a.cat)
            })
        }
        val scoresArr = JSONArray()
        val ptsArr = JSONArray()
        for (a in c.archers.indices) {
            val archerEndsScores = JSONArray()
            val archerEndsPts = JSONArray()
            for (e in 0 until c.ends) {
                val endScoreArr = JSONArray()
                c.endScores(a, e).forEach { endScoreArr.put(it) }
                archerEndsScores.put(endScoreArr)

                val endPtArr = JSONArray()
                c.endPoints(a, e).forEach { p ->
                    endPtArr.put(JSONObject().apply {
                        put("x", p.x)
                        put("y", p.y)
                        put("k", p.k)
                    })
                }
                archerEndsPts.put(endPtArr)
            }
            scoresArr.put(archerEndsScores)
            ptsArr.put(archerEndsPts)
        }
        historyArr.put(JSONObject().apply {
            put("id", c.id)
            put("name", c.name)
            put("date", c.date)
            put("dist", c.dist)
            put("ends", c.ends)
            put("apE", c.apE)
            put("archers", archersArr)
            put("scores", scoresArr)
            put("pts", ptsArr)
            put("e", c.activeEnd)
            put("a", c.activeArcher)
            put("finished", true)
        })
    }
    return JSONObject().apply {
        put("history", historyArr)
    }.toString(2)
}

fun parseCompetitionsBackup(rawJson: String, userId: String): Result<List<Competition>> {
    return try {
        val root = JSONObject(rawJson.trim())
        val rawArray = when {
            root.has("history") && root.optJSONArray("history") != null -> root.getJSONArray("history")
            root.has("archers") && root.has("scores") -> JSONArray().put(root)
            else -> throw IllegalArgumentException("Invalid backup format")
        }

        val parsed = mutableListOf<Competition>()
        for (idx in 0 until rawArray.length()) {
            val obj = rawArray.optJSONObject(idx) ?: continue
            val archersJson = obj.optJSONArray("archers") ?: continue
            val scoresJson = obj.optJSONArray("scores") ?: continue
            if (archersJson.length() == 0 || archersJson.length() > 10) continue

            val archers = mutableListOf<Archer>()
            for (i in 0 until archersJson.length()) {
                val aObj = archersJson.optJSONObject(i) ?: continue
                val name = aObj.optString("name", "").trim().take(30)
                if (name.isEmpty()) continue
                val cat = if (aObj.optString("cat", "M") == "F") "F" else "M"
                archers.add(Archer(name = name, cat = cat))
            }
            if (archers.isEmpty()) continue

            val ends = obj.optInt("ends", scoresJson.optJSONArray(0)?.length() ?: 6).coerceIn(1, 36)
            val apE = if (obj.optInt("apE", 6) == 3) 3 else 6
            val dist = obj.optInt("dist", 70).coerceIn(1, 200)
            val compName = obj.optString("name", "Recurve competition").trim().ifEmpty { "Recurve competition" }.take(100)
            val date = obj.optString("date", todayIsoDate()).trim().ifEmpty { todayIsoDate() }.take(20)
            val id = sanitizeDocId(obj.optString("id", ""))

            val scoresMap = mutableMapOf<String, Map<String, List<String>>>()
            val ptsMap = mutableMapOf<String, Map<String, List<ArrowPoint>>>()
            val ptsJson = obj.optJSONArray("pts")

            for (a in archers.indices) {
                val archerScores = scoresJson.optJSONArray(a)
                val endScoreMap = mutableMapOf<String, List<String>>()
                val archerPts = ptsJson?.optJSONArray(a)
                val endPtMap = mutableMapOf<String, List<ArrowPoint>>()

                for (e in 0 until ends) {
                    val endArr = archerScores?.optJSONArray(e)
                    val scoreList = mutableListOf<String>()
                    if (endArr != null) {
                        for (kIdx in 0 until endArr.length()) {
                            val k = endArr.optString(kIdx, "").uppercase(Locale.US)
                            if (k in SCORE_KEYS) scoreList.add(k)
                        }
                    }
                    endScoreMap[e.toString()] = scoreList

                    val ptArr = archerPts?.optJSONArray(e)
                    val ptList = mutableListOf<ArrowPoint>()
                    if (ptArr != null) {
                        for (pIdx in 0 until ptArr.length()) {
                            val pObj = ptArr.optJSONObject(pIdx) ?: continue
                            val k = pObj.optString("k", "M").uppercase(Locale.US)
                            if (k in SCORE_KEYS) {
                                ptList.add(
                                    ArrowPoint(
                                        x = pObj.optDouble("x", 0.0).coerceIn(-110.0, 110.0),
                                        y = pObj.optDouble("y", 0.0).coerceIn(-110.0, 110.0),
                                        k = k
                                    )
                                )
                            }
                        }
                    }
                    if (ptList.isNotEmpty()) endPtMap[e.toString()] = ptList
                }
                scoresMap[a.toString()] = endScoreMap
                ptsMap[a.toString()] = endPtMap
            }

            parsed.add(
                Competition(
                    id = id,
                    userId = userId,
                    name = compName,
                    date = date,
                    dist = dist,
                    ends = ends,
                    apE = apE,
                    archers = archers,
                    scoresMap = scoresMap,
                    ptsMap = ptsMap,
                    activeEnd = obj.optInt("e", 0).coerceIn(0, ends - 1),
                    activeArcher = obj.optInt("a", 0).coerceIn(0, archers.size - 1),
                    status = Competition.STATUS_FINISHED
                )
            )
        }

        if (parsed.isEmpty()) {
            Result.failure(IllegalArgumentException("No valid competitions found in backup JSON."))
        } else {
            Result.success(parsed)
        }
    } catch (_: Exception) {
        Result.failure(IllegalArgumentException("That isn\u2019t a valid backup. Paste the full JSON export."))
    }
}

private fun escapeHtml(s: String): String =
    s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

fun buildCompetitionPrintHtml(c: Competition): String {
    val sb = StringBuilder()
    sb.append(
        """
        <!DOCTYPE html><html><head><meta charset="utf-8">
        <style>
        body{font-family:sans-serif;color:#111;padding:16px;font-variant-numeric:tabular-nums}
        h1{font-family:Georgia,serif;margin:0 0 4px}
        h2{font-family:Georgia,serif;margin:18px 0 8px;font-size:16px}
        .sub{color:#555;font-size:13px;margin:0 0 12px}
        table{border-collapse:collapse;width:100%;font-size:12px;margin-bottom:10px}
        th,td{border:1px solid #bbb;padding:5px 7px;text-align:center}
        th{background:#f2f4f1}
        td:first-child,th:first-child{text-align:left}
        .lead td{background:#fff6d6}
        .fin{font-weight:bold}
        </style></head><body>
        """.trimIndent()
    )
    sb.append("<h1>${escapeHtml(c.name)}</h1>")
    sb.append("<p class=\"sub\">${escapeHtml(c.date)} &middot; ${c.dist} m &middot; Recurve &middot; ${c.ends} ends</p>")

    sb.append("<h2>Final standings</h2>")
    listOf("M", "F").forEach { cat ->
        val ranked = c.rankedForCategory(cat)
        if (ranked.isNotEmpty()) {
            sb.append("<h3>${categoryLabel(cat)}</h3><table><tr><th>Archer</th><th>Total</th><th>10+X</th><th>X</th></tr>")
            ranked.forEach { r ->
                val cls = if (r.rank == 1 && r.total > 0) " class=\"lead\"" else ""
                sb.append("<tr$cls><td>${r.rank}. ${escapeHtml(r.archer.name)}</td><td><b>${r.total}</b></td><td>${r.tens}</td><td>${r.xs}</td></tr>")
            }
            sb.append("</table>")
        }
    }

    sb.append("<h2>Scorecard</h2><table><tr><th>Archer</th>")
    for (e in 0 until c.ends) sb.append("<th>E${e + 1}</th>")
    sb.append("<th>Total</th><th>10+X</th><th>X</th></tr>")
    c.archers.forEachIndexed { a, archer ->
        sb.append("<tr><td>${escapeHtml(archer.name)}</td>")
        for (e in 0 until c.ends) {
            val scores = c.endScores(a, e)
            sb.append("<td>${if (scores.isEmpty()) "&ndash;" else c.endTotal(a, e)}</td>")
        }
        sb.append("<td class=\"fin\">${c.total(a)}</td><td>${c.tens(a)}</td><td>${c.xs(a)}</td></tr>")
    }
    sb.append("</table>")

    sb.append("<h2>Arrow by arrow</h2>")
    c.archers.forEachIndexed { a, archer ->
        sb.append("<p class=\"sub\"><b>${escapeHtml(archer.name)}</b> (${categoryLabel(archer.cat)}) &middot; Total ${c.total(a)} &middot; 10+X ${c.tens(a)} &middot; X ${c.xs(a)}</p>")
        sb.append("<table><tr><th>End</th>")
        for (i in 1..c.apE) sb.append("<th>$i</th>")
        sb.append("<th>End</th><th>Run</th></tr>")
        var run = 0
        for (e in 0 until c.ends) {
            val arr = c.endScores(a, e)
            run += c.endTotal(a, e)
            sb.append("<tr><td>E${e + 1}</td>")
            for (i in 0 until c.apE) sb.append("<td>${arr.getOrNull(i) ?: "&ndash;"}</td>")
            sb.append("<td class=\"fin\">${if (arr.isEmpty()) "&ndash;" else c.endTotal(a, e)}</td><td>${if (arr.isEmpty()) "&ndash;" else run}</td></tr>")
        }
        sb.append("</table>")
    }
    sb.append("</body></html>")
    return sb.toString()
}
