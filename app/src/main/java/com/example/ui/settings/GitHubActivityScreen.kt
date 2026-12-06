package com.example.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.local.GitHubCommitEntity
import com.example.data.local.GitHubDailySummaryEntity
import com.example.ui.theme.RemainderrTheme
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val repoChartPalette = listOf(
    Color(0xFF3B82F6), // Blue
    Color(0xFF10B981), // Emerald
    Color(0xFFF59E0B), // Amber
    Color(0xFFA78BFA), // Violet
    Color(0xFFF43F5E), // Rose
    Color(0xFF06B6D4), // Cyan
    Color(0xFFFB923C), // Orange
    Color(0xFF84CC16), // Lime
    Color(0xFFEC4899), // Pink
    Color(0xFF818CF8), // Indigo
)

private fun buildRepoColorMap(commits: List<GitHubCommitEntity>): Map<String, Color> {
    val repos = commits.map { it.repoFullName }
        .filter { it.isNotBlank() }
        .distinct()
        .sorted()
    val map = LinkedHashMap<String, Color>(repos.size)
    repos.forEachIndexed { index, repo ->
        map[repo] = repoChartPalette[index % repoChartPalette.size]
    }
    return map
}

@Composable
fun GitHubActivityScreen(
    viewModel: GitHubActivityViewModel,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val palette = RemainderrTheme.palette
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshConfigSnapshot()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var isRawDataExpanded by rememberSaveable { mutableStateOf(false) }
    var selectedRepoFilter by rememberSaveable { mutableStateOf<String?>(null) }
    var chartDaysWindow by rememberSaveable { mutableIntStateOf(7) }

    val repoColors = remember(state.commits) { buildRepoColorMap(state.commits) }
    val availableRepos = remember(repoColors) { repoColors.keys.toList() }

    val filteredCommits = remember(state.commits, selectedRepoFilter) {
        val filter = selectedRepoFilter
        if (filter == null) state.commits
        else state.commits.filter { it.repoFullName.equals(filter, ignoreCase = true) }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.background)
            .statusBarsPadding(),
    ) {
        // Header matching EmailTrackingScreen / NotificationTrackingScreen
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 22.dp, end = 10.dp, top = 12.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.github_activity_title),
                    color = palette.title,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.5).sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (state.hasPatConfigured && state.username.isNotBlank()) {
                    Text(
                        text = "@${state.username}" + if (state.lastSyncedAt > 0L) {
                            " • Synced ${formatShortSyncTime(state.lastSyncedAt)}"
                        } else {
                            ""
                        },
                        color = palette.subtext,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                val fetchEnabled = state.hasPatConfigured && !state.isFetching && !state.isSummarizing
                IconButton(
                    onClick = { viewModel.fetchNow() },
                    enabled = fetchEnabled,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("fetch_github_commits_button"),
                ) {
                    if (state.isFetching) {
                        CircularProgressIndicator(
                            color = palette.accent,
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = "Fetch GitHub commits",
                            tint = if (fetchEnabled) palette.accent else palette.accent.copy(alpha = 0.4f),
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }

                val summarizeEnabled = !state.isSummarizing && !state.isFetching && state.commits.isNotEmpty()
                IconButton(
                    onClick = { viewModel.summarizeCommitsNow() },
                    enabled = summarizeEnabled,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("summarize_github_commits_button"),
                ) {
                    if (state.isSummarizing) {
                        CircularProgressIndicator(
                            color = palette.accent,
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                        )
                    } else {
                        BadgedBox(
                            badge = {
                                if (state.unsummarizedCount > 0) {
                                    Badge(
                                        containerColor = palette.accent,
                                        contentColor = Color.White,
                                    ) {
                                        Text(
                                            text = if (state.unsummarizedCount > 99) "99+" else state.unsummarizedCount.toString(),
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                }
                            },
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AutoAwesome,
                                contentDescription = "Summarize commits with Gemini",
                                tint = if (summarizeEnabled) palette.accent else palette.accent.copy(alpha = 0.4f),
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                }

                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("github_activity_settings_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Settings,
                        contentDescription = "Configure GitHub PAT in Settings",
                        tint = if (!state.hasPatConfigured) palette.subtext else palette.accent,
                        modifier = Modifier.size(21.dp),
                    )
                }
            }
        }

        LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.weight(1f),
        ) {
            state.statusMessage?.let { msg ->
                item(key = "github_status_banner") {
                    val accentColor = if (state.isStatusError) palette.taskRed else palette.accent
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(accentColor.copy(alpha = 0.12f))
                            .border(1.dp, accentColor.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                            .padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = msg,
                            color = palette.title,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp),
                        )
                        IconButton(
                            onClick = { viewModel.dismissStatus() },
                            modifier = Modifier.size(48.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Dismiss status",
                                tint = palette.subtext,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }

            // Top Repo Activity Graph Card
            if (state.commits.isNotEmpty() || state.hasPatConfigured) {
                item(key = "github_activity_graph") {
                    RepoActivityGraphCard(
                        commits = state.commits,
                        repoColors = repoColors,
                        daysWindow = chartDaysWindow,
                        selectedRepoFilter = selectedRepoFilter,
                        onSelectWindow = { chartDaysWindow = it },
                        onToggleRepoFilter = { repo ->
                            selectedRepoFilter = if (selectedRepoFilter.equals(repo, ignoreCase = true)) null else repo
                        },
                    )
                }
            }

            // Summaries or Empty States
            if (!state.hasPatConfigured && state.summaries.isEmpty() && state.commits.isEmpty()) {
                item(key = "empty_github_pat") {
                    Card(
                        shape = RoundedCornerShape(24.dp),
                        colors = CardDefaults.cardColors(containerColor = palette.card),
                        border = BorderStroke(1.dp, palette.border),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(palette.accent.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Code,
                                    contentDescription = null,
                                    tint = palette.accent,
                                    modifier = Modifier.size(24.dp),
                                )
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "GitHub token not configured",
                                color = palette.title,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Add a Personal Access Token in Settings to automatically fetch commits every 15 minutes and generate daily AI summaries.",
                                color = palette.subtext,
                                fontSize = 13.sp,
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            TextButton(
                                onClick = onOpenSettings,
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("open_github_settings_button"),
                            ) {
                                Text(
                                    text = "Open Settings",
                                    color = palette.accent,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                }
            } else if (state.summaries.isEmpty()) {
                item(key = "empty_github_summaries") {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = palette.card),
                        border = BorderStroke(1.dp, palette.border),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = if (state.commits.isEmpty()) {
                                "No commits cached yet. Tap Refresh above to fetch the last 7 days."
                            } else {
                                "Commits cached (${state.commits.size}). Tap the sparkles button above to generate daily AI summaries."
                            },
                            color = palette.subtext,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(18.dp),
                        )
                    }
                }
            } else {
                items(state.summaries, key = { "github_summary_${it.id}" }) { summary ->
                    GitHubDailySummaryCard(
                        summary = summary,
                        onDelete = { viewModel.deleteSummary(summary.id) },
                    )
                }
            }

            // Separate Expandable Raw Commit Data Section
            if (state.commits.isNotEmpty()) {
                item(key = "raw_commit_data_toggle") {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = palette.card),
                        border = BorderStroke(1.dp, palette.border),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 52.dp)
                            .clickable { isRawDataExpanded = !isRawDataExpanded }
                            .testTag("toggle_github_raw_data_section"),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Raw Commit Data (${state.commits.size})",
                                    color = palette.title,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = if (isRawDataExpanded) "Tap to collapse" else "Collapsed • Tap to inspect raw commits",
                                    color = palette.subtext,
                                    fontSize = 12.sp,
                                )
                            }
                            Icon(
                                imageVector = if (isRawDataExpanded) {
                                    Icons.Filled.KeyboardArrowUp
                                } else {
                                    Icons.Filled.KeyboardArrowDown
                                },
                                contentDescription = if (isRawDataExpanded) "Collapse raw commit data" else "Expand raw commit data",
                                tint = palette.subtext,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                }

                if (isRawDataExpanded) {
                    if (availableRepos.size > 1) {
                        item(key = "github_raw_repo_filters") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                RepoFilterChip(
                                    label = "All (${state.commits.size})",
                                    dotColor = null,
                                    selected = selectedRepoFilter == null,
                                    onClick = { selectedRepoFilter = null },
                                )
                                availableRepos.forEach { repo ->
                                    val selected = selectedRepoFilter.equals(repo, ignoreCase = true)
                                    val repoCount = state.commits.count { it.repoFullName.equals(repo, ignoreCase = true) }
                                    RepoFilterChip(
                                        label = "${repo.substringAfter('/')} ($repoCount)",
                                        dotColor = repoColors[repo],
                                        selected = selected,
                                        onClick = { selectedRepoFilter = if (selected) null else repo },
                                    )
                                }
                            }
                        }
                    }

                    items(filteredCommits, key = { "raw_commit_${it.id}" }) { commit ->
                        RawGitHubCommitCard(
                            commit = commit,
                            repoColor = repoColors[commit.repoFullName] ?: palette.accent,
                            onDelete = { viewModel.deleteCommit(commit.id) },
                        )
                    }
                }
            }

            item(key = "bottom_spacer") {
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RepoActivityGraphCard(
    commits: List<GitHubCommitEntity>,
    repoColors: Map<String, Color>,
    daysWindow: Int,
    selectedRepoFilter: String?,
    onSelectWindow: (Int) -> Unit,
    onToggleRepoFilter: (String) -> Unit,
) {
    val palette = RemainderrTheme.palette
    val zone = remember { ZoneId.systemDefault() }
    val today = remember { LocalDate.now(zone) }
    val dayDates = remember(today, daysWindow) {
        (daysWindow - 1 downTo 0).map { offset -> today.minusDays(offset.toLong()) }
    }
    val dayIsoList = remember(dayDates) { dayDates.map { it.toString() } }

    val commitsByDayAndRepo = remember(commits, dayIsoList, selectedRepoFilter) {
        val allowed = dayIsoList.toSet()
        commits.filter { commit ->
            val day = commit.dayIso.ifBlank {
                Instant.ofEpochMilli(commit.committedAt).atZone(zone).toLocalDate().toString()
            }
            day in allowed && (selectedRepoFilter == null || commit.repoFullName.equals(selectedRepoFilter, ignoreCase = true))
        }.groupBy { commit ->
            commit.dayIso.ifBlank {
                Instant.ofEpochMilli(commit.committedAt).atZone(zone).toLocalDate().toString()
            }
        }.mapValues { (_, list) ->
            list.groupBy { it.repoFullName }.mapValues { it.value.size }
        }
    }

    val totalInWindow = remember(commitsByDayAndRepo) {
        commitsByDayAndRepo.values.sumOf { repoCounts -> repoCounts.values.sum() }
    }
    val maxDayCommits = remember(commitsByDayAndRepo) {
        (commitsByDayAndRepo.values.maxOfOrNull { it.values.sum() } ?: 0).coerceAtLeast(1)
    }

    val activeReposInWindow = remember(commits, dayIsoList) {
        val allowed = dayIsoList.toSet()
        commits.filter {
            val day = it.dayIso.ifBlank {
                Instant.ofEpochMilli(it.committedAt).atZone(zone).toLocalDate().toString()
            }
            day in allowed
        }.groupBy { it.repoFullName }
            .mapValues { it.value.size }
            .entries
            .sortedByDescending { it.value }
    }

    val dayLabelFmt = remember { DateTimeFormatter.ofPattern("d MMM", Locale.US) }
    val shortDayFmt = remember { DateTimeFormatter.ofPattern("d", Locale.US) }
    val density = LocalDensity.current

    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = palette.card),
        border = BorderStroke(1.dp, palette.border.copy(alpha = 0.7f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("github_repo_activity_graph_card"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = "Repo Activity",
                        color = palette.title,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "$totalInWindow commit(s) in last $daysWindow days",
                        color = palette.subtext,
                        fontSize = 12.sp,
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(7, 14).forEach { window ->
                        val selected = daysWindow == window
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(
                                    if (selected) palette.accent.copy(alpha = 0.2f) else palette.background,
                                )
                                .border(
                                    1.dp,
                                    if (selected) palette.accent else palette.border,
                                    RoundedCornerShape(50),
                                )
                                .clickable { onSelectWindow(window) }
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                        ) {
                            Text(
                                text = "${window}D",
                                color = if (selected) palette.accent else palette.subtext,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            val labelTextColor = palette.subtext.toArgb()
            val countTextColor = palette.title.toArgb()
            val gridLineColor = palette.border.copy(alpha = 0.55f)
            val emptyBarColor = palette.secondarySurface.copy(alpha = 0.5f)
            val textSizePx = with(density) { 10.sp.toPx() }
            val countSizePx = with(density) { 10.5.sp.toPx() }

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(164.dp),
            ) {
                val leftAxisWidth = 24.dp.toPx()
                val topPad = 18.dp.toPx()
                val bottomPad = 24.dp.toPx()
                val chartWidth = (size.width - leftAxisWidth).coerceAtLeast(1f)
                val chartHeight = (size.height - topPad - bottomPad).coerceAtLeast(1f)
                val baseY = topPad + chartHeight

                val axisPaint = android.graphics.Paint().apply {
                    isAntiAlias = true
                    textSize = textSizePx
                    color = labelTextColor
                    textAlign = android.graphics.Paint.Align.RIGHT
                }
                val xLabelPaint = android.graphics.Paint().apply {
                    isAntiAlias = true
                    textSize = textSizePx
                    color = labelTextColor
                    textAlign = android.graphics.Paint.Align.CENTER
                }
                val countPaint = android.graphics.Paint().apply {
                    isAntiAlias = true
                    textSize = countSizePx
                    color = countTextColor
                    textAlign = android.graphics.Paint.Align.CENTER
                    isFakeBoldText = true
                }

                // Horizontal gridlines: max, mid, 0
                val dashEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                val gridValues = listOf(0, (maxDayCommits + 1) / 2, maxDayCommits).distinct()
                gridValues.forEach { value ->
                    val ratio = value.toFloat() / maxDayCommits.toFloat()
                    val y = baseY - (chartHeight * ratio)
                    drawLine(
                        color = gridLineColor,
                        start = Offset(leftAxisWidth, y),
                        end = Offset(size.width, y),
                        strokeWidth = 1.dp.toPx(),
                        pathEffect = if (value == 0) null else dashEffect,
                    )
                    drawContext.canvas.nativeCanvas.drawText(
                        value.toString(),
                        leftAxisWidth - 6.dp.toPx(),
                        y + (textSizePx * 0.35f),
                        axisPaint,
                    )
                }

                val slotCount = dayDates.size.coerceAtLeast(1)
                val slotWidth = chartWidth / slotCount
                val barWidth = (slotWidth * (if (slotCount <= 7) 0.46f else 0.56f))
                    .coerceIn(8.dp.toPx(), 26.dp.toPx())
                val segmentGap = 2.dp.toPx()
                val corner = 4.dp.toPx()

                dayDates.forEachIndexed { index, dayDate ->
                    val iso = dayDate.toString()
                    val centerX = leftAxisWidth + (index + 0.5f) * slotWidth
                    val leftX = centerX - (barWidth / 2f)
                    val repoCounts = commitsByDayAndRepo[iso].orEmpty()
                    val totalForDay = repoCounts.values.sum()

                    if (totalForDay == 0) {
                        val stubHeight = 4.dp.toPx()
                        drawRoundRect(
                            color = emptyBarColor,
                            topLeft = Offset(leftX, baseY - stubHeight),
                            size = Size(barWidth, stubHeight),
                            cornerRadius = CornerRadius(corner, corner),
                        )
                    } else {
                        val orderedRepos = repoCounts.entries.sortedBy { it.key }
                        var currentBottom = baseY
                        val totalBarHeight = (totalForDay.toFloat() / maxDayCommits.toFloat()) * chartHeight
                        val totalGaps = ((orderedRepos.size - 1).coerceAtLeast(0)) * segmentGap
                        val availableHeight = (totalBarHeight - totalGaps).coerceAtLeast(4.dp.toPx())

                        orderedRepos.forEachIndexed { segIndex, (repoName, count) ->
                            val segHeight = ((count.toFloat() / totalForDay.toFloat()) * availableHeight)
                                .coerceAtLeast(4.dp.toPx())
                            val segTop = currentBottom - segHeight
                            val color = repoColors[repoName] ?: repoChartPalette[0]
                            drawRoundRect(
                                color = color,
                                topLeft = Offset(leftX, segTop),
                                size = Size(barWidth, segHeight),
                                cornerRadius = CornerRadius(corner, corner),
                            )
                            currentBottom = segTop - if (segIndex < orderedRepos.lastIndex) segmentGap else 0f
                        }

                        drawContext.canvas.nativeCanvas.drawText(
                            totalForDay.toString(),
                            centerX,
                            (currentBottom - 5.dp.toPx()).coerceAtLeast(countSizePx),
                            countPaint,
                        )
                    }

                    // X-axis label
                    val drawLabel = when {
                        slotCount <= 7 -> true
                        index == 0 || index == slotCount - 1 || index % 2 == 1 -> true
                        else -> false
                    }
                    if (drawLabel) {
                        val label = when {
                            dayDate == today -> "Today"
                            slotCount <= 7 -> dayDate.format(dayLabelFmt)
                            else -> dayDate.format(shortDayFmt)
                        }
                        drawContext.canvas.nativeCanvas.drawText(
                            label,
                            centerX,
                            size.height - 4.dp.toPx(),
                            xLabelPaint,
                        )
                    }
                }
            }

            if (activeReposInWindow.isNotEmpty()) {
                Spacer(modifier = Modifier.height(12.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    activeReposInWindow.forEach { (repoName, count) ->
                        val color = repoColors[repoName] ?: repoChartPalette[0]
                        val isSelected = selectedRepoFilter.equals(repoName, ignoreCase = true)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(
                                    if (isSelected) color.copy(alpha = 0.18f) else palette.background,
                                )
                                .border(
                                    1.dp,
                                    if (isSelected) color else palette.border,
                                    RoundedCornerShape(50),
                                )
                                .clickable { onToggleRepoFilter(repoName) }
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(color),
                            )
                            Text(
                                text = "${repoName.substringAfter('/')} ($count)",
                                color = if (isSelected) palette.title else palette.text,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GitHubDailySummaryCard(
    summary: GitHubDailySummaryEntity,
    onDelete: () -> Unit,
) {
    val palette = RemainderrTheme.palette
    val dateHeader = remember(summary.dayIso) { formatGitHubSummaryDate(summary.dayIso) }
    val bulletLines = remember(summary.summaryText) { extractGitHubSummaryBullets(summary.summaryText) }

    Card(
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(containerColor = palette.card),
        border = BorderStroke(1.dp, palette.border.copy(alpha = 0.65f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("github_daily_summary_card_${summary.dayIso}"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(palette.accent.copy(alpha = 0.16f))
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        Text(
                            text = "Summary",
                            color = palette.accent,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Text(
                        text = "${summary.commitCount} commit(s) • ${summary.repoSummary}",
                        color = palette.subtext,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.DeleteOutline,
                        contentDescription = "Delete summary",
                        tint = palette.subtext,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = dateHeader,
                color = palette.title,
                fontSize = 16.5.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = 22.sp,
            )

            if (bulletLines.isNotEmpty()) {
                bulletLines.forEachIndexed { index, line ->
                    Spacer(modifier = Modifier.height(if (index == 0) 10.dp else 8.dp))
                    Text(
                        text = line,
                        color = palette.text,
                        fontSize = 13.5.sp,
                        lineHeight = 20.sp,
                    )
                }
            }
        }
    }
}

@Composable
private fun RepoFilterChip(
    label: String,
    dotColor: Color?,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val palette = RemainderrTheme.palette
    val activeColor = dotColor ?: palette.accent
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .defaultMinSize(minHeight = 36.dp)
            .clip(RoundedCornerShape(50))
            .background(if (selected) activeColor.copy(alpha = 0.16f) else palette.card)
            .border(1.dp, if (selected) activeColor else palette.border, RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        if (dotColor != null) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(dotColor),
            )
        }
        Text(
            text = label,
            color = if (selected) activeColor else palette.subtext,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun RawGitHubCommitCard(
    commit: GitHubCommitEntity,
    repoColor: Color,
    onDelete: () -> Unit,
) {
    val palette = RemainderrTheme.palette
    val timeLabel = remember(commit.committedAt) { formatCommitTimestamp(commit.committedAt) }
    var expanded by remember { mutableStateOf(false) }

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = palette.card),
        border = BorderStroke(1.dp, palette.border),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { expanded = !expanded },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(repoColor),
                    )
                    Text(
                        text = commit.repoFullName,
                        color = repoColor,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = timeLabel,
                        color = palette.subtext,
                        fontSize = 11.sp,
                    )
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DeleteOutline,
                            contentDescription = "Delete commit",
                            tint = palette.subtext,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            val firstLine = commit.message.lines().firstOrNull().orEmpty().trim()
            Text(
                text = firstLine.ifBlank { commit.message },
                color = palette.title,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = if (expanded) 10 else 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(end = 10.dp),
            )

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = commit.sha.take(7),
                    color = palette.accent,
                    fontSize = 11.5.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "• ${commit.author}",
                    color = palette.subtext,
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (expanded && commit.message.contains('\n')) {
                val rest = commit.message.lines().drop(1).joinToString("\n").trim()
                if (rest.isNotBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = rest,
                        color = palette.text,
                        fontSize = 12.5.sp,
                        lineHeight = 18.sp,
                        modifier = Modifier.padding(end = 10.dp),
                    )
                }
            }
        }
    }
}

private fun formatGitHubSummaryDate(dayIso: String): String {
    val parsed = runCatching { LocalDate.parse(dayIso) }.getOrNull() ?: return dayIso
    return parsed.format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.US))
}

private fun extractGitHubSummaryBullets(rawText: String): List<String> {
    return rawText.lines()
        .map { it.trim().replace("**", "").trimStart('#').trim() }
        .filter { it.isNotBlank() }
        .map { line ->
            when {
                line.startsWith("•") -> "• " + line.removePrefix("•").trim()
                line.startsWith("- ") -> "• " + line.removePrefix("- ").trim()
                line.startsWith("* ") -> "• " + line.removePrefix("* ").trim()
                line.startsWith("– ") -> "• " + line.removePrefix("– ").trim()
                else -> "• $line"
            }
        }
}

private fun formatCommitTimestamp(epochMillis: Long): String {
    if (epochMillis <= 0L) return ""
    val fmt = DateTimeFormatter.ofPattern("d MMM • h:mm a", Locale.US)
    return Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()).format(fmt)
}

private fun formatShortSyncTime(epochMillis: Long): String {
    if (epochMillis <= 0L) return ""
    val fmt = DateTimeFormatter.ofPattern("h:mm a", Locale.US)
    return Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()).format(fmt)
}
