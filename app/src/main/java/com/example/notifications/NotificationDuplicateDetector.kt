package com.example.notifications

import com.example.data.local.AcademicUpdateEntity
import java.util.Locale

object NotificationDuplicateDetector {

    private val messageCountSuffixRegex = Regex("""\(\s*\d+\s+messages?\s*\)$""", RegexOption.IGNORE_CASE)
    private val whitespaceRegex = Regex("""\s+""")
    private val nonAlnumRegex = Regex("""[^\p{L}\p{N}\s]""")

    fun normalize(raw: String): String {
        val trimmed = raw.trim()
            .replace(messageCountSuffixRegex, "")
            .lowercase(Locale.US)
        val stripped = nonAlnumRegex.replace(trimmed, " ")
        return whitespaceRegex.replace(stripped, " ").trim()
    }

    fun stripLeadingSender(raw: String): String {
        val idx = raw.indexOf(':')
        if (idx in 1..40) {
            return raw.substring(idx + 1).trim()
        }
        return raw.trim()
    }

    fun isDuplicate(
        packageName: String,
        groupName: String,
        body: String,
        subText: String,
        recentUpdates: List<AcademicUpdateEntity>,
    ): Boolean {
        val normBody = normalize(body)
        val normBodyNoSender = normalize(stripLeadingSender(body))
        val normSub = normalize(subText)
        val normCombined = normalize("$body $subText")

        if (normBody.isBlank() && normSub.isBlank()) return true

        val groupLower = groupName.trim().lowercase(Locale.US)

        for (existing in recentUpdates) {
            if (!existing.packageName.equals(packageName, ignoreCase = true)) continue
            if (!existing.groupName.trim().lowercase(Locale.US).equals(groupLower)) continue

            val exBody = normalize(existing.body)
            val exBodyNoSender = normalize(stripLeadingSender(existing.body))
            val exSub = normalize(existing.subText)
            val exCombined = normalize("${existing.body} ${existing.subText}")

            if (normBody.isNotEmpty() && (normBody == exBody || normBodyNoSender == exBodyNoSender)) {
                return true
            }
            if (normCombined.isNotEmpty() && normCombined == exCombined) {
                return true
            }
            if (normSub.isNotEmpty() && exSub.isNotEmpty() && normSub == exSub && normBody == exBody) {
                return true
            }

            if (areSimilar(normBodyNoSender, exBodyNoSender)) {
                return true
            }
            if (normSub.length >= 10 && exSub.length >= 10 && areSimilar(normSub, exSub) &&
                (normBody.isEmpty() || exBody.isEmpty() || areSimilar(normBody, exBody))
            ) {
                return true
            }
        }
        return false
    }

    internal fun areSimilar(a: String, b: String): Boolean {
        if (a.isBlank() || b.isBlank()) return false
        if (a == b) return true

        // One message is an expanded/truncated version of the other
        val minLen = minOf(a.length, b.length)
        if (minLen >= 14 && (a.contains(b) || b.contains(a))) {
            return true
        }

        val tokensA = a.split(' ').filter { it.length >= 2 }.toSet()
        val tokensB = b.split(' ').filter { it.length >= 2 }.toSet()
        if (tokensA.isNotEmpty() && tokensB.isNotEmpty()) {
            val intersection = tokensA.intersect(tokensB).size
            val union = tokensA.union(tokensB).size
            val jaccard = intersection.toDouble() / union.toDouble()
            if (jaccard >= 0.80) return true
        }

        val dice = bigramDiceSimilarity(a, b)
        return dice >= 0.84
    }

    private fun bigramDiceSimilarity(a: String, b: String): Double {
        if (a.length < 2 || b.length < 2) return if (a == b) 1.0 else 0.0
        val bigramsA = a.windowed(2).groupingBy { it }.eachCount()
        val bigramsB = b.windowed(2).groupingBy { it }.eachCount()
        var matches = 0
        for ((bg, countA) in bigramsA) {
            val countB = bigramsB[bg] ?: 0
            matches += minOf(countA, countB)
        }
        val total = (a.length - 1) + (b.length - 1)
        return if (total > 0) (2.0 * matches) / total else 0.0
    }
}
