package com.clipsnap.app

import org.junit.Assert.assertThrows
import org.junit.Test

class NetscapeCookiesTest {
    @Test
    fun acceptsHeaderAndTabSeparatedCookieRows() {
        NetscapeCookies.validate(
            """
            # Netscape HTTP Cookie File
            .example.com	TRUE	/	TRUE	0	session	example-value
            """.trimIndent(),
        )
    }

    @Test
    fun acceptsHttpOnlyRows() {
        NetscapeCookies.validate(
            "#HttpOnly_.example.com\tTRUE\t/\tTRUE\t0\tsession\texample-value\n",
        )
    }

    @Test
    fun rejectsAFileWithoutCookieRows() {
        assertThrows(IllegalArgumentException::class.java) {
            NetscapeCookies.validate("# Netscape HTTP Cookie File\n\n")
        }
    }

    @Test
    fun rejectsMalformedCookieRows() {
        assertThrows(IllegalArgumentException::class.java) {
            NetscapeCookies.validate(".example.com TRUE / TRUE 0 session value\n")
        }
    }
}
