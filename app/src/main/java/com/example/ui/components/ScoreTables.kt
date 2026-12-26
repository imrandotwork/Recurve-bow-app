package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.Competition
import com.example.data.categoryLabel
import com.example.ui.theme.LocalTargetPalette
import com.example.ui.theme.TargetPalette

data class ScoreColors(val bg: Color, val fg: Color, val border: Color)

@Composable
fun scoreColorsFor(scoreKey: String?, palette: TargetPalette = LocalTargetPalette.current): ScoreColors {
    return when (scoreKey) {
        "X", "10", "9" -> ScoreColors(palette.gold, Color(0xFF222222), palette.goldStroke)
        "8", "7" -> ScoreColors(palette.red, Color.White, palette.redStroke)
        "6", "5" -> ScoreColors(palette.blue, Color.White, palette.blueStroke)
        "4", "3" -> ScoreColors(palette.black, Color.White, Color.Black)
        "2", "1" -> ScoreColors(palette.white, Color(0xFF222222), Color(0xFF888888))
        "M" -> ScoreColors(palette.miss, Color.White, palette.missStroke)
        else -> ScoreColors(MaterialTheme.colorScheme.surface, MaterialTheme.colorScheme.onSurfaceVariant, palette.border)
    }
}

@Composable
fun <T> SegmentedChoiceRow(
    options: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        options.forEach { option ->
            val isOn = option == selected
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { onSelect(option) },
                shape = RoundedCornerShape(10.dp),
                color = if (isOn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                contentColor = if (isOn) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                border = BorderStroke(
                    width = 1.dp,
                    color = if (isOn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                )
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                    Text(
                        text = label(option),
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = if (isOn) FontWeight.Bold else FontWeight.Medium
                        ),
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
fun ArrowScoreBadge(
    scoreKey: String,
    size: Dp = 28.dp,
    modifier: Modifier = Modifier
) {
    val c = scoreColorsFor(scoreKey)
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(c.bg)
            .border(2.dp, c.border, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = scoreKey,
            color = c.fg,
            fontSize = 12.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1
        )
    }
}

@Composable
fun StandingsTables(competition: Competition, modifier: Modifier = Modifier) {
    val palette = LocalTargetPalette.current
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        listOf("M", "F").forEach { cat ->
            val ranked = competition.rankedForCategory(cat)
            if (ranked.isNotEmpty()) {
                Text(
                    text = categoryLabel(cat),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(top = 4.dp)
                )
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Archer",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                "Total",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.width(56.dp),
                                textAlign = TextAlign.Center
                            )
                            Text(
                                "10+X",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.width(50.dp),
                                textAlign = TextAlign.Center
                            )
                            Text(
                                "X",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.width(40.dp),
                                textAlign = TextAlign.Center
                            )
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        ranked.forEachIndexed { idx, row ->
                            val isLeader = row.rank == 1 && row.total > 0
                            val medal = when {
                                row.total <= 0 -> "${row.rank}."
                                row.rank == 1 -> "\uD83E\uDD47"
                                row.rank == 2 -> "\uD83E\uDD48"
                                row.rank == 3 -> "\uD83E\uDD49"
                                else -> "${row.rank}."
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(if (isLeader) palette.leaderTint else Color.Transparent)
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "$medal ${row.archer.name}",
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontWeight = if (isLeader) FontWeight.Bold else FontWeight.Medium
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = row.total.toString(),
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    modifier = Modifier.width(56.dp),
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = row.tens.toString(),
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.width(50.dp),
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = row.xs.toString(),
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.width(40.dp),
                                    textAlign = TextAlign.Center
                                )
                            }
                            if (idx < ranked.lastIndex) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ScoreboardTable(
    competition: Competition,
    live: Boolean,
    onJumpToCell: ((archerIndex: Int, endIndex: Int) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val palette = LocalTargetPalette.current
    val nameWidth = 112.dp
    val endCellWidth = 52.dp
    val statCellWidth = 56.dp
    val hScroll = rememberScrollState()

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Row(modifier = Modifier.fillMaxWidth()) {
            // Sticky Archer column
            Column(modifier = Modifier.width(nameWidth)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(38.dp)
                        .padding(horizontal = 10.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Text(
                        "Archer",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                competition.archers.forEachIndexed { a, archer ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(if (live) 48.dp else 40.dp)
                            .padding(horizontal = 10.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Text(
                            text = archer.name,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (a < competition.archers.lastIndex) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
            }

            // Vertically aligned divider separating sticky name column
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(38.dp + (if (live) 48.dp else 40.dp) * competition.archers.size + (competition.archers.size * 1).dp)
                    .background(MaterialTheme.colorScheme.outlineVariant)
            )

            // Horizontally scrollable End & Totals columns
            Column(modifier = Modifier.horizontalScroll(hScroll)) {
                Row(
                    modifier = Modifier.height(38.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    for (e in 0 until competition.ends) {
                        Text(
                            text = "E${e + 1}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.width(endCellWidth),
                            textAlign = TextAlign.Center
                        )
                    }
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(22.dp)
                            .background(MaterialTheme.colorScheme.outlineVariant)
                    )
                    Text(
                        "Total",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.width(statCellWidth),
                        textAlign = TextAlign.Center
                    )
                    Text(
                        "10+X",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.width(statCellWidth),
                        textAlign = TextAlign.Center
                    )
                    Text(
                        "X",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.width(42.dp),
                        textAlign = TextAlign.Center
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                competition.archers.forEachIndexed { a, _ ->
                    val rowHeight = if (live) 48.dp else 40.dp
                    Row(
                        modifier = Modifier.height(rowHeight),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        for (e in 0 until competition.ends) {
                            val scores = competition.endScores(a, e)
                            val isCurrent = live && a == competition.activeArcher && e == competition.activeEnd
                            val cellModifier = Modifier
                                .width(endCellWidth)
                                .height(rowHeight)
                                .background(if (isCurrent) palette.gold else Color.Transparent)
                                .let { base ->
                                    if (live && onJumpToCell != null) {
                                        base.clickable { onJumpToCell(a, e) }
                                    } else base
                                }
                            Box(modifier = cellModifier, contentAlignment = Alignment.Center) {
                                Text(
                                    text = if (scores.isEmpty()) "\u2013" else competition.endTotal(a, e).toString(),
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal
                                    ),
                                    color = if (isCurrent) Color(0xFF222222) else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(rowHeight)
                                .background(MaterialTheme.colorScheme.outlineVariant)
                        )
                        Text(
                            text = competition.total(a).toString(),
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                            modifier = Modifier.width(statCellWidth),
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = competition.tens(a).toString(),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.width(statCellWidth),
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = competition.xs(a).toString(),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.width(42.dp),
                            textAlign = TextAlign.Center
                        )
                    }
                    if (a < competition.archers.lastIndex) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
            }
        }
    }
}

@Composable
fun ArrowDetailTables(competition: Competition, modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        competition.archers.forEachIndexed { a, archer ->
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "${archer.name} (${categoryLabel(archer.cat)}) \u00B7 Total ${competition.total(a)} \u00B7 10+X ${competition.tens(a)} \u00B7 X ${competition.xs(a)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                        Row(
                            modifier = Modifier
                                .height(36.dp)
                                .padding(horizontal = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("End", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(44.dp), textAlign = TextAlign.Start)
                            for (i in 1..competition.apE) {
                                Text(i.toString(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(38.dp), textAlign = TextAlign.Center)
                            }
                            Box(modifier = Modifier.width(1.dp).height(20.dp).background(MaterialTheme.colorScheme.outlineVariant))
                            Text("End", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(48.dp), textAlign = TextAlign.Center)
                            Text("Run", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(52.dp), textAlign = TextAlign.Center)
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        var running = 0
                        for (e in 0 until competition.ends) {
                            val arr = competition.endScores(a, e)
                            val eTot = competition.endTotal(a, e)
                            running += eTot
                            Row(
                                modifier = Modifier
                                    .height(40.dp)
                                    .padding(horizontal = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("E${e + 1}", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(44.dp))
                                for (i in 0 until competition.apE) {
                                    Box(modifier = Modifier.width(38.dp), contentAlignment = Alignment.Center) {
                                        val key = arr.getOrNull(i)
                                        if (key != null) {
                                            ArrowScoreBadge(scoreKey = key, size = 26.dp)
                                        } else {
                                            Text("\u2013", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                                Box(modifier = Modifier.width(1.dp).height(40.dp).background(MaterialTheme.colorScheme.outlineVariant))
                                Text(
                                    text = if (arr.isEmpty()) "\u2013" else eTot.toString(),
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                    modifier = Modifier.width(48.dp),
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = if (arr.isEmpty()) "\u2013" else running.toString(),
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.width(52.dp),
                                    textAlign = TextAlign.Center
                                )
                            }
                            if (e < competition.ends - 1) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}
