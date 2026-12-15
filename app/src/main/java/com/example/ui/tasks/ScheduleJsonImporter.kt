package com.example.ui.tasks

import com.example.data.local.TaskEntity
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import java.util.UUID

data class ParsedScheduleItem(
    val entity: TaskEntity,
    val localDate: LocalDate,
    val hasExplicitId: Boolean,
)

object ScheduleJsonImporter {

    private val lenientJson = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val collectionKeys = listOf(
        "tasks",
        "schedule",
        "events",
        "items",
        "entries",
        "classes",
        "sessions",
        "agenda",
        "days",
    )

    private val dateParsers: List<DateTimeFormatter> = listOf(
        DateTimeFormatter.ISO_LOCAL_DATE,
        DateTimeFormatter.ofPattern("yyyy/M/d", Locale.US),
        DateTimeFormatter.ofPattern("d-M-yyyy", Locale.US),
        DateTimeFormatter.ofPattern("d/M/yyyy", Locale.US),
        DateTimeFormatter.ofPattern("M/d/yyyy", Locale.US),
        DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US),
        DateTimeFormatter.ofPattern("MMMM d, yyyy", Locale.US),
        DateTimeFormatter.ofPattern("d MMM yyyy", Locale.US),
        DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.US),
    )

    private val timeParsers: List<DateTimeFormatter> = listOf(
        DateTimeFormatter.ofPattern("H:mm:ss", Locale.US),
        DateTimeFormatter.ofPattern("H:mm", Locale.US),
        DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("h:mm a").toFormatter(Locale.US),
        DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("h:mma").toFormatter(Locale.US),
        DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("h a").toFormatter(Locale.US),
        DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("ha").toFormatter(Locale.US),
    )

    fun parse(
        rawJson: String,
        defaultDate: LocalDate,
        zone: ZoneId = ZoneId.systemDefault(),
    ): List<ParsedScheduleItem> {
        val cleaned = rawJson.trim().removePrefix("\uFEFF")
        if (cleaned.isBlank()) return emptyList()

        val root = lenientJson.parseToJsonElement(cleaned)
        val results = mutableListOf<ParsedScheduleItem>()
        collectFromElement(
            element = root,
            inheritedDate = defaultDate,
            hasExplicitInheritedDate = false,
            zone = zone,
            out = results,
        )
        return results
    }

    private fun collectFromElement(
        element: JsonElement,
        inheritedDate: LocalDate,
        hasExplicitInheritedDate: Boolean,
        zone: ZoneId,
        out: MutableList<ParsedScheduleItem>,
    ) {
        when (element) {
            is JsonArray -> {
                element.forEach { child ->
                    collectFromElement(child, inheritedDate, hasExplicitInheritedDate, zone, out)
                }
            }

            is JsonObject -> {
                // First check if this object itself is a task/event entry
                val looksLikeTask = hasAnyKey(
                    element,
                    listOf("title", "name", "subject", "task", "event", "activity", "summary"),
                )
                if (looksLikeTask) {
                    parseTaskObject(
                        obj = element,
                        inheritedDate = inheritedDate,
                        hasExplicitInheritedDate = hasExplicitInheritedDate,
                        zone = zone,
                    )?.let { out.add(it) }
                    return
                }

                // Check for wrapper-level date/day context (e.g. {"date": "2026-12-01", "tasks": [...]})
                val wrapperDateStr = firstString(element, listOf("date", "day", "startDate", "scheduledDate"))
                val wrapperDate = wrapperDateStr?.let { parseLocalDate(it, inheritedDate, zone) }
                val effectiveDate = wrapperDate ?: inheritedDate
                val effectiveExplicit = hasExplicitInheritedDate || (wrapperDate != null)

                // Check known container keys
                var handledKnownKey = false
                for (key in collectionKeys) {
                    val child = element[key] ?: continue
                    handledKnownKey = true
                    collectFromElement(child, effectiveDate, effectiveExplicit, zone, out)
                }
                if (handledKnownKey) return

                // Otherwise treat object entries as date/weekday-grouped map: {"2026-12-01": [...], "Monday": [...]}
                for ((key, value) in element) {
                    val keyDate = parseLocalDate(key, inheritedDate, zone)
                    collectFromElement(
                        element = value,
                        inheritedDate = keyDate ?: effectiveDate,
                        hasExplicitInheritedDate = keyDate != null || effectiveExplicit,
                        zone = zone,
                        out = out,
                    )
                }
            }

            else -> Unit
        }
    }

    private fun parseTaskObject(
        obj: JsonObject,
        inheritedDate: LocalDate,
        hasExplicitInheritedDate: Boolean,
        zone: ZoneId,
    ): ParsedScheduleItem? {
        val title = firstString(
            obj,
            listOf("title", "name", "subject", "task", "event", "activity", "summary"),
        )?.trim().orEmpty()
        if (title.isBlank()) return null

        val descPart = firstString(
            obj,
            listOf("description", "desc", "notes", "note", "details"),
        )?.trim().orEmpty()
        val locationPart = firstString(
            obj,
            listOf("location", "room", "venue", "place"),
        )?.trim().orEmpty()
        val description = listOf(locationPart, descPart)
            .filter { it.isNotBlank() }
            .distinct()
            .joinToString(" • ")

        val rawDate = firstString(obj, listOf("date", "day", "startDate", "dueDate", "scheduledDate"))
        val rawStartField = firstString(obj, listOf("startTime", "start_time", "start", "from", "begin"))
        val rawEndField = firstString(obj, listOf("endTime", "end_time", "end", "to", "until"))
        val rawTimeRange = firstString(obj, listOf("time", "timeRange", "time_range", "slot"))

        val (resolvedStartRaw, resolvedEndRaw) = resolveStartEndStrings(
            startField = rawStartField,
            endField = rawEndField,
            rangeField = rawTimeRange,
        )

        val dateFromStart = resolvedStartRaw?.let { extractDateFromIsoDateTime(it, zone) }
        val localDate = rawDate?.let { parseLocalDate(it, inheritedDate, zone) }
            ?: dateFromStart
            ?: inheritedDate

        val startTime = resolvedStartRaw?.let { parseLocalTime(it, zone) }
        val endTime = resolvedEndRaw?.let { parseLocalTime(it, zone) }

        val dateIso = localDate.atStartOfDay(zone).toInstant().toString()
        val startIso = startTime?.let { localDate.atTime(it).atZone(zone).toInstant().toString() }
        val endIso = endTime?.let { localDate.atTime(it).atZone(zone).toInstant().toString() }

        val completed = firstBoolean(obj, listOf("completed", "done", "isCompleted", "is_completed")) ?: false
        val rawId = firstString(obj, listOf("id"))?.trim()?.takeIf { it.isNotBlank() }
        val createdDate = firstString(obj, listOf("createdDate", "createdAt"))
            ?.takeIf { it.isNotBlank() }
            ?: Instant.now().toString()

        return ParsedScheduleItem(
            entity = TaskEntity(
                id = rawId ?: "import_${UUID.randomUUID()}",
                title = title,
                description = description,
                completed = completed,
                date = dateIso,
                startTime = startIso,
                endTime = endIso,
                createdDate = createdDate,
                isImported = true,
            ),
            localDate = localDate,
            hasExplicitId = rawId != null,
        )
    }

    private fun resolveStartEndStrings(
        startField: String?,
        endField: String?,
        rangeField: String?,
    ): Pair<String?, String?> {
        if (!startField.isNullOrBlank() || !endField.isNullOrBlank()) {
            return startField to endField
        }
        val range = rangeField?.trim()?.takeIf { it.isNotBlank() } ?: return null to null
        val separatorRegex = Regex("""\s*(?:-|–|—|\bto\b)\s*""", RegexOption.IGNORE_CASE)
        // Avoid splitting an ISO date/datetime like 2026-12-01T09:00:00Z
        if (!range.contains('T') && !Regex("""^\d{4}-\d{2}-\d{2}""").containsMatchIn(range)) {
            val parts = range.split(separatorRegex)
            if (parts.size == 2) {
                return parts[0].trim() to parts[1].trim()
            }
        }
        return range to null
    }

    private fun extractDateFromIsoDateTime(raw: String, zone: ZoneId): LocalDate? {
        val text = raw.trim()
        if (!text.contains('T')) return null
        return runCatching { Instant.parse(text).atZone(zone).toLocalDate() }.getOrNull()
            ?: runCatching { OffsetDateTime.parse(text).atZoneSameInstant(zone).toLocalDate() }.getOrNull()
            ?: runCatching { LocalDateTime.parse(text).toLocalDate() }.getOrNull()
    }

    private fun parseLocalDate(raw: String, referenceDate: LocalDate, zone: ZoneId): LocalDate? {
        val text = raw.trim()
        if (text.isBlank()) return null

        runCatching { return Instant.parse(text).atZone(zone).toLocalDate() }
        runCatching { return OffsetDateTime.parse(text).atZoneSameInstant(zone).toLocalDate() }
        runCatching { return LocalDateTime.parse(text).toLocalDate() }

        when (text.lowercase(Locale.US)) {
            "today" -> return LocalDate.now(zone)
            "tomorrow" -> return LocalDate.now(zone).plusDays(1)
            "yesterday" -> return LocalDate.now(zone).minusDays(1)
        }

        parseWeekday(text)?.let { dow ->
            return LocalDate.now(zone).with(TemporalAdjusters.nextOrSame(dow))
        }

        // Fast-path yyyy-MM-dd prefix if followed by time/space
        if (text.length >= 10 && text[4] == '-' && text[7] == '-') {
            runCatching { return LocalDate.parse(text.substring(0, 10), DateTimeFormatter.ISO_LOCAL_DATE) }
        }

        for (formatter in dateParsers) {
            val parsed = runCatching { LocalDate.parse(text, formatter) }.getOrNull()
            if (parsed != null) return parsed
        }
        return null
    }

    private fun parseLocalTime(raw: String, zone: ZoneId): LocalTime? {
        val text = raw.trim()
        if (text.isBlank()) return null

        if (text.contains('T')) {
            runCatching { return Instant.parse(text).atZone(zone).toLocalTime() }
            runCatching { return OffsetDateTime.parse(text).atZoneSameInstant(zone).toLocalTime() }
            runCatching { return LocalDateTime.parse(text).toLocalTime() }
        }

        val normalized = text
            .replace(".", "")
            .replace(Regex("""\s+"""), " ")
            .trim()

        for (formatter in timeParsers) {
            val parsed = runCatching { LocalTime.parse(normalized, formatter) }.getOrNull()
            if (parsed != null) return parsed
        }
        return null
    }

    private fun parseWeekday(raw: String): DayOfWeek? {
        return when (raw.trim().lowercase(Locale.US)) {
            "monday", "mon" -> DayOfWeek.MONDAY
            "tuesday", "tue", "tues" -> DayOfWeek.TUESDAY
            "wednesday", "wed" -> DayOfWeek.WEDNESDAY
            "thursday", "thu", "thur", "thurs" -> DayOfWeek.THURSDAY
            "friday", "fri" -> DayOfWeek.FRIDAY
            "saturday", "sat" -> DayOfWeek.SATURDAY
            "sunday", "sun" -> DayOfWeek.SUNDAY
            else -> null
        }
    }

    private fun hasAnyKey(obj: JsonObject, keys: List<String>): Boolean {
        return keys.any { obj.containsKey(it) }
    }

    private fun firstString(obj: JsonObject, keys: List<String>): String? {
        for (key in keys) {
            val primitive = obj[key] as? JsonPrimitive ?: continue
            val value = primitive.contentOrNull
            if (!value.isNullOrBlank()) return value
        }
        return null
    }

    private fun firstBoolean(obj: JsonObject, keys: List<String>): Boolean? {
        for (key in keys) {
            val primitive = obj[key] as? JsonPrimitive ?: continue
            primitive.booleanOrNull?.let { return it }
            when (primitive.contentOrNull?.trim()?.lowercase(Locale.US)) {
                "true", "1", "yes" -> return true
                "false", "0", "no" -> return false
            }
        }
        return null
    }
}
