package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.ArrowPoint
import com.example.data.Competition
import com.example.data.SCORE_KEYS
import com.example.data.categoryLabel
import com.example.ui.components.InteractiveTargetFace
import com.example.ui.components.ScoreboardTable
import com.example.ui.components.StandingsTables
import com.example.ui.components.scoreColorsFor
import com.example.ui.theme.LocalTargetPalette

@Composable
fun ScoringScreen(
    competition: Competition,
    selectedArrowIndex: Int?,
    onHome: () -> Unit,
    onSelectArcher: (Int) -> Unit,
    onSelectArrowSlot: (Int) -> Unit,
    onPressScore: (String, ArrowPoint?) -> Unit,
    onUndo: () -> Unit,
    onPrevEnd: () -> Unit,
    onNextEnd: () -> Unit,
    onJumpToCell: (archerIndex: Int, endIndex: Int) -> Unit,
    onFinishNow: () -> Unit,
    onFinishAsk: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onHome() }

    val palette = LocalTargetPalette.current
    val activeA = competition.activeArcher.coerceIn(0, (competition.archers.size - 1).coerceAtLeast(0))
    val activeE = competition.activeEnd.coerceIn(0, (competition.ends - 1).coerceAtLeast(0))
    val activeArcher = competition.archers.getOrNull(activeA)
    val currentArrows = competition.endScores(activeA, activeE)

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 720.dp)
            .padding(horizontal = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header bar
        item {
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        text = competition.name,
                        style = MaterialTheme.typography.headlineSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${competition.dist} m \u00B7 Recurve \u00B7 ${competition.archers.size} archer${if (competition.archers.size == 1) "" else "s"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                OutlinedButton(
                    onClick = onHome,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("scoring_home_button")
                ) {
                    Text(stringResource(R.string.home))
                }
            }
        }

        // Main active end scoring card
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "End ${activeE + 1} of ${competition.ends}",
                            style = MaterialTheme.typography.titleLarge
                        )
                        if (activeArcher != null) {
                            Text(
                                text = "${activeArcher.name} (${categoryLabel(activeArcher.cat)})",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    // Archer chips row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        competition.archers.forEachIndexed { idx, archer ->
                            val isOn = idx == activeA
                            Surface(
                                modifier = Modifier
                                    .widthIn(min = 96.dp)
                                    .heightIn(min = 50.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onSelectArcher(idx) }
                                    .testTag("archer_chip_$idx"),
                                shape = RoundedCornerShape(10.dp),
                                color = if (isOn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                                contentColor = if (isOn) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                border = BorderStroke(
                                    1.dp,
                                    if (isOn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                                )
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Text(
                                        text = archer.name,
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        maxLines = 1
                                    )
                                    Text(
                                        text = "${archer.cat} \u00B7 ${competition.total(idx)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (isOn) {
                                            MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.88f)
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    // Arrow slots row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        for (i in 0 until competition.apE) {
                            val scoreKey = currentArrows.getOrNull(i)
                            val colors = scoreColorsFor(scoreKey)
                            val isSelected = selectedArrowIndex == i
                            val slotModifier = Modifier
                                .weight(1f)
                                .widthIn(max = 56.dp)
                                .let { m ->
                                    if (isSelected) {
                                        m.border(3.dp, MaterialTheme.colorScheme.primary, CircleShape)
                                            .padding(3.dp)
                                    } else {
                                        m
                                    }
                                }
                                .size(50.dp)
                                .clip(CircleShape)
                                .background(colors.bg)
                                .border(2.dp, colors.border, CircleShape)
                                .clickable { onSelectArrowSlot(i) }
                                .testTag("arrow_slot_$i")

                            Box(modifier = slotModifier, contentAlignment = Alignment.Center) {
                                Text(
                                    text = scoreKey.orEmpty(),
                                    color = colors.fg,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    // Running stats row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        StatChip("End", competition.endTotal(activeA, activeE).toString())
                        StatChip("Running", competition.total(activeA).toString())
                        StatChip("10+X", competition.tens(activeA).toString())
                        StatChip("X", competition.xs(activeA).toString())
                    }

                    Spacer(Modifier.height(10.dp))

                    // Interactive target face with stick pointer
                    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        InteractiveTargetFace(
                            competition = competition,
                            archerIndex = activeA,
                            activeEnd = activeE,
                            onPlaceArrow = { key, point -> onPressScore(key, point) }
                        )
                    }

                    Text(
                        text = stringResource(R.string.target_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 10.dp)
                    )

                    // 4x3 score keypad
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SCORE_KEYS.chunked(4).forEach { rowKeys ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                rowKeys.forEach { k ->
                                    val c = scoreColorsFor(k)
                                    Surface(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(58.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable { onPressScore(k, null) }
                                            .testTag("score_key_$k"),
                                        shape = RoundedCornerShape(10.dp),
                                        color = c.bg,
                                        border = BorderStroke(2.dp, c.border)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = k,
                                                color = c.fg,
                                                fontSize = 21.sp,
                                                fontWeight = FontWeight.ExtraBold
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    // Undo / Prev End / Next End controls
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onUndo,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("undo_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.undo))
                        }
                        OutlinedButton(
                            onClick = onPrevEnd,
                            enabled = activeE > 0,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("prev_end_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.prev_end))
                        }
                        OutlinedButton(
                            onClick = onNextEnd,
                            enabled = activeE < competition.ends - 1,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("next_end_button")
                        ) {
                            Text(stringResource(R.string.next_end))
                            Spacer(Modifier.width(4.dp))
                            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = stringResource(R.string.edit_arrow_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // All ends scored banner
        if (competition.allEndsScored()) {
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primary
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.all_ends_scored),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Button(
                            onClick = onFinishNow,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.onPrimary,
                                contentColor = MaterialTheme.colorScheme.primary
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.heightIn(min = 48.dp).testTag("see_results_button")
                        ) {
                            Text(stringResource(R.string.see_results))
                        }
                    }
                }
            }
        }

        // Live Scoreboard
        item {
            Spacer(Modifier.height(4.dp))
            Text(stringResource(R.string.scoreboard), style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(8.dp))
            ScoreboardTable(
                competition = competition,
                live = true,
                onJumpToCell = onJumpToCell
            )
        }

        // Live Standings
        item {
            StandingsTables(competition = competition)
        }

        // Finish competition button
        item {
            Spacer(Modifier.height(4.dp))
            OutlinedButton(
                onClick = onFinishAsk,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.danger),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
                    .testTag("finish_competition_button")
            ) {
                Text(
                    text = stringResource(R.string.finish_competition),
                    style = MaterialTheme.typography.labelLarge
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun StatChip(label: String, value: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
