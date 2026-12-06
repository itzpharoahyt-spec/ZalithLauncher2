/*
 * Zalith Launcher 2
 * Copyright (C) 2025-2026 MovTery <movtery228@qq.com> and contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 * See the GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/gpl-3.0.txt>.
 */

package com.movtery.zalithlauncher.viewmodel

import com.movtery.zalithlauncher.sponsor.LastMonthSponsors
import com.movtery.zalithlauncher.sponsor.MonthlySponsors
import com.movtery.zalithlauncher.sponsor.Sponsor
import com.movtery.zalithlauncher.sponsor.SponsorPlan
import com.movtery.zalithlauncher.sponsor.SponsorPlanEffect
import com.movtery.zalithlauncher.sponsor.SponsorPrefs
import com.movtery.zalithlauncher.sponsor.SponsorUser
import com.movtery.zalithlauncher.ui.components.AppDialog
import com.movtery.zalithlauncher.ui.components.LastMonthReportContent
import com.movtery.zalithlauncher.ui.components.OperationStatusLayout
import com.movtery.zalithlauncher.ui.components.SponsorItem
import com.movtery.zalithlauncher.ui.components.SponsorEffectClock
import com.movtery.zalithlauncher.ui.components.fadeEdge
import com.movtery.zalithlauncher.ui.components.rememberDialogMaxHeight
import com.movtery.zalithlauncher.ui.components.rememberSponsorEffectClock
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.launcherName
import com.movtery.zalithlauncher.path.GLOBAL_CLIENT
import com.movtery.zalithlauncher.path.GLOBAL_JSON
import com.movtery.zalithlauncher.path.PathManager
import com.movtery.zalithlauncher.sponsor.LastMonthSponsors
import com.movtery.zalithlauncher.sponsor.MonthlySponsors
import com.movtery.zalithlauncher.sponsor.SponsorPrefs
import com.movtery.zalithlauncher.ui.components.AppDialog
import com.movtery.zalithlauncher.ui.components.LastMonthReportContent
import com.movtery.zalithlauncher.ui.components.OperationStatusLayout
import com.movtery.zalithlauncher.ui.components.SponsorItem
import com.movtery.zalithlauncher.ui.components.SponsorEffectClock
import com.movtery.zalithlauncher.ui.components.fadeEdge
import com.movtery.zalithlauncher.ui.components.rememberDialogMaxHeight
import com.movtery.zalithlauncher.ui.components.rememberSponsorEffectClock
import com.movtery.zalithlauncher.ui.theme.cardColor
import com.movtery.zalithlauncher.ui.theme.onCardColor
import com.movtery.zalithlauncher.upgrade.GithubContentApi
import com.movtery.zalithlauncher.utils.logging.Logger
import com.movtery.zalithlauncher.utils.network.safeBodyAsJson
import com.movtery.zalithlauncher.utils.network.withRetry
import com.movtery.zalithlauncher.utils.string.decodeBase64
import io.ktor.client.request.get
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.util.concurrent.TimeUnit

private const val TAG = "SponsorsVM"

private const val SPONSORS_FILE = "monthly_sponsors.json"
private const val SPONSORS_API_URL =
    "https://api.github.com/repos/ZalithLauncher/Zalith-Info/contents/$SPONSORS_FILE"

private val CACHE_TTL = TimeUnit.DAYS.toMillis(1L)

sealed interface DataOperation {
    data object Loading : DataOperation
    data class Result(val data: MonthlySponsors) : DataOperation
    data class NoSponsors(val data: MonthlySponsors) : DataOperation
    data object Empty : DataOperation
}

private fun toDataOperation(data: MonthlySponsors?): DataOperation = when {
    data == null -> DataOperation.Empty
    data.sponsors.isEmpty() -> DataOperation.NoSponsors(data)
    else -> DataOperation.Result(data)
}

private fun DataOperation.dataOrNull(): MonthlySponsors? = when (this) {
    is DataOperation.Result -> data
    is DataOperation.NoSponsors -> data
    else -> null
}

sealed interface SponsorsOperation {
    data object None : SponsorsOperation
    data object Show : SponsorsOperation
    data object LastMonth : SponsorsOperation
}

