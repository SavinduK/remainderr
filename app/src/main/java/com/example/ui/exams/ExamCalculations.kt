package com.example.ui.exams

import androidx.compose.ui.graphics.Color
import com.example.data.local.ExamRegistrationEntity
import com.example.data.local.ExamResultEntity
import com.example.data.local.ExamStreamEntity
import com.example.data.local.ExamSubjectMarkEntity
import com.example.ui.theme.RemainderrPalette
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

enum class ExamCardTone {
    GREEN,
    YELLOW,
    RED,
}

enum class DeansAwardStatus(val label: String) {
    ON_TRACK("On track"),
    AT_RISK("At risk"),
    NOT_ACHIEVABLE("Not achievable"),
}

sealed interface TargetRequirement {
    data object Achieved : TargetRequirement
    data class Needed(val percent: Double) : TargetRequirement
    data object NotAchievable : TargetRequirement
}

data class ExamResultWithMarks(
    val result: ExamResultEntity,
    val subjects: List<ExamSubjectMarkEntity>,
) {
    val overallPercentage: Double
        get() = calculateOverallExamPercentage(subjects)

    val subjectAveragePercentage: Double
        get() = calculateSubjectMeanPercentage(subjects)
}

data class StreamSubjectSummaryModel(
    val subjectName: String,
    val termCount: Int,
    val averagePercentage: Double,
    val completedWeightPercent: Double,
    val remainingWeightPercent: Double,
    val passRequirement: TargetRequirement,
    val distinctionRequirement: TargetRequirement,
)

data class StreamSummaryModel(
    val stream: ExamStreamEntity,
    val exams: List<ExamResultWithMarks>,
    val averagePercentage: Double,
    val completedWeightPercent: Double,
    val remainingWeightPercent: Double,
    val passRequirement: TargetRequirement,
    val distinctionRequirement: TargetRequirement,
)

data class DeansAwardSummary(
    val year: Int,
    val examCount: Int,
    val yearAverage: Double,
    val neededInRemaining: TargetRequirement,
    val status: DeansAwardStatus,
    val hasExamBelow70Closed: Boolean,
    val totalExamsTarget: Int? = null,
    val remainingExamsCount: Int? = null,
)

