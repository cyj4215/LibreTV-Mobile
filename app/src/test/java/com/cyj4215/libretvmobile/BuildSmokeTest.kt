package com.cyj4215.libretvmobile

import org.junit.Assert.assertEquals
import org.junit.Test

class BuildSmokeTest {
    @Test
    fun buildConfiguration_hasExpectedApplicationContract() {
        assertEquals("com.cyj4215.libretvmobile", BuildConfig.APPLICATION_ID)
        assertEquals(26, BuildConfig.MIN_SDK_VERSION)
    }
}