@Serializable
private data class SponsorsCache(
    @SerialName("fetchTime")
    val fetchTime: Long,
    @SerialName("data")
    val data: MonthlySponsors
)

class SponsorsViewModel : ViewModel() {
    private val _data = MutableStateFlow<DataOperation>(DataOperation.Loading)
    val data = _data.asStateFlow()

    private val _ui = MutableStateFlow<SponsorsOperation>(SponsorsOperation.None)
    val ui = _ui.asStateFlow()

    private val mutex = Mutex()
    private var cache: MonthlySponsors? = null
    private var cacheTime = 0L

    fun loadOnStart(showLastMonth: Boolean) {
        viewModelScope.launch(Dispatchers.Main) {
            _data.update { DataOperation.Loading }
            val newData = toDataOperation(ensureData())
            _data.update { newData }
            if (showLastMonth) checkLastMonthReport(newData)
        }
    }

    private var refreshJob: Job? = null

    fun refresh() {
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch(Dispatchers.Main) {
            _data.update { DataOperation.Loading }
            val newData = toDataOperation(refreshData())
            _data.update { newData }
            refreshJob = null
        }
    }

    fun openDialog() {
        _ui.update { SponsorsOperation.Show }
        if (_data.value is DataOperation.Empty) {
            refresh()
        }
    }

    fun closeDialog() {
        _ui.update { SponsorsOperation.None }
    }

    fun closeLastMonthDialog(settledMonth: String) {
        SponsorPrefs.lastReportMonth = settledMonth
        _ui.update { SponsorsOperation.None }
    }

    private fun checkLastMonthReport(operation: DataOperation) {
        val lastMonth = operation.dataOrNull()?.lastMonth ?: return
        if (lastMonth.month == SponsorPrefs.lastReportMonth) return

        if (lastMonth.list.isEmpty()) {
            SponsorPrefs.lastReportMonth = lastMonth.month
        } else {
            _ui.update { SponsorsOperation.LastMonth }
        }
    }

    private fun isFresh(): Boolean {
        return System.currentTimeMillis() - cacheTime < CACHE_TTL
    }

    private suspend fun ensureData(): MonthlySponsors? = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (cache == null) readCache()
            if (cache != null && isFresh()) return@withLock cache
            fetchAndCache() ?: cache
        }
    }

    private suspend fun refreshData(): MonthlySponsors? = withContext(Dispatchers.IO) {
        mutex.withLock {
            fetchAndCache() ?: cache
        }
    }

    private suspend fun fetchAndCache(): MonthlySponsors? {
        return fetchRemote()?.let { data ->
            cache = data
            cacheTime = System.currentTimeMillis()
            runCatching {
                writeCache(data)
            }.onFailure { e ->
                Logger.warning(TAG, "Failed to write sponsors cache!", e)
            }
            data
        }
    }

    private fun readCache() {
        val file = PathManager.FILE_SPONSORS_CACHE
        if (!file.isFile) return

        runCatching {
            GLOBAL_JSON.decodeFromString(SponsorsCache.serializer(), file.readText())
        }.onSuccess { cached ->
            cache = cached.data
            cacheTime = cached.fetchTime
        }.onFailure { e ->
            Logger.warning(TAG, "Failed to read sponsors cache!", e)
        }
    }

    private fun writeCache(data: MonthlySponsors) {
        PathManager.FILE_SPONSORS_CACHE.writeText(
            GLOBAL_JSON.encodeToString(
                SponsorsCache.serializer(),
                SponsorsCache(System.currentTimeMillis(), data)
            )
        )
    }

    private suspend fun fetchRemote(): MonthlySponsors? {
        return withContext(Dispatchers.IO) {
            runCatching {
                withRetry(logTag = "Sponsors", maxRetries = 2) {
                    val api = GLOBAL_CLIENT.get(SPONSORS_API_URL).safeBodyAsJson<GithubContentApi>()
                    val contentString = decodeBase64(api.content)
                    GLOBAL_JSON.decodeFromString(MonthlySponsors.serializer(), contentString)
                }
            }.getOrElse { e ->
                Logger.warning(TAG, "Failed to fetch monthly sponsors!", e)
                null
            }
        }
    }
}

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
