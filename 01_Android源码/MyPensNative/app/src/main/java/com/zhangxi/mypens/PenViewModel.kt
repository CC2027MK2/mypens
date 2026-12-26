package com.zhangxi.mypens

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.zhangxi.mypens.data.AgentHttpServer
import com.zhangxi.mypens.data.GoldNib
import com.zhangxi.mypens.data.Ink
import com.zhangxi.mypens.data.Pen
import com.zhangxi.mypens.data.PenChange
import com.zhangxi.mypens.data.PenRepository
import com.zhangxi.mypens.data.SyncManager
import com.zhangxi.mypens.data.SyncErrorKind
import com.zhangxi.mypens.data.SyncState
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class PenViewModel(app: Application) : AndroidViewModel(app) {

    private val repo = PenRepository.get(app)
    private val sync = SyncManager.get(app, repo)

    val pens: StateFlow<List<Pen>> = repo.pens
    val inks: StateFlow<List<Ink>> = repo.inks
    val nibs: StateFlow<List<GoldNib>> = repo.nibs
    val syncState: StateFlow<SyncState> = sync.state

    private val _toast = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val toast: SharedFlow<String> = _toast.asSharedFlow()

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    /** 点通知要求打开 Agent 面板 */
    private val _openAgent = MutableStateFlow(false)
    val openAgentRequest: StateFlow<Boolean> = _openAgent.asStateFlow()

    fun requestOpenAgent() {
        _openAgent.value = true
    }

    fun consumeOpenAgentRequest() {
        _openAgent.value = false
    }

    init {
        viewModelScope.launch {
            repo.ensureLoaded()
            startAutoLoop()
        }
    }

    /** 自动同步：开着 App 时每分钟和电脑对比一次 */
    private fun startAutoLoop() = viewModelScope.launch {
        while (isActive) {
            val st = syncState.value
            if (st.auto && st.serverUrl.isNotBlank() && !st.running) {
                sync.syncNow()
            }
            delay(60_000)
        }
    }

    /** 本地改动后稍等片刻再同步，与 Provider / 本机 HTTP 接口共用同一防抖 */
    private fun scheduleSync() {
        sync.scheduleSync()
    }

    // ---------------- 本机 Agent HTTP 接口设置 ----------------

    fun agentPort(): Int = AgentHttpServer.port(getApplication())

    fun agentEnabled(): Boolean = AgentHttpServer.enabled(getApplication())

    fun agentToken(): String = AgentHttpServer.token(getApplication())

    fun agentTokenCheck(): Boolean = AgentHttpServer.tokenCheck(getApplication())

    fun setAgentTokenCheck(on: Boolean) {
        AgentHttpServer.setTokenCheck(getApplication(), on)
    }

    fun setAgentEnabled(on: Boolean) {
        AgentHttpServer.setEnabled(getApplication(), on)
    }

    fun setAgentPort(raw: String): Boolean {
        val port = raw.trim().toIntOrNull() ?: return false
        if (port !in 1024..65535) return false
        AgentHttpServer.setPort(getApplication(), port)
        return true
    }

    fun resetAgentToken(): String = AgentHttpServer.resetToken(getApplication())

    fun syncNow() {
        viewModelScope.launch {
            val msg = sync.syncNow()
            _toast.emit(msg)
        }
    }

    fun setSyncServer(url: String, syncAfter: Boolean = true) {
        sync.setServer(url)
        if (syncAfter) syncNow()
    }

    fun setSyncAuto(enabled: Boolean) {
        sync.setAuto(enabled)
        if (enabled && syncState.value.serverUrl.isNotBlank()) syncNow()
    }

    /** 失败原因对应的排查建议 */
    fun syncAdvice(kind: SyncErrorKind): String = sync.advice(kind)

    /** 局域网自动发现电脑，成功后立即同步 */
    fun discoverServer() {
        viewModelScope.launch {
            val found = sync.autoDiscover()
            if (found == null) {
                _toast.emit("没有发现电脑，请确认电脑端服务已启动、蓝牙和同一 Wi-Fi 已开启")
            } else {
                _toast.emit("已发现 ${found.name}：${found.url}")
                _toast.emit(sync.syncNow())
            }
        }
    }

    /** 碰 NFC 标签：记录电脑设备 ID 并立即同步 */
    fun handleNfcSync(deviceIdFromTag: String?) {
        viewModelScope.launch {
            _toast.emit("正在通过标签连接电脑…")
            _toast.emit(sync.onNfcTag(deviceIdFromTag))
        }
    }

    /** 只用蓝牙广播发现（跨网段） */
    fun discoverViaBle() {
        viewModelScope.launch {
            _toast.emit("正在扫描电脑的蓝牙广播…")
            val msg = sync.discoverViaBle()
            _toast.emit(msg)
            if (msg.startsWith("已通过蓝牙找到电脑")) _toast.emit(sync.syncNow())
        }
    }

    /** 取电脑的设备 ID，准备写进 NFC 标签 */
    fun prepareTagWrite(onReady: (String?) -> Unit) {
        viewModelScope.launch {
            // 优先现问电脑，换电脑后标签才不会写错；问不到再用上次记住的
            val id = sync.fetchServerDeviceId()?.also { sync.setPairedDeviceId(it) }
                ?: sync.pairedDeviceId()
            onReady(id)
        }
    }

    fun photoFile(name: String) = repo.photoFile(name)

    fun showToast(message: String) {
        _toast.tryEmit(message)
    }

    fun save(pen: Pen, isNew: Boolean) = viewModelScope.launch {
        repo.upsert(pen)
        _toast.emit(if (isNew) "已添加" else "已保存")
        scheduleSync()
    }

    fun delete(id: String) = viewModelScope.launch {
        repo.delete(id)
        _toast.emit("已删除")
        scheduleSync()
    }

    // ---------------- 墨水收藏 ----------------

    fun saveInk(ink: Ink, isNew: Boolean) = viewModelScope.launch {
        repo.upsertInk(ink)
        _toast.emit(if (isNew) "已添加墨水" else "墨水已保存")
        scheduleSync()
    }

    fun deleteInk(id: String) = viewModelScope.launch {
        repo.deleteInk(id)
        _toast.emit("已删除墨水")
        scheduleSync()
    }

    // ---------------- 金尖档案 ----------------

    fun saveNib(nib: GoldNib, isNew: Boolean) = viewModelScope.launch {
        repo.upsertNib(nib)
        _toast.emit(if (isNew) "已录入金尖档案" else "金尖档案已保存")
        scheduleSync()
    }

    fun deleteNib(id: String) = viewModelScope.launch {
        repo.deleteNib(id)
        _toast.emit("已删除金尖档案")
        scheduleSync()
    }

    /** 清洗后未换墨水，上墨时间重置为今天 */
    fun cleanResetInkedDate(id: String) = viewModelScope.launch {
        repo.resetInkedDate(id)
        _toast.emit("上墨时间已重置为今天")
        scheduleSync()
    }

    /** 清洗后不上墨：标记为已落灰，并清空墨水与上墨时间 */
    fun cleanMarkIdle(id: String) = viewModelScope.launch {
        repo.markAsIdle(id)
        _toast.emit("已切换为已落灰")
        scheduleSync()
    }

    fun toggleFavorite(id: String) = viewModelScope.launch {
        repo.toggleFavorite(id)
        scheduleSync()
    }

    /** 上墨计数器：用完一管墨点一次 */
    fun addInkCount(id: String) = viewModelScope.launch {
        repo.addInkCount(id, 1)
        _toast.emit("已记一次上墨，上墨时间更新为今天")
        scheduleSync()
    }

    /** 清洗后更换墨水：直接更换墨水并把上墨时间更新为今天 */
    fun replaceInk(id: String, ink: Ink) = viewModelScope.launch {
        repo.replaceInk(id, ink)
        _toast.emit("已更换墨水，上墨时间更新为今天")
        scheduleSync()
    }

    /** 某条记录的变更历史（最新在前） */
    fun historyOf(id: String): List<PenChange> = repo.historyOf(id)

    /** 撤销最近一次字段变更 */
    fun undoLastChange(id: String) = viewModelScope.launch {
        val restored = repo.undoLastChange(id)
        _toast.emit(if (restored == null) "没有可撤销的修改" else "已撤销到上一版本")
        if (restored != null) scheduleSync()
    }

    /** 备注迁移：先扫出候选，由 UI 确认后再应用 */
    fun findNoteMigrations(): List<PenRepository.NoteMigration> = repo.findNoteMigrations()

    fun applyNoteMigration(items: List<PenRepository.NoteMigration>) = viewModelScope.launch {
        val n = repo.applyNoteMigration(items)
        _toast.emit(if (n > 0) "已迁移 $n 条备注" else "没有需要迁移的记录")
        if (n > 0) scheduleSync()
    }

    fun importPhoto(uri: Uri, onResult: (String?) -> Unit) = viewModelScope.launch {
        val name = runCatching { repo.importPhoto(uri) }.getOrNull()
        if (name == null) {
            _toast.emit("这张图片读不出来，换一张试试")
        } else {
            onResult(name)
        }
    }

    fun discardPhotos(names: List<String>) {
        if (names.isEmpty()) return
        viewModelScope.launch { names.forEach { repo.deletePhoto(it) } }
    }

    fun exportTo(uri: Uri) = viewModelScope.launch {
        _busy.value = true
        runCatching { repo.exportTo(uri) }
            .onSuccess { _toast.emit("已导出 $it 条记录") }
            .onFailure { _toast.emit("导出失败：${it.message}") }
        _busy.value = false
    }

    /** 导出 CSV：[pens] 已按当前筛选过滤 */
    fun exportCsv(uri: Uri, pens: List<Pen>) = viewModelScope.launch {
        _busy.value = true
        runCatching { repo.exportCsv(uri, pens) }
            .onSuccess { _toast.emit("已导出 CSV（$it 条）") }
            .onFailure { _toast.emit("导出失败：${it.message}") }
        _busy.value = false
    }

    fun importFrom(uri: Uri) = viewModelScope.launch {
        _busy.value = true
        runCatching { repo.importFrom(uri) }
            .onSuccess { _toast.emit(it) }
            .onFailure { _toast.emit("导入失败：${it.message}") }
        _busy.value = false
        if (syncState.value.auto && syncState.value.serverUrl.isNotBlank()) {
            sync.syncNow()
        }
    }
}
