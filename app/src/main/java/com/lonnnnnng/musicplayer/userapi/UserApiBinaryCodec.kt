package com.lonnnnnng.musicplayer.userapi

import java.security.KeyFactory
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

internal object UserApiBinaryCodec {
    private val random = SecureRandom()

    fun decode(value: String, encoding: String): ByteArray = when (encoding) {
        "base64" -> Base64.getDecoder().decode(value.filterNot(Char::isWhitespace))
        "hex" -> value.chunked(2).map { part ->
            // long: LX 对奇数 hex 保留最后一位，并按 parseInt 前缀语义把无效字节折成 0。
            val trimmed = part.trimStart { it.isWhitespace() || it == '\uFEFF' }
            val sign = if (trimmed.startsWith('-')) -1 else 1
            val digits = trimmed.removePrefix("+").removePrefix("-")
                .removePrefix("0x").removePrefix("0X")
                .takeWhile { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }
            ((digits.toIntOrNull(16) ?: 0) * sign).toByte()
        }.toByteArray()
        "binary" -> error("Binary encoding is not supported for input strings")
        else -> value.toByteArray(Charsets.UTF_8)
    }

    fun encode(bytes: ByteArray, encoding: String): String = when (encoding) {
        "base64" -> Base64.getEncoder().encodeToString(bytes)
        "hex" -> bytes.joinToString("") { "%02x".format(it.toInt() and 255) }
        else -> bytes.toString(Charsets.UTF_8)
    }

    fun md5(value: String): String {
        // long: 原版跨桥前 URI 编码、native 内再解码；直接传原文后按 UTF-8 求 MD5 得到相同签名。
        return encode(MessageDigest.getInstance("MD5").digest(value.toByteArray(Charsets.UTF_8)), "hex")
    }

    fun randomBytes(size: Int): ByteArray {
        require(size in 0..1_048_576) { "Invalid random byte count" }
        return ByteArray(size).also(random::nextBytes)
    }

    fun aesEncrypt(data: ByteArray, mode: String, key: ByteArray, iv: ByteArray): ByteArray {
        // long: LX 的 CBC 使用 PKCS7；JCA 对 AES 的 PKCS5Padding 采用同样的 16 字节分组填充，兼容 JVM 与 Android。
        val transformation = when (mode) {
            "aes-128-cbc" -> "AES/CBC/PKCS5Padding"
            // long: 原版常量虽名为 NoPadding，实际传给 Cipher 的是 "AES"；沿用实际值及 provider 默认填充。
            "aes-128-ecb" -> "AES"
            else -> error("Unsupported AES mode: $mode")
        }
        return try {
            Cipher.getInstance(transformation).run {
                val secret = SecretKeySpec(key, "AES")
                if (mode == "aes-128-cbc") {
                    // long: 原版将 IV 截断或补零到一个分组，保留脚本既有的 IV 传参行为。
                    init(Cipher.ENCRYPT_MODE, secret, IvParameterSpec(iv.copyOf(16)))
                } else {
                    init(Cipher.ENCRYPT_MODE, secret)
                }
                doFinal(data)
            }
        } catch (_: Exception) {
            // long: LX 的 native AES 捕获 provider 异常并回传空 Base64，脚本最终拿到空 Uint8Array。
            ByteArray(0)
        }
    }

    fun rsaEncrypt(data: ByteArray, pem: String): ByteArray {
        val encoded = pem.replace("-----BEGIN PUBLIC KEY-----", "")
            .replace("-----END PUBLIC KEY-----", "")
        return try {
            val key = KeyFactory.getInstance("RSA").generatePublic(X509EncodedKeySpec(decode(encoded, "base64")))
            // long: LX 的 rsaEncrypt 是公钥裸 RSA；不能换成 PKCS1/OAEP，否则平台请求签名会改变。
            Cipher.getInstance("RSA/ECB/NoPadding").run {
                init(Cipher.ENCRYPT_MODE, key)
                doFinal(data)
            }
        } catch (_: Exception) {
            // long: 原版 RSA helper 吞掉 native 异常并返回空 Base64，保持脚本可观察结果一致。
            ByteArray(0)
        }
    }
}
