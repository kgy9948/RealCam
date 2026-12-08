package dev.procam

import dev.procam.remote.RemoteProto
import dev.procam.ui.viewToFrame
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.net.InetAddress

/** RealConnect wire format, pairing proof, local-address filter, QR link, lockout and tap mapping. */
class RemoteProtoTest {
    @Test fun framesRoundTrip() {
        val bo = ByteArrayOutputStream()
        val out = DataOutputStream(bo)
        RemoteProto.write(out, RemoteProto.T_STATE, """{"mode":"PHOTO"}""")
        RemoteProto.write(out, RemoteProto.T_JPEG, ByteArray(70_000) { it.toByte() })
        RemoteProto.write(out, RemoteProto.T_PING, ByteArray(0))
        val inp = DataInputStream(ByteArrayInputStream(bo.toByteArray()))
        val a = RemoteProto.read(inp)
        assertEquals(RemoteProto.T_STATE, a.type)
        assertEquals("""{"mode":"PHOTO"}""", a.text)
        val b = RemoteProto.read(inp)
        assertEquals(RemoteProto.T_JPEG, b.type)
        assertEquals(70_000, b.payload.size)
        assertEquals(69_999.toByte(), b.payload[69_999])
        assertEquals(0, RemoteProto.read(inp).payload.size)
    }

    @Test fun oversizeFrameRejected() {
        val bo = ByteArrayOutputStream()
        DataOutputStream(bo).apply { writeByte(RemoteProto.T_JPEG); writeInt(RemoteProto.MAX_FRAME + 1) }
        try { RemoteProto.read(DataInputStream(ByteArrayInputStream(bo.toByteArray()))); fail() } catch (_: IOException) {}
        val neg = ByteArrayOutputStream()
        DataOutputStream(neg).apply { writeByte(1); writeInt(-5) }
        try { RemoteProto.read(DataInputStream(ByteArrayInputStream(neg.toByteArray()))); fail() } catch (_: IOException) {}
    }

    @Test fun proofsBindCodeRoleAndNonces() {
        val cn = RemoteProto.nonce(); val vn = RemoteProto.nonce()
        assertEquals(32, cn.length)
        assertNotEquals(cn, vn)
        val p = RemoteProto.proof("1234", "v", cn, vn)
        assertEquals(64, p.length)
        assertTrue(RemoteProto.same(p, RemoteProto.proof("1234", "v", cn, vn)))
        assertFalse(RemoteProto.same(p, RemoteProto.proof("1235", "v", cn, vn)))   // wrong code
        assertFalse(RemoteProto.same(p, RemoteProto.proof("1234", "c", cn, vn)))   // camera's proof is not the viewer's
        assertFalse(RemoteProto.same(p, RemoteProto.proof("1234", "v", vn, cn)))   // nonces swapped
        assertFalse(RemoteProto.same(p, p.dropLast(1)))
    }

    @Test fun codes() {
        repeat(200) { assertTrue(RemoteProto.validCode(RemoteProto.newCode())) }
        listOf("123", "12345", "12a4", "", "١٢٣٤").forEach { assertFalse(it, RemoteProto.validCode(it)) }
        assertTrue(RemoteProto.validCode("0007"))
    }

    @Test fun onlyLocalAddresses() {
        fun ip(s: String) = InetAddress.getByName(s)
        listOf("192.168.0.10", "10.1.2.3", "172.16.0.1", "172.31.255.254", "127.0.0.1", "169.254.10.1", "::1", "fe80::1", "fd12:3456::1", "::ffff:192.168.1.5")
            .forEach { assertTrue(it, RemoteProto.isLocal(ip(it))) }
        listOf("8.8.8.8", "172.32.0.1", "100.64.0.1", "1.1.1.1", "2001:4860:4860::8888", "::ffff:8.8.8.8")
            .forEach { assertFalse(it, RemoteProto.isLocal(ip(it))) }
    }

    @Test fun linkRoundTrip() {
        val l = RemoteProto.Link(listOf("192.168.0.10", "10.0.0.2"), 48620, "0429", "SM-S928N 카메라 & 1")
        val u = l.toUri()
        assertTrue(u.startsWith("realcam-rv://192.168.0.10,10.0.0.2:48620?"))
        assertEquals(l, RemoteProto.Link.parse(u))
        assertEquals(l, RemoteProto.Link.parse("  $u\n"))
    }

    @Test fun linkRejectsJunk() {
        listOf(
            "https://example.com",
            "realcam-rv://192.168.0.10?c=1234",            // no port
            "realcam-rv://192.168.0.10:0?c=1234",
            "realcam-rv://192.168.0.10:70000?c=1234",
            "realcam-rv://192.168.0.10:48620?c=12345",     // bad code
            "realcam-rv://192.168.0.10:48620",             // no code
            "realcam-rv://evil.example.com:48620?c=1234",  // host names are not followed
            "realcam-rv://999.1.1.1:48620?c=1234",
        ).forEach { assertNull(it, RemoteProto.Link.parse(it)) }
        // a QR text that is a remote link is recognised by the scanner chip
        val info = dev.procam.media.QrText.describe("realcam-rv://192.168.0.10:48620?c=1234&n=Cam")
        assertEquals(dev.procam.media.QrText.Kind.REMOTE, info.kind)
        assertNull(info.openUri)
    }

    @Test fun lockoutAfterFiveFailsForAMinute() {
        var t = 1_000L
        val l = RemoteProto.Lockout { t }
        repeat(4) { l.fail("a"); assertFalse(l.locked("a")) }
        l.fail("a")
        assertTrue(l.locked("a"))
        assertFalse(l.locked("b"))
        t += RemoteProto.LOCK_MS - 1
        assertTrue(l.locked("a"))
        t += 2
        assertFalse(l.locked("a"))
        // a right code clears the count
        repeat(4) { l.fail("c") }
        l.ok("c")
        l.fail("c")
        assertFalse(l.locked("c"))
    }

    @Test fun tapMapsBackToCameraFrame() {
        // not turned: same point
        assertEquals(0.2f to 0.7f, viewToFrame(0.2f, 0.7f, 0))
        // the frame's corners land where they are drawn for each turn (frame (0,0) = top-left of the phone's portrait frame)
        // turned 90° clockwise: frame top-left is drawn at top-right
        assertEquals(0f to 0f, viewToFrame(1f, 0f, 90))
        assertEquals(0f to 1f, viewToFrame(0f, 0f, 90))
        // 180°: top-left drawn at bottom-right
        assertEquals(0f to 0f, viewToFrame(1f, 1f, 180))
        // 270°: top-left drawn at bottom-left
        assertEquals(0f to 0f, viewToFrame(0f, 1f, 270))
        assertEquals(1f to 0f, viewToFrame(0f, 0f, 270))
    }
}
