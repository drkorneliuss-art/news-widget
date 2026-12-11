package com.shamil.newswidget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ChannelInputTest {
    private fun n(s: String?) = ChannelInput.normalize(s)

    @Test fun plainAndAt() {
        assertEquals("proofzzz", n("proofzzz"))
        assertEquals("proofzzz", n("@proofzzz"))
        assertEquals("ASupersharij", n("  @ASupersharij  "))
    }

    @Test fun links() {
        assertEquals("proofzzz", n("https://t.me/proofzzz"))
        assertEquals("proofzzz", n("http://t.me/proofzzz/"))
        assertEquals("proofzzz", n("t.me/proofzzz"))
        assertEquals("proofzzz", n("https://t.me/s/proofzzz"))
        assertEquals("proofzzz", n("t.me/s/proofzzz"))
        assertEquals("proofzzz", n("https://t.me/proofzzz/59976"))
        assertEquals("proofzzz", n("https://t.me/s/proofzzz/59976"))
        assertEquals("proofzzz", n("https://t.me/proofzzz/59976?single"))
        assertEquals("proofzzz", n("https://t.me/s/proofzzz?before=36816"))
        assertEquals("proofzzz", n("https://www.t.me/proofzzz#x"))
        assertEquals("ASupersharij", n("HTTPS://T.ME/ASupersharij"))
        assertEquals("durov", n("https://telegram.me/durov"))
        assertEquals("durov", n("telegram.dog/durov"))
        assertEquals("durov", n("@t.me/durov"))
        assertEquals("durov", n("tg://resolve?domain=durov"))
        assertEquals("durov", n("tg://resolve?domain=durov&post=5"))
    }

    @Test fun rejected() {
        assertNull(n(null)); assertNull(n("")); assertNull(n("   "))
        assertNull(n("https://t.me/"))
        assertNull(n("https://t.me/s/"))
        assertNull(n("https://t.me/+AbCdEf123"))
        assertNull(n("https://t.me/joinchat/AbCdEf"))
        assertNull(n("abc"))              // слишком короткий
        assertNull(n("1channel"))         // начинается с цифры
        assertNull(n("bad name"))
        assertNull(n("name-with-dash"))
        assertNull(n("https://example.com/proofzzz"))
        assertNull(n("Злой проф"))
        assertNull(n("a".repeat(40)))
    }
}
