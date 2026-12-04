package com.kos.zss.stats.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kos.zss.stats.api.ApiException
import com.kos.zss.stats.api.GameApi
import com.kos.zss.stats.api.StatsResponse
import com.kos.zss.stats.store.Settings
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class StatsViewModel : ViewModel() {
    sealed interface State { data object Idle : State; data object Loading : State; data object Loaded : State; data class Failed(val msg: String) : State }

    var stats by mutableStateOf<StatsResponse?>(null); private set
    var state by mutableStateOf<State>(State.Idle); private set
    var lastUpdate by mutableStateOf(0L); private set
    var serverTs by mutableStateOf(0.0); private set
    /** 微信式：后台刷新中（有旧数据时页面照常显示，仅显示轻量提示） */
    var refreshing by mutableStateOf(false); private set
    /** 网络状态：false 时显示感叹号，不清空已有数据、不显示整页错误 */
    var networkOK by mutableStateOf(true); private set
    /** 网络异常提示文案 */
    var networkError by mutableStateOf(""); private set
    private var refreshJob: Job? = null
    private var inflight: Job? = null

    fun refresh() {
        if (inflight?.isActive == true) return
        inflight = viewModelScope.launch {
            // 只有在从未成功加载过时才显示整页 Loading；有旧数据时只标记 refreshing
            if (stats == null) { state = State.Loading }
            else { refreshing = true }
            try {
                val s = GameApi.fetchStats()
                stats = s
                serverTs = s.ts
                lastUpdate = System.currentTimeMillis()
                state = State.Loaded
                networkOK = true
                networkError = ""
            } catch (e: Exception) {
                networkOK = false
                networkError = e.message ?: "连接失败"
                // 微信式：失败也不清空旧数据、不切整页 Failed；只有首次加载失败才显示错误页
                if (stats == null) state = State.Failed(networkError)
            } finally {
                refreshing = false
            }
        }
    }

    fun startAutoRefresh() {
        if (refreshJob?.isActive == true) return
        refreshJob = viewModelScope.launch {
            while (isActive) {
                refresh()
                delay(Settings.refreshInterval * 1000)
            }
        }
    }
    fun stopAutoRefresh() { refreshJob?.cancel(); refreshJob = null }
}
