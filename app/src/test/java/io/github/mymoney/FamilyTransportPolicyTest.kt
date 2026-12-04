package io.github.mymoney

import io.github.mymoney.data.rulesync.FamilyTransport
import io.github.mymoney.data.rulesync.FamilyTransportException
import io.github.mymoney.data.rulesync.DirectHttpTransport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.File

/**
 * U3.3: destination/size restriction invariants at the transport boundary.
 *
 * These run on the JVM with the DirectHttpTransport (no device, no network): every
 * implementation must refuse userinfo/fragment in the URL and oversize request
 * bodies *before* any socket is opened, so a caller bug can't widen the blast radius.
 */
class FamilyTransportPolicyTest {

    private val transport = DirectHttpTransport()

    @Test
    fun directRejectsUserinfo() {
        val e = assertThrows(FamilyTransportException::class.java) {
            transport.execute("GET", "http://user:pass@10.0.0.1/x", emptyMap(), null, 1000, 1000)
        }
        assertEquals(true, e.message!!.contains("账号密码"))
    }

    @Test
    fun directRejectsFragment() {
        assertThrows(FamilyTransportException::class.java) {
            transport.execute("GET", "http://10.0.0.1/x#frag", emptyMap(), null, 1000, 1000)
        }
    }

    @Test
    fun directRejectsOversizeBody() {
        val big = ByteArray((FamilyTransport.MAX_REQUEST_BODY + 1).toInt())
        assertThrows(FamilyTransportException::class.java) {
            transport.execute("POST", "http://10.0.0.1/x", emptyMap(), FamilyTransport.RequestBody.Bytes(big), 1000, 1000)
        }
    }

    @Test
    fun directRejectsDisallowedPublicHttpHost() {
        // Public HTTP (not private/RFC1918, not the fixed tailnet exception) must fail
        // the shared endpoint policy even before dialing.
        assertThrows(io.github.mymoney.data.rulesync.RuleSyncApiException::class.java) {
            transport.execute("GET", "http://8.8.8.8/x", emptyMap(), null, 1000, 1000)
        }
    }

    @Test
    fun directRejectsTooLargeFileBody() {
        val f = File.createTempFile("huge", ".bin")
        try {
            // Sparse-extend beyond the 200 MiB file upload cap; the fixed-length guard fires on
            // body.length before any bytes are streamed.
            java.io.RandomAccessFile(f, "rw").use { it.setLength(FamilyTransport.MAX_FILE_BODY + 1) }
            assertThrows(FamilyTransportException::class.java) {
                transport.execute("PUT", "http://10.0.0.1/x", emptyMap(), FamilyTransport.RequestBody.FromFile(f), 1000, 1000)
            }
        } finally { f.delete() }
    }

    @Test
    fun directAllowsMultiMegabyteFileBodyWithinCap() {
        val server = java.net.ServerSocket(0)
        val port = server.localPort
        val accepted = Thread {
            server.accept().use { sock ->
                val reader = sock.getInputStream().bufferedReader()
                var line = reader.readLine()
                var len = 0
                while (!line.isNullOrEmpty()) {
                    if (line.startsWith("Content-Length:", ignoreCase = true)) {
                        len = line.substringAfter(':').trim().toInt()
                    }
                    line = reader.readLine()
                }
                val buf = ByteArray(len)
                var read = 0
                val inp = sock.getInputStream()
                while (read < len) {
                    val n = inp.read(buf, read, len - read)
                    if (n < 0) break
                    read += n
                }
                val resp = "HTTP/1.1 200 OK\r\nContent-Length: 2\r\nConnection: close\r\n\r\n{}"
                sock.getOutputStream().write(resp.toByteArray())
                sock.getOutputStream().flush()
            }
        }
        accepted.start()
        val f = File.createTempFile("backup2m", ".bin")
        try {
            java.io.RandomAccessFile(f, "rw").use { it.setLength(FamilyTransport.MAX_REQUEST_BODY + 512 * 1024) }
            val resp = transport.execute("PUT", "http://127.0.0.1:$port/v1/backups/x", emptyMap(), FamilyTransport.RequestBody.FromFile(f), 2000, 5000)
            try {
                assertEquals(200, resp.status)
            } finally {
                resp.close()
            }
        } finally {
            f.delete()
            server.close()
            accepted.join(2000)
        }
    }
}
