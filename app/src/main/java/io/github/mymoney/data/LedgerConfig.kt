package io.github.mymoney.data

import android.content.Context
import androidx.room.withTransaction
import com.example.billkit.BillType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 一级分类 + 它下面的二级分类（二级可为空）+ 可选自定义图标与配色 */
data class CategoryGroup(
    val name: String,
    val subs: List<String> = emptyList(),
    val iconKey: String? = null,
    val colorHex: String? = null,
)

/**
 * 用户自己的「分类 / 账户」清单 —— 也是导出给 iCost 时使用的名字。
 *
 * 设计是**清单优先**：先把要用的分类（支持二级）、账户列好（抄 iCost 里已有的名字），
 * 识别时拿结果去匹配这份清单，命中就自动选中，没命中让用户在确认页点一下。
 */
object LedgerConfig {

    private const val PREFS = "ledger_config"
    private const val KEY_EXPENSE = "expense_groups"
    private const val KEY_INCOME = "income_groups"
    private const val KEY_ACCOUNTS = "accounts"
    private const val KEY_OLD_EXPENSE = "expense_categories"
    private const val KEY_OLD_INCOME = "income_categories"
    private const val KEY_NOTE_TEMPLATE = "note_template"

    val DEFAULT_EXPENSE = listOf(
        CategoryGroup("餐饮", listOf("三餐", "早餐", "午餐", "晚餐", "夜宵", "外卖", "零食", "买菜水果")),
        CategoryGroup("咖啡茶饮", listOf("咖啡", "奶茶", "饮品", "酒水")),
        CategoryGroup("交通", listOf("公交地铁", "打车", "高铁火车", "加油停车", "保养洗车")),
        CategoryGroup("购物", listOf("日用品", "超市", "网购", "快递", "家居")),
        CategoryGroup("服饰", listOf("衣服", "鞋帽", "箱包配饰")),
        CategoryGroup("美妆护肤", listOf("护肤", "彩妆", "理发美容")),
        CategoryGroup("数码", listOf("手机", "电脑", "配件", "软件应用")),
        CategoryGroup("居住", listOf("房租", "房贷", "水电燃气", "物业", "宽带")),
        CategoryGroup("娱乐", listOf("电影", "游戏", "会员订阅", "聚会")),
        CategoryGroup("运动健身", listOf("健身房", "运动装备", "球类游泳")),
        CategoryGroup("医疗", listOf("门诊", "药品", "体检", "齿科")),
        CategoryGroup("学习", listOf("课程", "书籍", "考试培训")),
        CategoryGroup("通讯", listOf("话费", "流量")),
        CategoryGroup("旅行", listOf("机票", "酒店", "门票")),
        CategoryGroup("人情", listOf("红包", "礼物", "请客")),
        CategoryGroup("宠物", listOf("粮食", "用品", "医疗")),
        CategoryGroup("育儿", listOf("奶粉", "尿布", "玩具", "早教")),
        CategoryGroup("其他", listOf("公益", "罚款", "手续费")),
    )

    val DEFAULT_INCOME = listOf(
        CategoryGroup("工资", listOf("基本工资", "绩效", "补贴")),
        CategoryGroup("奖金", listOf("年终奖", "提成")),
        CategoryGroup("兼职副业", listOf("外快", "稿费", "接单")),
        CategoryGroup("理财收益", listOf("利息", "基金", "股票", "分红")),
        CategoryGroup("红包", listOf("微信红包", "礼金")),
        CategoryGroup("报销", listOf("差旅报销", "医疗报销")),
        CategoryGroup("退款", listOf("退货退款", "返现")),
        CategoryGroup("其他"),
    )

    /** 新安装只播一个无品牌兜底账户；品牌账户由用户从常用预设自行添加。 */
    val DEFAULT_ACCOUNTS = listOf("钱包")

    /** 备注模板可用的占位符 */
    val NOTE_TOKENS get() = NoteTemplate.TOKENS

    private var prefs: android.content.SharedPreferences? = null
    private var appContext: Context? = null
    @Volatile private var styleCache: Map<String, Pair<String?, String?>> = emptyMap()

    fun init(context: Context) {
        if (prefs == null) {
            appContext = context.applicationContext
            prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            migrateOldFlatLists()
            refreshStyleCache()
        }
    }