object ExamCalculations {
    private val displayDateFormatter = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US)

    fun parseDate(isoDate: String): LocalDate? {
        return runCatching { LocalDate.parse(isoDate.take(10)) }.getOrNull()
    }

    fun formatDate(isoDate: String): String {
        val parsed = parseDate(isoDate) ?: return isoDate
        return parsed.format(displayDateFormatter)
    }

    fun formatPercent(value: Double): String {
        val safe = if (value.isNaN() || value.isInfinite()) 0.0 else value
        return String.format(Locale.US, "%.1f%%", safe)
    }

    fun formatMark(value: Double): String {
        val safe = if (value.isNaN() || value.isInfinite()) 0.0 else value
        return if (kotlin.math.abs(safe - safe.toLong()) < 0.0001) {
            safe.toLong().toString()
        } else {
            String.format(Locale.US, "%.1f", safe)
        }
    }

    fun toneColor(tone: ExamCardTone, palette: RemainderrPalette): Color {
        return when (tone) {
            ExamCardTone.GREEN -> palette.taskGreen
            ExamCardTone.YELLOW -> Color(0xFFF59E0B)
            ExamCardTone.RED -> palette.taskRed
        }
    }

    fun averageTone(average: Double): ExamCardTone {
        return when {
            average < 50.0 -> ExamCardTone.RED
            average < 70.0 -> ExamCardTone.YELLOW
            else -> ExamCardTone.GREEN
        }
    }

    fun selectNextUpcomingExam(
        registrations: List<ExamRegistrationEntity>,
        today: LocalDate = LocalDate.now(),
    ): ExamRegistrationEntity? {
        val futureIncomplete = registrations
            .filter { reg ->
                val date = parseDate(reg.examDate)
                !reg.isCompleted && date != null && !date.isBefore(today)
            }
            .sortedBy { it.examDate }
        if (futureIncomplete.isNotEmpty()) return futureIncomplete.first()

        val pastIncomplete = registrations
            .filter { reg ->
                val date = parseDate(reg.examDate)
                !reg.isCompleted && date != null && date.isBefore(today)
            }
            .sortedByDescending { it.examDate }
        return pastIncomplete.firstOrNull()
    }

    fun topCardTone(
        registrations: List<ExamRegistrationEntity>,
        nextUpcoming: ExamRegistrationEntity?,
        today: LocalDate = LocalDate.now(),
    ): ExamCardTone {
        if (registrations.isEmpty()) return ExamCardTone.RED
        val hasPassedIncomplete = registrations.any { reg ->
            val date = parseDate(reg.examDate)
            !reg.isCompleted && date != null && date.isBefore(today)
        }
        if (hasPassedIncomplete) return ExamCardTone.RED

        if (nextUpcoming == null) return ExamCardTone.GREEN

        val date = parseDate(nextUpcoming.examDate) ?: return ExamCardTone.RED
        val daysRemaining = ChronoUnit.DAYS.between(today, date)

        return when {
            !nextUpcoming.isRegistered && daysRemaining <= 21L -> ExamCardTone.RED
            !nextUpcoming.isRegistered -> ExamCardTone.YELLOW
            else -> ExamCardTone.GREEN
        }
    }

    fun rowTone(
        registration: ExamRegistrationEntity,
        today: LocalDate = LocalDate.now(),
    ): ExamCardTone {
        if (registration.isCompleted) return ExamCardTone.GREEN
        val date = parseDate(registration.examDate) ?: return ExamCardTone.RED
        val days = ChronoUnit.DAYS.between(today, date)
        return when {
            days < 0L -> ExamCardTone.RED
            !registration.isRegistered && days <= 21L -> ExamCardTone.RED
            !registration.isRegistered -> ExamCardTone.YELLOW
            else -> ExamCardTone.GREEN
        }
    }

    fun daysRemainingLabel(
        isoDate: String,
        today: LocalDate = LocalDate.now(),
    ): String {
        val date = parseDate(isoDate) ?: return ""
        val days = ChronoUnit.DAYS.between(today, date)
        return when {
            days < 0L -> {
                val overdue = -days
                "Overdue by $overdue ${if (overdue == 1L) "day" else "days"}"
            }
            days == 0L -> "Today"
            days == 1L -> "1 day remaining"
            else -> "$days days remaining"
        }
    }

    fun subjectPercentage(subject: ExamSubjectMarkEntity): Double {
        return if (subject.outOfThisTerm > 0.0) {
            (subject.marksObtained / subject.outOfThisTerm) * 100.0
        } else {
            0.0
        }
    }

    fun calculateStreamAverage(exams: List<ExamResultWithMarks>): Double {
        if (exams.isEmpty()) return 0.0
        val totalWeight = exams.sumOf { it.result.totalOutOfFinal.coerceAtLeast(0.0) }
        if (totalWeight > 0.0) {
            val weightedPoints = exams.sumOf {
                (it.overallPercentage / 100.0) * it.result.totalOutOfFinal.coerceAtLeast(0.0)
            }
            return (weightedPoints / totalWeight) * 100.0
        }
        return exams.map { it.overallPercentage }.average()
    }

    fun calculateExpectedAverageNeeded(
        exams: List<ExamResultWithMarks>,
        targetPercent: Double,
    ): TargetRequirement {
        if (exams.isEmpty()) return TargetRequirement.Needed(targetPercent)

        val sumWeightPct = exams.sumOf { it.result.totalOutOfFinal.coerceAtLeast(0.0) }
        if (sumWeightPct <= 0.0) {
            return TargetRequirement.Needed(targetPercent)
        }

        val earnedFinalPoints = exams.sumOf {
            (it.overallPercentage / 100.0) * it.result.totalOutOfFinal.coerceAtLeast(0.0)
        }
        val remainingWeightPct = (100.0 - sumWeightPct).coerceAtLeast(0.0)

        if (remainingWeightPct <= 0.0001) {
            val achievedPct = (earnedFinalPoints / sumWeightPct) * 100.0
            return if (achievedPct >= targetPercent - 0.0001) {
                TargetRequirement.Achieved
            } else {
                TargetRequirement.NotAchievable
            }
        }

        val neededPoints = targetPercent - earnedFinalPoints
        if (neededPoints <= 0.0001) {
            return TargetRequirement.Achieved
        }

        val neededPct = (neededPoints / remainingWeightPct) * 100.0
        return if (neededPct > 100.0001) {
            TargetRequirement.NotAchievable
        } else {
            TargetRequirement.Needed(neededPct)
        }
    }

    fun calculateSubjectTargetRequirement(
        subjects: List<ExamSubjectMarkEntity>,
        targetPercent: Double,
    ): TargetRequirement {
        if (subjects.isEmpty()) return TargetRequirement.Needed(targetPercent)

        val sumWeightPct = subjects.sumOf { it.outOfFinal.coerceAtLeast(0.0) }
        if (sumWeightPct <= 0.0) {
            return TargetRequirement.Needed(targetPercent)
        }

        val earnedPoints = subjects.sumOf {
            (subjectPercentage(it) / 100.0) * it.outOfFinal.coerceAtLeast(0.0)
        }
        val remainingWeightPct = (100.0 - sumWeightPct).coerceAtLeast(0.0)

        if (remainingWeightPct <= 0.0001) {
            val achievedPct = (earnedPoints / sumWeightPct) * 100.0
            return if (achievedPct >= targetPercent - 0.0001) {
                TargetRequirement.Achieved
            } else {
                TargetRequirement.NotAchievable
            }
        }

        val neededPoints = targetPercent - earnedPoints
        if (neededPoints <= 0.0001) {
            return TargetRequirement.Achieved
        }

        val neededPct = (neededPoints / remainingWeightPct) * 100.0
        return if (neededPct > 100.0001) {
            TargetRequirement.NotAchievable
        } else {
            TargetRequirement.Needed(neededPct)
        }
    }

    fun calculateStreamSubjectSummaries(exams: List<ExamResultWithMarks>): List<StreamSubjectSummaryModel> {
        val grouped = exams
            .flatMap { it.subjects }
            .filter { it.name.isNotBlank() }
            .groupBy { it.name.trim().lowercase(Locale.US) }

        return grouped.values.map { subjects ->
            val displayName = subjects.first().name.trim()
            val totalWeight = subjects.sumOf { it.outOfFinal.coerceAtLeast(0.0) }
            val avgPct = if (totalWeight > 0.0) {
                subjects.sumOf { subjectPercentage(it) * it.outOfFinal.coerceAtLeast(0.0) } / totalWeight
            } else {
                subjects.map { subjectPercentage(it) }.average()
            }
            val remainingWeight = (100.0 - totalWeight).coerceAtLeast(0.0)
            StreamSubjectSummaryModel(
                subjectName = displayName,
                termCount = subjects.size,
                averagePercentage = avgPct,
                completedWeightPercent = totalWeight,
                remainingWeightPercent = remainingWeight,
                passRequirement = calculateSubjectTargetRequirement(subjects, 50.0),
                distinctionRequirement = calculateSubjectTargetRequirement(subjects, 70.0),
            )
        }
    }

    fun calculateDeansAwardSummary(
        allResults: List<ExamResultWithMarks>,
        year: Int,
        totalExamsTarget: Int? = null,
    ): DeansAwardSummary {
        val yearResults = allResults.filter { it.result.year == year }
        val completedCount = yearResults.size
        val validTarget = totalExamsTarget?.takeIf { it > 0 }
        val remainingCount = validTarget?.let { (it - completedCount).coerceAtLeast(0) }

        if (yearResults.isEmpty()) {
            return DeansAwardSummary(
                year = year,
                examCount = 0,
                yearAverage = 0.0,
                neededInRemaining = TargetRequirement.Needed(70.0),
                status = DeansAwardStatus.ON_TRACK,
                hasExamBelow70Closed = false,
                totalExamsTarget = validTarget,
                remainingExamsCount = remainingCount,
            )
        }

        val yearAvg = yearResults.map { it.overallPercentage }.average()

        val yearRequirement: TargetRequirement = if (validTarget != null) {
            val remaining = (validTarget - completedCount).coerceAtLeast(0)
            if (remaining == 0) {
                if (yearAvg >= 70.0 - 0.0001) TargetRequirement.Achieved else TargetRequirement.NotAchievable
            } else {
                val sumCompleted = yearResults.sumOf { it.overallPercentage }
                val totalTargetSum = 70.0 * validTarget
                val neededPerUpcoming = (totalTargetSum - sumCompleted) / remaining
                when {
                    neededPerUpcoming <= 0.0001 -> TargetRequirement.Achieved
                    neededPerUpcoming > 100.0001 -> TargetRequirement.NotAchievable
                    else -> TargetRequirement.Needed(neededPerUpcoming)
                }
            }
        } else {
            calculateExpectedAverageNeeded(yearResults, 70.0)
        }

        val status = when {
            yearRequirement is TargetRequirement.NotAchievable ->
                DeansAwardStatus.NOT_ACHIEVABLE
            yearAvg >= 70.0 - 0.0001 ->
                DeansAwardStatus.ON_TRACK
            else ->
                DeansAwardStatus.AT_RISK
        }

        return DeansAwardSummary(
            year = year,
            examCount = completedCount,
            yearAverage = yearAvg,
            neededInRemaining = yearRequirement,
            status = status,
            hasExamBelow70Closed = yearRequirement is TargetRequirement.NotAchievable,
            totalExamsTarget = validTarget,
            remainingExamsCount = remainingCount,
        )
    }

    fun formatTargetRequirement(req: TargetRequirement): String = when (req) {
        TargetRequirement.Achieved -> "Achieved ✓"
        TargetRequirement.NotAchievable -> "Not achievable"
        is TargetRequirement.Needed -> formatPercent(req.percent)
    }
}

fun calculateOverallExamPercentage(subjects: List<ExamSubjectMarkEntity>): Double {
    if (subjects.isEmpty()) return 0.0
    val totalWeight = subjects.sumOf { it.outOfFinal.coerceAtLeast(0.0) }
    if (totalWeight > 0.0) {
        val weightedSum = subjects.sumOf {
            ExamCalculations.subjectPercentage(it) * it.outOfFinal.coerceAtLeast(0.0)
        }
        return weightedSum / totalWeight
    }
    val sumObtained = subjects.sumOf { it.marksObtained }
    val sumTermMax = subjects.sumOf { it.outOfThisTerm }
    return if (sumTermMax > 0.0) (sumObtained / sumTermMax) * 100.0 else 0.0
}

fun calculateSubjectMeanPercentage(subjects: List<ExamSubjectMarkEntity>): Double {
    if (subjects.isEmpty()) return 0.0
    return subjects.map { ExamCalculations.subjectPercentage(it) }.average()
}
