package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.Competition
import com.example.ui.components.ArrowDetailTables
import com.example.ui.components.GroupTargetThumbnail
import com.example.ui.components.ScoreboardTable
import com.example.ui.components.StandingsTables
import com.example.ui.components.printCompetitionResults

@Composable
fun ResultsScreen(
    competition: Competition,
    onHome: () -> Unit,
    onCsvClick: () -> Unit,
    onJsonClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onHome() }

    val context = LocalContext.current

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 720.dp)
            .padding(horizontal = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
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
                        style = MaterialTheme.typography.headlineMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${competition.date} \u00B7 ${competition.dist} m \u00B7 Recurve \u00B7 ${competition.ends} ends",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                OutlinedButton(
                    onClick = onHome,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("results_home_button")
                ) {
                    Text(stringResource(R.string.home))
                }
            }
        }

        // Final standings
        item {
            Text(stringResource(R.string.final_standings), style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(4.dp))
            StandingsTables(competition = competition)
        }

        // Scorecard summary
        item {
            Spacer(Modifier.height(4.dp))
            Text(stringResource(R.string.scorecard), style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(8.dp))
            ScoreboardTable(competition = competition, live = false)
        }

        // Arrow-by-arrow detail tables
        item {
            Spacer(Modifier.height(4.dp))
            Text(stringResource(R.string.arrow_by_arrow), style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(8.dp))
            ArrowDetailTables(competition = competition)
        }

        // Arrow position groupings grid
        if (competition.hasAnyPoints()) {
            item {
                Spacer(Modifier.height(4.dp))
                Text(stringResource(R.string.arrow_positions), style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    competition.archers.chunked(2).forEachIndexed { rowIdx, pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            pair.forEachIndexed { colIdx, archer ->
                                val archerIdx = rowIdx * 2 + colIdx
                                Surface(
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(10.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        GroupTargetThumbnail(
                                            competition = competition,
                                            archerIndex = archerIdx,
                                            archerName = archer.name
                                        )
                                        Spacer(Modifier.height(6.dp))
                                        Text(
                                            text = archer.name,
                                            style = MaterialTheme.typography.bodyMedium,
                                            textAlign = TextAlign.Center,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                            if (pair.size == 1) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }

        // Export / Print bar
        item {
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onCsvClick,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("results_csv_button")
                ) {
                    Text(stringResource(R.string.csv))
                }
                OutlinedButton(
                    onClick = onJsonClick,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("results_json_button")
                ) {
                    Text(stringResource(R.string.json))
                }
                OutlinedButton(
                    onClick = { printCompetitionResults(context, competition) },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("results_print_button")
                ) {
                    Text(stringResource(R.string.print))
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}