    private fun p(): android.content.SharedPreferences = prefs ?: error("LedgerConfig.init 未调用")

    private fun refreshStyleCache() {
        val currentPrefs = prefs ?: return
        val map = LinkedHashMap<String, Pair<String?, String?>>()
        val exp = LedgerListCodec.readGroups(runCatching { currentPrefs.getString(KEY_EXPENSE, null) }.getOrNull(), DEFAULT_EXPENSE)
        val inc = LedgerListCodec.readGroups(runCatching { currentPrefs.getString(KEY_INCOME, null) }.getOrNull(), DEFAULT_INCOME)
        (inc + exp).forEach { g ->
            if (g.iconKey != null || g.colorHex != null) {
                map[g.name] = g.iconKey to g.colorHex
            }
        }
        styleCache = map
    }

    fun customIconKey(category: String?): String? {
        if (category.isNullOrBlank()) return null
        return styleCache[category]?.first
    }

    fun customColorHex(category: String?): String? {
        if (category.isNullOrBlank()) return null
        return styleCache[category]?.second
    }

    // ---------- 分类 ----------

    val expenseGroups: List<CategoryGroup>
        get() = readGroups(KEY_EXPENSE, DEFAULT_EXPENSE)

    val incomeGroups: List<CategoryGroup>
        get() = readGroups(KEY_INCOME, DEFAULT_INCOME)

    fun groupsFor(type: BillType): List<CategoryGroup> = when (type) {
        BillType.INCOME -> incomeGroups
        else -> expenseGroups
    }

