package com.movtery.zalithlauncher.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.launcherName
import com.movtery.zalithlauncher.sponsor.LastMonthSponsors
import com.movtery.zalithlauncher.viewmodel.DataOperation
import com.movtery.zalithlauncher.viewmodel.SponsorsOperation
import com.movtery.zalithlauncher.viewmodel.SponsorsViewModel
import com.movtery.zalithlauncher.viewmodel.dataOrNull
import com.movtery.zalithlauncher.ui.theme.cardColor
import com.movtery.zalithlauncher.ui.theme.onCardColor

@Composable
fun SponsorsDialog(
    viewModel: SponsorsViewModel,
    onSupportClick: () -> Unit
) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val data by viewModel.data.collectAsStateWithLifecycle()

    when (ui) {
        SponsorsOperation.None -> {}
        SponsorsOperation.LastMonth -> {
            when (val report = data.dataOrNull()?.lastMonth) {
                is LastMonthSponsors -> {
                    val effectClock = rememberSponsorEffectClock()
                    val outsideColor = onCardColor()

                    LastMonthReportDialog(
                        report = report,
                        effectClock = effectClock,
                        outsideColor = outsideColor,
                        onSupportClick = onSupportClick,
                        onClose = {
                            viewModel.closeLastMonthDialog(report.month)
                        }
                    )
                }
                else -> {
                    LaunchedEffect(Unit) { viewModel.closeDialog() }
                }
            }
        }
        SponsorsOperation.Show -> {
            val dialogBackground = cardColor(false)
            val outsideColor = onCardColor()

            AppDialog(
                onDismissRequest = viewModel::closeDialog,
                properties = DialogProperties(usePlatformDefaultWidth = false)
            ) {
                BoxWithConstraints(
                    modifier = Modifier
                        .padding(all = 16.dp)
                        .heightIn(max = rememberDialogMaxHeight())
                        .fillMaxHeight()
                        .fillMaxWidth(0.6f),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        modifier = Modifier
                            .padding(all = 6.dp)
                            .fillMaxWidth()
                            .heightIn(max = (maxHeight - 12.dp).coerceAtMost(rememberDialogMaxHeight())),
                        shape = MaterialTheme.shapes.extraLarge,
                        color = dialogBackground,
                        contentColor = onCardColor(),
                        shadowElevation = 6.dp
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 16.dp, end = 16.dp, top = 16.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.sponsors_dialog_title),
                                    style = MaterialTheme.typography.titleMedium
                                )
                                val launcherName = remember { launcherName() }
                                Text(
                                    modifier = Modifier.alpha(0.7f),
                                    text = stringResource(R.string.about_sponsors_summary, launcherName),
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }

                            when (val operation = data) {
                                is DataOperation.Loading -> {
                                    OperationStatusLayout {
                                        CircularProgressIndicator()
                                    }
                                }
                                is DataOperation.Empty,
                                is DataOperation.NoSponsors -> {
                                    OperationStatusLayout {
                                        Text(
                                            text = stringResource(R.string.sponsors_empty),
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                    }
                                }
                                is DataOperation.Result -> {
                                    val state = rememberLazyListState()
                                    val effectClock = rememberSponsorEffectClock()
                                    LazyColumn(
                                        modifier = Modifier
                                            .fadeEdge(state = state)
                                            .weight(1f, fill = false),
                                        state = state,
                                        contentPadding = PaddingValues(all = 12.dp),
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        items(operation.data.sponsors) { sponsor ->
                                            SponsorItem(
                                                sponsor = sponsor,
                                                effectClock = effectClock,
                                                outsideColor = outsideColor
                                            )
                                        }
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier
                                    .padding(bottom = 8.dp)
                                    .padding(horizontal = 12.dp)
                                    .fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilledTonalButton(
                                    modifier = Modifier.weight(0.5f),
                                    onClick = viewModel::refresh,
                                    enabled = data !is DataOperation.Loading,
                                ) {
                                    Text(stringResource(R.string.generic_refresh))
                                }

                                Button(
                                    modifier = Modifier.weight(0.5f),
                                    onClick = viewModel::closeDialog
                                ) {
                                    Text(stringResource(R.string.generic_close))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LastMonthReportDialog(
    report: LastMonthSponsors,
    effectClock: SponsorEffectClock,
    outsideColor: Color,
    onSupportClick: () -> Unit,
    onClose: () -> Unit
) {
    AppDialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .padding(all = 16.dp)
                .heightIn(max = rememberDialogMaxHeight())
                .fillMaxHeight()
                .fillMaxWidth(0.6f),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier
                    .padding(all = 6.dp)
                    .fillMaxWidth()
                    .heightIn(max = (maxHeight - 12.dp).coerceAtMost(rememberDialogMaxHeight())),
                shape = MaterialTheme.shapes.extraLarge,
                color = cardColor(false),
                contentColor = onCardColor(),
                shadowElevation = 6.dp
            ) {
                LastMonthReportContent(
                    report = report,
                    effectClock = effectClock,
                    outsideColor = outsideColor,
                    onSupportClick = onSupportClick,
                    onClose = onClose
                )
            }
        }
    }
}
