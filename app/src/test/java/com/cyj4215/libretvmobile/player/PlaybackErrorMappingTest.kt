package com.cyj4215.libretvmobile.player

import androidx.media3.common.PlaybackException
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import java.io.IOException
import java.lang.reflect.Field
import org.junit.Assert.assertEquals
import org.junit.Test

class PlaybackErrorMappingTest {
    @Test
    fun http401_mapsToSession() {
        assertHttpStatusMapsTo(401, PlaybackErrorKind.SESSION)
    }

    @Test
    fun http403_mapsToHttp() {
        assertHttpStatusMapsTo(403, PlaybackErrorKind.HTTP)
    }

    @Test
    fun http404_mapsToHttp() {
        assertHttpStatusMapsTo(404, PlaybackErrorKind.HTTP)
    }

    @Test
    fun http401_nestedInCauseChain_mapsToSession() {
        val invalidResponse = invalidResponseCode(401)
        val playbackException = playbackException(
            cause = IOException("wrapped", invalidResponse),
        )

        assertEquals(PlaybackErrorKind.SESSION, playbackException.toPlaybackErrorKind(PlaybackMode.VOD))
    }

    @Test
    fun networkError_mapsToNetwork() {
        val playbackException = playbackException(
            cause = IOException("connection failed"),
            errorCode = PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
        )

        assertEquals(PlaybackErrorKind.NETWORK, playbackException.toPlaybackErrorKind(PlaybackMode.VOD))
    }

    @Test
    fun decoderError_mapsToCodec() {
        val playbackException = playbackException(
            cause = null,
            errorCode = PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
        )

        assertEquals(PlaybackErrorKind.CODEC, playbackException.toPlaybackErrorKind(PlaybackMode.VOD))
    }

    @Test
    fun sessionError_usesReloginMessage() {
        assertEquals("登录已过期，请重新登录", playbackErrorMessage(PlaybackErrorKind.SESSION))
    }

    private fun assertHttpStatusMapsTo(responseCode: Int, expectedKind: PlaybackErrorKind) {
        val playbackException = playbackException(
            cause = invalidResponseCode(responseCode),
            errorCode = PlaybackException.ERROR_CODE_UNSPECIFIED,
        )

        assertEquals(expectedKind, playbackException.toPlaybackErrorKind(PlaybackMode.VOD))
    }

    private fun playbackException(
        cause: IOException?,
        errorCode: Int = PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
    ): PlaybackException {
        // Media3's public constructor calls Android's SystemClock, which is not available in JVM tests.
        val exception = allocateInstance(PlaybackException::class.java) as PlaybackException
        putInt(
            exception,
            PlaybackException::class.java.getField("errorCode"),
            errorCode,
        )
        putObject(
            exception,
            Throwable::class.java.getDeclaredField("cause"),
            cause,
        )
        return exception
    }

    private fun invalidResponseCode(responseCode: Int): HttpDataSource.InvalidResponseCodeException =
        HttpDataSource.InvalidResponseCodeException(
            responseCode,
            "response message",
            null,
            emptyMap(),
            allocateInstance(DataSpec::class.java) as DataSpec,
            ByteArray(0),
        )

    private companion object {
        val unsafeClass: Class<*> = Class.forName("sun.misc.Unsafe")
        val unsafe: Any = unsafeClass
            .getDeclaredField("theUnsafe")
            .apply { isAccessible = true }
            .get(null)!!

        fun allocateInstance(type: Class<*>): Any =
            unsafeClass.getMethod("allocateInstance", Class::class.java).invoke(unsafe, type) as Any

        fun putInt(target: Any, field: Field, value: Int) {
            val offset = unsafeClass.getMethod("objectFieldOffset", Field::class.java)
                .invoke(unsafe, field) as Long
            unsafeClass.getMethod("putInt", Any::class.java, Long::class.javaPrimitiveType, Int::class.javaPrimitiveType)
                .invoke(unsafe, target, offset, value)
        }

        fun putObject(target: Any, field: Field, value: Any?) {
            val offset = unsafeClass.getMethod("objectFieldOffset", Field::class.java)
                .invoke(unsafe, field) as Long
            unsafeClass.getMethod("putObject", Any::class.java, Long::class.javaPrimitiveType, Any::class.java)
                .invoke(unsafe, target, offset, value)
        }
    }
}