    fun addGroup(type: BillType, name: String, iconKey: String? = null, colorHex: String? = null) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        val existing = groupsFor(type)
        if (existing.any { it.name == trimmed }) return
        val cleanIcon = iconKey?.trim()?.takeIf { it.isNotEmpty() }
        val cleanColor = colorHex?.trim()?.takeIf { it.isNotEmpty() }
        writeGroups(type, existing + CategoryGroup(trimmed, emptyList(), cleanIcon, cleanColor))
    }

    fun updateGroupStyle(type: BillType, name: String, iconKey: String?, colorHex: String?) {
        val cleanIcon = iconKey?.trim()?.takeIf { it.isNotEmpty() }
        val cleanColor = colorHex?.trim()?.takeIf { it.isNotEmpty() }
        writeGroups(type, groupsFor(type).map {
            if (it.name == name) it.copy(iconKey = cleanIcon, colorHex = cleanColor) else it
        })
    }

    fun mergePresetGroups(type: BillType, presets: List<CategoryGroup>) {
        val current = groupsFor(type).toMutableList()
        val indexByName = current.mapIndexed { i, g -> g.name to i }.toMap().toMutableMap()
        presets.forEach { preset ->
            val trimmed = preset.name.trim()
            if (trimmed.isEmpty()) return@forEach
            val existingIdx = indexByName[trimmed]
            if (existingIdx == null) {
                indexByName[trimmed] = current.size
                current += preset.copy(name = trimmed, subs = preset.subs.map(String::trim).filter(String::isNotEmpty).distinct())
            } else {
                val existing = current[existingIdx]
                val mergedSubs = (existing.subs + preset.subs.map(String::trim).filter(String::isNotEmpty)).distinct()
                current[existingIdx] = existing.copy(subs = mergedSubs)
            }
        }
        writeGroups(type, current)
    }

    suspend fun countBillsForCategory(context: Context, type: BillType, category: String): Int = withContext(Dispatchers.IO) {
        val types = if (type == BillType.INCOME) listOf("INCOME") else listOf("EXPENSE", "REFUND")
        AppDb.get(context).bills().countByCategory(category, types)
    }

    suspend fun countBillsForSubCategory(context: Context, type: BillType, category: String, subCategory: String): Int = withContext(Dispatchers.IO) {
        val types = if (type == BillType.INCOME) listOf("INCOME") else listOf("EXPENSE", "REFUND")
        AppDb.get(context).bills().countBySubCategory(category, subCategory, types)
    }

    suspend fun renameGroup(
        context: Context,
        type: BillType,
        oldName: String,
        newName: String,
        iconKey: String?,
        colorHex: String?,
    ): Int = withContext(Dispatchers.IO) {
        val trimmed = newName.trim()
        require(trimmed.isNotEmpty()) { "请输入分类名称" }
        val current = groupsFor(type)
        require(current.any { it.name == oldName }) { "原分类不存在" }
        if (trimmed != oldName) {
            require(current.none { it.name == trimmed }) { "已存在同名分类「$trimmed」" }
        }
        val cleanIcon = iconKey?.trim()?.takeIf { it.isNotEmpty() }
        val cleanColor = colorHex?.trim()?.takeIf { it.isNotEmpty() }
        val updatedBills: List<BillEntity>
        val renamedCount: Int
        if (trimmed != oldName) {
            val app = context.applicationContext
            val db = AppDb.get(app)
            val types = if (type == BillType.INCOME) listOf("INCOME") else listOf("EXPENSE", "REFUND")
            val now = System.currentTimeMillis()
            val affectedIds = db.withTransaction {
                val ids = db.bills().idsByCategory(oldName, types)
                db.bills().renameCategory(oldName, trimmed, types, now)
                db.recognitions().renameCategory(oldName, trimmed, types, now)
                ids
            }
            updatedBills = affectedIds.mapNotNull { db.bills().byId(it) }
            renamedCount = updatedBills.size
            runCatching { LocalRuleStore.renameCategory(type, oldName, trimmed) }
            updatedBills.forEach { bill ->
                if (bill.syncId.isNotBlank()) {
                    runCatching { io.github.mymoney.data.ledgersync.LedgerSyncRepository.enqueueBill(app, bill, deleted = false) }
                }
            }
            if (updatedBills.isNotEmpty()) {
                runCatching { io.github.mymoney.data.ledgersync.RealtimeSyncTrigger.notifyChanged(app) }
            }
        } else {
            renamedCount = 0
        }
        writeGroups(type, current.map {
            if (it.name == oldName) it.copy(name = trimmed, iconKey = cleanIcon, colorHex = cleanColor) else it
        })
        renamedCount
    }

    suspend fun renameSubCategory(
        context: Context,
        type: BillType,
        groupName: String,
        oldSub: String,
        newSub: String,
    ): Int = withContext(Dispatchers.IO) {
        val trimmed = newSub.trim()
        require(trimmed.isNotEmpty()) { "请输入二级分类名称" }
        val current = groupsFor(type)
        val group = current.firstOrNull { it.name == groupName } ?: error("所属分类不存在")
        require(oldSub in group.subs) { "原二级分类不存在" }
        if (trimmed != oldSub) {
            require(trimmed !in group.subs) { "已存在同名二级分类「$trimmed」" }
        }
        val renamedCount: Int
        if (trimmed != oldSub) {
            val app = context.applicationContext
            val db = AppDb.get(app)
            val types = if (type == BillType.INCOME) listOf("INCOME") else listOf("EXPENSE", "REFUND")
            val now = System.currentTimeMillis()
            val affectedIds = db.withTransaction {
                val ids = db.bills().idsBySubCategory(groupName, oldSub, types)
                db.bills().renameSubCategory(groupName, oldSub, trimmed, types, now)
                db.recognitions().renameSubCategory(groupName, oldSub, trimmed, types, now)
                ids
            }
            val updatedBills = affectedIds.mapNotNull { db.bills().byId(it) }
            renamedCount = updatedBills.size
            runCatching { LocalRuleStore.renameSubCategory(type, groupName, oldSub, trimmed) }
            updatedBills.forEach { bill ->
                if (bill.syncId.isNotBlank()) {
                    runCatching { io.github.mymoney.data.ledgersync.LedgerSyncRepository.enqueueBill(app, bill, deleted = false) }
                }
            }
            if (updatedBills.isNotEmpty()) {
                runCatching { io.github.mymoney.data.ledgersync.RealtimeSyncTrigger.notifyChanged(app) }
            }
        } else {
            renamedCount = 0
        }
        writeGroups(type, current.map {
            if (it.name != groupName) it
            else it.copy(subs = it.subs.map { s -> if (s == oldSub) trimmed else s }.distinct())
        })
        renamedCount
    }

    fun removeGroup(type: BillType, name: String) =
        writeGroups(type, groupsFor(type).filterNot { it.name == name })

    fun addSubCategory(type: BillType, group: String, sub: String) {
        val trimmed = sub.trim()
        if (trimmed.isEmpty()) return
        writeGroups(type, groupsFor(type).map {
            if (it.name == group) it.copy(subs = (it.subs + trimmed).distinct()) else it
        })
    }

    /** Explicit user action; reading old custom lists never appends categories. */
    fun addMealSubCategories() {
        val food = expenseGroups.firstOrNull { it.name == "餐饮" }
        if (food == null) addGroup(BillType.EXPENSE, "餐饮")
        MealRules.names.forEach { addSubCategory(BillType.EXPENSE, "餐饮", it) }
    }

    fun removeSubCategory(type: BillType, group: String, sub: String) {
        writeGroups(type, groupsFor(type).map {
            if (it.name == group) it.copy(subs = it.subs.filterNot { s -> s == sub }) else it
        })
    }

    // ---------- 排序（顺序就是列表本身的顺序，确认卡、备份都按它） ----------

    fun moveGroup(type: BillType, from: Int, to: Int) = writeGroups(type, Reorder.move(groupsFor(type), from, to))

    fun reorderGroups(type: BillType, orderedNames: List<String>) {
        val current = groupsFor(type)
        require(orderedNames.toSet() == current.map { it.name }.toSet()) { "分类清单不一致" }
        val byName = current.associateBy { it.name }
        writeGroups(type, orderedNames.map { byName.getValue(it) })
    }

    fun moveSub(type: BillType, group: String, from: Int, to: Int) =
        writeGroups(type, groupsFor(type).map { if (it.name == group) it.copy(subs = Reorder.move(it.subs, from, to)) else it })

    fun reorderSubs(type: BillType, group: String, orderedSubs: List<String>) {
        writeGroups(type, groupsFor(type).map {
            if (it.name != group) it
            else {
                require(orderedSubs.toSet() == it.subs.toSet()) { "二级分类清单不一致" }
                it.copy(subs = orderedSubs)
            }
        })
    }

    fun moveAccount(from: Int, to: Int) {
        val ids = AssetStore.accounts.value.filterNot { it.archived }.map { it.id }
        AssetStore.moveAmongActive(ids, from, to)
    }

    fun reorderAccounts(orderedIds: List<String>) = AssetStore.reorderActive(orderedIds)

    fun subsOf(type: BillType, group: String?): List<String> =
        groupsFor(type).firstOrNull { it.name == group }?.subs.orEmpty()

    // ---------- 账户 ----------

    internal val legacyAccounts: List<String>
        get() = readStrings(KEY_ACCOUNTS, DEFAULT_ACCOUNTS)

    val accounts: List<String>
        get() = AssetStore.candidateNames() ?: legacyAccounts

    fun addAccount(name: String) = AssetStore.changeCandidates(accounts + name.trim())

    fun removeAccount(name: String) =
        AssetStore.changeCandidates(accounts.filterNot { it == name })

    // ---------- 备注模板 ----------

    /** 导出/记账时"备注"列写什么，例如 `{商户}` 或 `{商户}·{支付方式}` */
    var noteTemplate: String
        get() = p().getString(KEY_NOTE_TEMPLATE, "{商户}") ?: "{商户}"
        set(value) = p().edit().putString(KEY_NOTE_TEMPLATE, value.trim()).apply()

    /** Optional JSON8 configuration; missing old backup fields do not reset it. */
    val noteFillPolicy: String? get() = p().getString("note_fill_policy", null)
    fun saveNoteFillPolicy(text: String) {
        NoteFillCodec.decode(text)
        val old = noteFillPolicy
        if (!p().edit().putString("note_fill_policy", text).commit()) {
            // commit updates SharedPreferences memory even if disk write fails; restore both views.
            p().edit().apply { if (old == null) remove("note_fill_policy") else putString("note_fill_policy", old) }.commit()
            error("备注规则保存失败，原设置已保留")
        }
    }

    // ---------- 备份恢复 ----------

    /** 远端同步写入分类树：静默写盘并刷新图标颜色缓存，不反触发 notifyMetaChanged 避免回环。 */
    fun applyFromSync(expense: List<CategoryGroup>?, income: List<CategoryGroup>?) {
        val editor = p().edit()
        var changed = false
        expense?.let {
            editor.putString(KEY_EXPENSE, LedgerListCodec.encodeGroups(it))
            changed = true
        }
        income?.let {
            editor.putString(KEY_INCOME, LedgerListCodec.encodeGroups(it))
            changed = true
        }
        if (changed) {
            editor.commit()
            refreshStyleCache()
        }
    }

    /** null 表示备份缺失该项；显式空列表表示用户保存的空清单。 */
    fun restore(
        expense: List<CategoryGroup>?,
        income: List<CategoryGroup>?,
        accounts: List<String>?,
        noteTemplate: String?,
    ) {
        expense?.let { writeGroups(BillType.EXPENSE, it) }
        income?.let { writeGroups(BillType.INCOME, it) }
        accounts?.let { AssetStore.changeCandidates(it, restoreArchived = true) }
        noteTemplate?.let { this.noteTemplate = it }
    }

    // ---------- 重置 ----------

    /** 分类页只恢复分类，保留账户清单、余额流水和其他偏好。 */
    fun resetCategoriesToDefault() {
        p().edit()
            .remove(KEY_EXPENSE).remove(KEY_INCOME)
            .remove(KEY_OLD_EXPENSE).remove(KEY_OLD_INCOME)
            .apply()
        refreshStyleCache()
        notifyMetaChanged()
    }

    /** 恢复账户候选只归档多余账户、恢复默认候选；不删除余额与流水。 */
    fun resetAccountsToDefault() {
        AssetStore.changeCandidates(DEFAULT_ACCOUNTS, restoreArchived = true)
        p().edit().remove(KEY_ACCOUNTS).apply()
    }

    /** 确认卡的既有完整清单恢复入口，保留原范围。 */
    fun resetToDefault() {
        resetAccountsToDefault()
        resetCategoriesToDefault()
    }

    // ---------- 内部 ----------

    private fun readGroups(key: String, fallback: List<CategoryGroup>): List<CategoryGroup> =
        LedgerListCodec.readGroups(runCatching { p().getString(key, null) }.getOrNull(), fallback)

    private fun writeGroups(type: BillType, groups: List<CategoryGroup>) {
        val key = if (type == BillType.INCOME) KEY_INCOME else KEY_EXPENSE
        p().edit().putString(key, LedgerListCodec.encodeGroups(groups)).apply()
        refreshStyleCache()
        notifyMetaChanged()
    }

    /** 分类树变更实时同步：归类为一个 meta:config 条目，短时间多次修改会原地合并。 */
    private fun notifyMetaChanged() {
        appContext?.let {
            runCatching { io.github.mymoney.data.ledgersync.RealtimeSyncTrigger.notifyMetaChanged(it) }
        }
    }

    private fun readStrings(key: String, fallback: List<String>): List<String> =
        LedgerListCodec.readStrings(runCatching { p().getString(key, null) }.getOrNull(), fallback)

    private fun writeStrings(key: String, list: List<String>) {
        p().edit().putString(key, LedgerListCodec.encodeStrings(list)).apply()
    }

    /** 兼容上一版的扁平分类存储（v0.2 的 expense_categories） */
    private fun migrateOldFlatLists() {
        val prefs = p()
        if (prefs.contains(KEY_OLD_EXPENSE)) {
            val old = readStrings(KEY_OLD_EXPENSE, DEFAULT_EXPENSE.map { it.name })
            if (!prefs.contains(KEY_EXPENSE)) {
                writeGroups(BillType.EXPENSE, old.map { CategoryGroup(it) })
            }
            prefs.edit().remove(KEY_OLD_EXPENSE).apply()
        }
        if (prefs.contains(KEY_OLD_INCOME)) {
            val old = readStrings(KEY_OLD_INCOME, DEFAULT_INCOME.map { it.name })
            if (!prefs.contains(KEY_INCOME)) {
                writeGroups(BillType.INCOME, old.map { CategoryGroup(it) })
            }
            prefs.edit().remove(KEY_OLD_INCOME).apply()
        }
    }
}
