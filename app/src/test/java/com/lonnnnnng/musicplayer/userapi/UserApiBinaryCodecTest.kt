package com.lonnnnnng.musicplayer.userapi

import org.junit.Assert.*
import org.junit.Test
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.interfaces.RSAPublicKey
import java.util.Base64

class UserApiBinaryCodecTest {
    private fun hex(value: String) = UserApiBinaryCodec.decode(value, "hex")
    private fun encode(value: ByteArray) = UserApiBinaryCodec.encode(value, "hex")

    @Test
    fun binaryBase64RoundTripPreservesEveryByte() {
        val input = ByteArray(256) { it.toByte() }
        assertArrayEquals(input, UserApiBinaryCodec.decode(UserApiBinaryCodec.encode(input, "base64"), "base64"))
        assertEquals("AH+A/w==", UserApiBinaryCodec.encode(byteArrayOf(0, 127, -128, -1), "base64"))
    }

    @Test
    fun utf8SupportsChineseAndSupplementaryCharacters() {
        assertEquals("e4b8ade69687f09f9880", encode(UserApiBinaryCodec.decode("中文😀", "utf8")))
        assertEquals("中文😀", UserApiBinaryCodec.encode(hex("e4b8ade69687f09f9880"), "utf8"))
        assertEquals("900150983cd24fb0d6963f7d28e17f72", UserApiBinaryCodec.md5("abc"))
        assertEquals("a7bac2239fcdcb3a067903d8077c4a07", UserApiBinaryCodec.md5("中文"))
    }

    @Test
    fun hexAndUnknownEncodingFollowLxFallback() {
        assertArrayEquals(byteArrayOf(15), hex("f"))
        assertArrayEquals(byteArrayOf(1, 0), hex("1ggg"))
        assertArrayEquals(byteArrayOf(1, 15, -1, 0), hex(" 1+f-10x"))
        assertArrayEquals(byteArrayOf(0), hex("ＦＦ"))
        assertEquals("6162", encode(UserApiBinaryCodec.decode("ab", "HEX")))
        assertThrows(IllegalStateException::class.java) { UserApiBinaryCodec.decode("ab", "binary") }
    }

    @Test
    fun aesCbcMatchesNistBlockAndAddsPaddingBlock() {
        val encrypted = UserApiBinaryCodec.aesEncrypt(
            hex("6bc1bee22e409f96e93d7e117393172a"), "aes-128-cbc",
            hex("2b7e151628aed2a6abf7158809cf4f3c"), hex("000102030405060708090a0b0c0d0e0f"),
        )
        assertEquals(32, encrypted.size)
        assertEquals("7649abac8119b246cee98e9b12e9197d", encode(encrypted.copyOf(16)))
    }

    @Test
    fun aesEcbUsesActualUpstreamAesTransformation() {
        val encrypted = UserApiBinaryCodec.aesEncrypt(
            hex("00112233445566778899aabbccddeeff"), "aes-128-ecb",
            hex("000102030405060708090a0b0c0d0e0f"), byteArrayOf(),
        )
        // long: 原版实际传 "AES"，完整输入块后仍有填充块；防止误用常量名称里的 NoPadding。
        assertEquals(32, encrypted.size)
        assertEquals("69c4e0d86a7b0430d8cdb78070b4c55a", encode(encrypted.copyOf(16)))
    }

    @Test
    fun aesPadsOrTruncatesIvAndReportsNativeFailureAsEmptyBuffer() {
        val input = "test".toByteArray()
        val key = ByteArray(16)
        val shortIv = byteArrayOf(1, 2)
        assertArrayEquals(
            UserApiBinaryCodec.aesEncrypt(input, "aes-128-cbc", key, shortIv.copyOf(16)),
            UserApiBinaryCodec.aesEncrypt(input, "aes-128-cbc", key, shortIv),
        )
        assertArrayEquals(
            UserApiBinaryCodec.aesEncrypt(input, "aes-128-cbc", key, shortIv.copyOf(16)),
            UserApiBinaryCodec.aesEncrypt(input, "aes-128-cbc", key, shortIv.copyOf(32)),
        )
        assertEquals(0, UserApiBinaryCodec.aesEncrypt(input, "aes-128-cbc", byteArrayOf(1), shortIv).size)
        assertEquals(0, UserApiBinaryCodec.rsaEncrypt(input, "invalid public key").size)
    }

    @Test
    fun rsaMatchesUnsignedModularExponentiationWithoutPadding() {
        val key = KeyPairGenerator.getInstance("RSA").apply { initialize(1024) }.generateKeyPair().public as RSAPublicKey
        val input = byteArrayOf(0, 127, -128, -1)
        val pem = "-----BEGIN PUBLIC KEY-----\n${Base64.getEncoder().encodeToString(key.encoded)}\n-----END PUBLIC KEY-----"
        val encrypted = UserApiBinaryCodec.rsaEncrypt(input, pem)
        assertEquals(128, encrypted.size)
        assertEquals(BigInteger(1, input).modPow(key.publicExponent, key.modulus), BigInteger(1, encrypted))
    }

    @Test
    fun randomBytesHonorsSizeAndBounds() {
        assertEquals(0, UserApiBinaryCodec.randomBytes(0).size)
        assertEquals(32, UserApiBinaryCodec.randomBytes(32).size)
        assertThrows(IllegalArgumentException::class.java) { UserApiBinaryCodec.randomBytes(-1) }
        assertThrows(IllegalArgumentException::class.java) { UserApiBinaryCodec.randomBytes(1_048_577) }
    }
}
