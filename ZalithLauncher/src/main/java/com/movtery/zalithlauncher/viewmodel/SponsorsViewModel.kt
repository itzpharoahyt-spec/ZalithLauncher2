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
import com.movtery.zalithlauncher.sponsor.MonthlySponsors
import com.movtery.zalithlauncher.sponsor.LastMonthSponsors
import com.movtery.zalithlauncher.sponsor.SponsorPrefs
package com.movtery.zalithlauncher.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.movtery.zalithlauncher.path.GLOBAL_CLIENT
import com.movtery.zalithlauncher.path.GLOBAL_JSON
import com.movtery.zalithlauncher.path.PathManager
import com.movtery.zalithlauncher.sponsor.MonthlySponsors
import com.movtery.zalithlauncher.sponsor.SponsorPrefs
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

fun toDataOperation(data: MonthlySponsors?): DataOperation = when {
    data == null -> DataOperation.Empty
    data.sponsors.isEmpty() -> DataOperation.NoSponsors(data)
    else -> DataOperation.Result(data)
}

fun DataOperation.dataOrNull(): MonthlySponsors? = when (this) {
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
