package ru.shadechat.roseschedule

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SharedHomeworkAddressTest {
    @Test fun allowsAbsoluteHttpsAddressWithOptionalPathAndPort() {
        assertEquals("https://class.example/rose", sharedHomeworkAddress("  HTTPS://class.example/rose "))
        assertEquals("https://class.example:8443/", sharedHomeworkAddress("https://class.example:8443/"))
    }

    @Test fun rejectsLocalSchemesMalformedAndCredentialBearingUrls() {
        listOf("", "class.example", "https:class.example", "https:///class.example",
            "http://class.example", "javascript:alert(1)", "https://class.example:\\@other.example",
            "https://user:password@class.example", "https://class.example/?invite=code",
            "https://class.example/#invite", "https://class.example:0", "https://class.example:99999",
            "https://class.example:", "https://class.example/" + "x".repeat(512)).forEach {
            assertNull(it, sharedHomeworkAddress(it))
        }
    }
}
