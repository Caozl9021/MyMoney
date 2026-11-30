package io.github.mymoney.data.ledgersync

import android.content.Context
import io.github.mymoney.data.MiniJson
import java.util.UUID

data class SharedLedgerBinding(
    val ledgerId: String,
    val ownerName: String,
)

/**
 * W2/W4 账本同步的本地配置：
 * - 单机/独立模式使用配对设备自身的 `deviceId`（回退本机随机 `ledgerId`）；
 * - 加入共享账本后，[sharedBinding] 将 [effectiveLedgerId] 指向同一家庭空间内的共享目标设备账本。
 */
object LedgerSyncSettings {
    private const val PREFS = "ledger_sync"
    private const val KEY_LEDGER_ID = "ledger_id"
    private const val KEY_SHARED_LEDGER_ID = "shared_ledger_id"
    private const val KEY_SHARED_LEDGER_NAME = "shared_ledger_name"
    private const val KEY_SHARED_PEER_NAMES = "shared_peer_names"

    /** 取得本机账本稳定 id；不存在则生成并持久化。 */
    fun ledgerId(context: Context): String {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val existing = p.getString(KEY_LEDGER_ID, "") ?: ""
        if (existing.isNotBlank()) return existing
        val generated = UUID.randomUUID().toString()
        p.edit().putString(KEY_LEDGER_ID, generated).apply()
        return generated
    }

    fun setLedgerId(context: Context, id: String) {
        if (id.isBlank()) return
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_LEDGER_ID, id)
            .apply()
    }

    fun sharedBinding(context: Context): SharedLedgerBinding? {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val id = p.getString(KEY_SHARED_LEDGER_ID, "")?.trim().orEmpty()
        if (id.isEmpty()) return null
        val name = p.getString(KEY_SHARED_LEDGER_NAME, "")?.trim().orEmpty().ifEmpty { "家庭设备" }
        return SharedLedgerBinding(ledgerId = id, ownerName = name)
    }

    fun setSharedBinding(context: Context, ledgerId: String, ownerName: String) {
        require(ledgerId.isNotBlank()) { "共享账本标识无效" }
        check(
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString(KEY_SHARED_LEDGER_ID, ledgerId.trim())
                .putString(KEY_SHARED_LEDGER_NAME, ownerName.trim().ifEmpty { "家庭设备" })
                .remove(KEY_SHARED_PEER_NAMES)
                .commit(),
        ) { "无法保存共享账本绑定" }
    }

    fun clearSharedBinding(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .remove(KEY_SHARED_LEDGER_ID)
            .remove(KEY_SHARED_LEDGER_NAME)
            .remove(KEY_SHARED_PEER_NAMES)
            .commit()
    }

    fun sharedPeerNames(context: Context): List<String> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_SHARED_PEER_NAMES, null) ?: return emptyList()
        val decoded = runCatching { MiniJson.decode(raw) as? List<*> }.getOrNull() ?: return emptyList()
        return decoded.mapNotNull { (it as? String)?.trim()?.takeIf(String::isNotEmpty) }.distinct()
    }

    fun setSharedPeerNames(context: Context, names: List<String>) {
        val cleaned = names.mapNotNull { it.trim().takeIf(String::isNotEmpty) }.distinct()
        val editor = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
        if (cleaned.isEmpty()) editor.remove(KEY_SHARED_PEER_NAMES)
        else editor.putString(KEY_SHARED_PEER_NAMES, MiniJson.encode(cleaned))
        editor.apply()
    }

    fun isSharedMode(context: Context): Boolean = sharedBinding(context) != null

    /**
     * 实时同步使用的账本 id：
     * 已绑定共享账本时用共享 target `ledgerId`，否则用云备份配对 `config.deviceId`，
     * 未配对或旧配置下回退到本机随机 ledgerId。
     */
    fun effectiveLedgerId(context: Context): String {
        sharedBinding(context)?.let { return it.ledgerId }
        val deviceId = io.github.mymoney.data.rulesync.RuleSyncSettings.load(context).deviceId
        return deviceId.takeIf { it.isNotBlank() } ?: ledgerId(context)
    }
}
