package com.cyj4215.libretvmobile.data.local

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class KeystoreSessionCipherTest {
    @Test
    fun keystoreCipher_encryptsAndDecryptsSessionCookie() {
        val cipher = AndroidKeystoreSessionCipher()
        val plainText = "ltv_session=abc.def"

        val encrypted = cipher.encrypt(plainText)

        assertNotEquals(plainText, encrypted)
        assertEquals(plainText, cipher.decrypt(encrypted))
        cipher.clearKey()
    }
}
