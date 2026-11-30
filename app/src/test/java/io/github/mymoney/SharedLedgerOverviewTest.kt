package io.github.mymoney

import android.content.Context
import android.content.SharedPreferences
import io.github.mymoney.data.ledgersync.LedgerSyncApi
import io.github.mymoney.data.ledgersync.LedgerSyncSettings
import io.github.mymoney.data.rulesync.FamilyTransport
import java.io.ByteArrayInputStream
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SharedLedgerOverviewTest {
    private val server = "http://127.0.0.1:18080"

    private class FakeWire(
        val status: Int = 200,
        val result: String,
    ) : FamilyTransport {
        var method = ""
        var url = ""
        var headers: Map<String, String> = emptyMap()
        var payload = ""
        var closed = false

        override fun execute(
            method: String,
            url: String,
            headers: Map<String, String>,
            body: FamilyTransport.RequestBody?,
            connectTimeoutMs: Int,
            readTimeoutMs: Int,
        ): FamilyTransport.Response {
            this.method = method
            this.url = url
            this.headers = headers
            payload = (body as? FamilyTransport.RequestBody.Bytes)?.bytes?.toString(Charsets.UTF_8).orEmpty()
            return object : FamilyTransport.Response {
                override val status = this@FakeWire.status
                override val headers = emptyMap<String, List<String>>()
                override val contentLength = result.toByteArray().size.toLong()
                override fun bodyStream() = ByteArrayInputStream(result.toByteArray())
                override fun errorStream() = bodyStream()
                override fun close() { closed = true }
            }
        }
    }

    private class MemoryPrefs : SharedPreferences {
        private val data = LinkedHashMap<String, Any?>()
        override fun getAll(): MutableMap<String, *> = HashMap(data)
        override fun getString(key: String?, defValue: String?): String? = data[key] as? String ?: defValue
        override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? = defValues
        override fun getInt(key: String?, defValue: Int): Int = (data[key] as? Int) ?: defValue
        override fun getLong(key: String?, defValue: Long): Long = (data[key] as? Long) ?: defValue
        override fun getFloat(key: String?, defValue: Float): Float = (data[key] as? Float) ?: defValue
        override fun getBoolean(key: String?, defValue: Boolean): Boolean = (data[key] as? Boolean) ?: defValue
        override fun contains(key: String?): Boolean = data.containsKey(key)
        override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}
        override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}
        override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
            private val updates = LinkedHashMap<String, Any?>()
            private val removals = HashSet<String>()
            private var clearAll = false
            override fun putString(key: String?, value: String?): SharedPreferences.Editor = apply { if (key != null) updates[key] = value }
            override fun putStringSet(key: String?, values: MutableSet<String>?): SharedPreferences.Editor = this
            override fun putInt(key: String?, value: Int): SharedPreferences.Editor = apply { if (key != null) updates[key] = value }
            override fun putLong(key: String?, value: Long): SharedPreferences.Editor = apply { if (key != null) updates[key] = value }
            override fun putFloat(key: String?, value: Float): SharedPreferences.Editor = apply { if (key != null) updates[key] = value }
            override fun putBoolean(key: String?, value: Boolean): SharedPreferences.Editor = apply { if (key != null) updates[key] = value }
            override fun remove(key: String?): SharedPreferences.Editor = apply { if (key != null) removals.add(key) }
            override fun clear(): SharedPreferences.Editor = apply { clearAll = true }
            override fun commit(): Boolean {
                if (clearAll) data.clear()
                removals.forEach { data.remove(it) }
                updates.forEach { (k, v) -> if (v == null) data.remove(k) else data[k] = v }
                return true
            }
            override fun apply() { commit() }
        }
    }

    private fun fakeContext(): Context {
        val prefs = MemoryPrefs()
        return object : android.content.ContextWrapper(null) {
            override fun getSharedPreferences(name: String?, mode: Int): SharedPreferences = prefs
        }
    }

    @Test
    fun sharedOverviewParsesSourcesAndSharedPeers() {
        val tabletId = UUID.randomUUID().toString()
        val wire = FakeWire(
            result = """
                {
                  "protocolVersion": 1,
                  "spaceId": "space-1",
                  "sources": [
                    {
                      "deviceId": "$tabletId",
                      "deviceName": "小米平板8Pro",
                      "ledgerId": "$tabletId",
                      "serverRevision": 4,
                      "overlayItemCount": 2,
                      "lastSeenAt": "2026-11-29T12:00:00Z"
                    }
                  ],
                  "sharedPeers": [
                    {
                      "deviceId": "$tabletId",
                      "deviceName": "小米平板8Pro",
                      "lastSyncAt": "2026-11-29T12:05:00Z"
                    },
                    {
                      "deviceId": "",
                      "deviceName": "无效设备"
                    }
                  ]
                }
            """.trimIndent(),
        )
        val overview = LedgerSyncApi.sharedOverview(server, "tok", wire)
        assertEquals("GET", wire.method)
        assertTrue(wire.url.endsWith("/v1/ledger/shared/sources"))
        assertEquals(1, overview.sources.size)
        assertEquals("小米平板8Pro", overview.sources[0].deviceName)
        assertEquals(1, overview.sharedPeers.size)
        assertEquals(tabletId, overview.sharedPeers[0].deviceId)
        assertEquals("小米平板8Pro", overview.sharedPeers[0].deviceName)
        assertEquals("2026-11-29T12:05:00Z", overview.sharedPeers[0].lastSyncAt)
        assertTrue(wire.closed)
    }

    @Test
    fun leaveSharedLedgerPostsValidatedUuid() {
        val hostLedgerId = UUID.randomUUID().toString()
        val wire = FakeWire(result = """{"protocolVersion":1,"ok":true,"removed":true}""")
        LedgerSyncApi.leaveSharedLedger(server, "secret-token", hostLedgerId, wire)
        assertEquals("POST", wire.method)
        assertEquals("Bearer secret-token", wire.headers["Authorization"])
        assertTrue(wire.url.endsWith("/v1/ledger/shared/leave?ledgerId=$hostLedgerId"))
        assertEquals("{}", wire.payload)
        assertTrue(wire.closed)
        assertTrue(runCatching { LedgerSyncApi.leaveSharedLedger(server, "secret-token", "not-a-uuid", wire) }.isFailure)
    }

    @Test
    fun sharedPeerNamesPersistDeduplicateAndClearOnBindingChange() {
        val ctx = fakeContext()
        LedgerSyncSettings.setSharedPeerNames(ctx, listOf(" 小米平板8Pro ", "", "备用平板", "小米平板8Pro"))
        assertEquals(listOf("小米平板8Pro", "备用平板"), LedgerSyncSettings.sharedPeerNames(ctx))

        val hostId = UUID.randomUUID().toString()
        LedgerSyncSettings.setSharedBinding(ctx, hostId, "小米14")
        assertTrue(LedgerSyncSettings.sharedPeerNames(ctx).isEmpty())

        LedgerSyncSettings.setSharedPeerNames(ctx, listOf("新平板"))
        assertEquals(listOf("新平板"), LedgerSyncSettings.sharedPeerNames(ctx))
        LedgerSyncSettings.clearSharedBinding(ctx)
        assertTrue(LedgerSyncSettings.sharedPeerNames(ctx).isEmpty())
    }
}
