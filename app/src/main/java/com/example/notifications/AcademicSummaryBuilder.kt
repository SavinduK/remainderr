package com.example.notifications

import com.example.data.local.AcademicSummaryEntity
import com.example.data.local.AcademicUpdateEntity
import com.example.data.local.TrackedUpdateRuleEntity
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID

object AcademicSummaryBuilder {

    const val SIX_HOURS_MILLIS: Long = 6L * 60L * 60L * 1000L

    fun sixHourWindowStartMillis(
        epochMillis: Long,
        zone: ZoneId = ZoneId.systemDefault(),
    ): Long {
        val zdt = Instant.ofEpochMilli(epochMillis).atZone(zone)
        val slotStartHour = (zdt.hour / 6) * 6
        return zdt.toLocalDate()
            .atTime(slotStartHour, 0)
            .atZone(zone)
            .toInstant()
            .toEpochMilli()
    }

    fun buildCompletedWindowSummaries(
        allUpdates: List<AcademicUpdateEntity>,
        lastSummarizedWindowEnd: Long,
        existingSummaryIds: Set<String>,
        nowMillis: Long = System.currentTimeMillis(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): Pair<List<AcademicSummaryEntity>, Long> {
        val groupUpdates = allUpdates.filter { it.sourceType == TrackedUpdateRuleEntity.RULE_TYPE_GROUP }
        if (groupUpdates.isEmpty()) return emptyList<AcademicSummaryEntity>() to lastSummarizedWindowEnd

        val currentSlotStart = sixHourWindowStartMillis(nowMillis, zone)

        val byWindow = groupUpdates.groupBy { sixHourWindowStartMillis(it.receivedAt, zone) }
        val generated = mutableListOf<AcademicSummaryEntity>()
        var maxProcessedEnd = lastSummarizedWindowEnd

        for ((windowStart, items) in byWindow.entries.sortedBy { it.key }) {
            val windowEnd = computeWindowEndMillis(windowStart, zone)
            // Only auto-create once the 6h window has elapsed (completed)
            if (windowStart >= currentSlotStart || windowEnd > nowMillis) continue
            if (windowEnd <= lastSummarizedWindowEnd) continue

            val slotId = "slot_$windowStart"
            if (slotId !in existingSummaryIds) {
                generated.add(
                    createSummaryEntity(
                        id = slotId,
                        windowStartMillis = windowStart,
                        windowEndMillis = windowEnd,
                        updates = items,
                        isManual = false,
                        createdAt = nowMillis,
                        zone = zone,
                    ),
                )
            }
            if (windowEnd > maxProcessedEnd) {
                maxProcessedEnd = windowEnd
            }
        }

        return generated to maxProcessedEnd
    }

    fun buildRollingSixHourSummary(
        allUpdates: List<AcademicUpdateEntity>,
        nowMillis: Long = System.currentTimeMillis(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): AcademicSummaryEntity? {
        val cutoff = nowMillis - SIX_HOURS_MILLIS
        val recentGroupUpdates = allUpdates.filter {
            it.sourceType == TrackedUpdateRuleEntity.RULE_TYPE_GROUP && it.receivedAt in cutoff..nowMillis
        }
        if (recentGroupUpdates.isEmpty()) return null

        return createSummaryEntity(
            id = "summary_6h_${nowMillis}_${UUID.randomUUID().toString().take(6)}",
            windowStartMillis = cutoff,
            windowEndMillis = nowMillis,
            updates = recentGroupUpdates,
            isManual = true,
            createdAt = nowMillis,
            zone = zone,
        )
    }

    fun createSummaryEntity(
        id: String,
        windowStartMillis: Long,
        windowEndMillis: Long,
        updates: List<AcademicUpdateEntity>,
        isManual: Boolean,
        createdAt: Long = System.currentTimeMillis(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): AcademicSummaryEntity {
        val sorted = updates.sortedBy { it.receivedAt }
        val groups = sorted.map { it.groupName.trim() }
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase(Locale.US) }
        val groupLabel = if (groups.isEmpty()) "Tracked Groups" else groups.joinToString(", ")
        val summaryText = formatSummaryBullets(sorted, multipleGroups = groups.size > 1, zone = zone)

        return AcademicSummaryEntity(
            id = id,
            windowStartMillis = windowStartMillis,
            windowEndMillis = windowEndMillis,
            groupSummary = groupLabel,
            messageCount = sorted.size,
            summaryText = summaryText,
            isManual = isManual,
            createdAt = createdAt,
        )
    }

    private fun formatSummaryBullets(
        sortedUpdates: List<AcademicUpdateEntity>,
        multipleGroups: Boolean,
        zone: ZoneId,
    ): String {
        val timeFmt = DateTimeFormatter.ofPattern("h:mm a", Locale.US)
        val grouped = sortedUpdates.groupBy { it.groupName.trim().ifBlank { "Updates" } }

        return grouped.entries.joinToString("\n\n") { (group, items) ->
            val lines = items.map { item ->
                val timeStr = Instant.ofEpochMilli(item.receivedAt).atZone(zone).format(timeFmt)
                val cleanBody = item.body.replace(Regex("""\s+"""), " ").trim()
                val snippet = if (cleanBody.length > 160) cleanBody.take(157).trimEnd() + "…" else cleanBody
                val extra = if (item.subText.isNotBlank()) " (${item.subText.trim()})" else ""
                "• $timeStr — $snippet$extra"
            }
            if (multipleGroups) {
                "$group (${items.size}):\n${lines.joinToString("\n")}"
            } else {
                lines.joinToString("\n")
            }
        }
    }

    private fun computeWindowEndMillis(windowStartMillis: Long, zone: ZoneId): Long {
        val startZdt: ZonedDateTime = Instant.ofEpochMilli(windowStartMillis).atZone(zone)
        return startZdt.plusHours(6).toInstant().toEpochMilli()
    }

    fun formatWindowRangeLabel(
        windowStartMillis: Long,
        windowEndMillis: Long,
        zone: ZoneId = ZoneId.systemDefault(),
    ): String {
        val start = Instant.ofEpochMilli(windowStartMillis).atZone(zone)
        val end = Instant.ofEpochMilli(windowEndMillis).atZone(zone)
        val today = LocalDate.now(zone)
        val timeFmt = DateTimeFormatter.ofPattern("h:mm a", Locale.US)
        val datePrefix = when (end.toLocalDate()) {
            today -> "Today"
            today.minusDays(1) -> "Yesterday"
            else -> end.format(DateTimeFormatter.ofPattern("MMM d", Locale.US))
        }
        return "$datePrefix • ${start.format(timeFmt)} – ${end.format(timeFmt)}"
    }
}
