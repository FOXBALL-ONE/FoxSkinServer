package top.foxball.foxskinserver

import java.math.BigInteger
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.Signature
import java.security.interfaces.ECPublicKey
import java.security.spec.ECGenParameterSpec
import java.util.Base64

/** 软件认证器生成的注册响应，字段与浏览器提交给注册验证接口的表单一一对应（base64url）。 */
class RegistrationResponse(
    val credentialId: String,
    val clientDataJson: String,
    val attestationObject: String,
    val authenticatorData: String,
)

/** 软件认证器生成的登录断言，字段与浏览器提交给登录验证接口的表单一一对应（base64url）。 */
class LoginAssertion(
    val credentialId: String,
    val clientDataJson: String,
    val authenticatorData: String,
    val signature: String,
    val userHandle: String,
)

/**
 * 测试用的软件认证器：用 JCA 生成一对 P-256 密钥，按 WebAuthn 规范手工拼出 `fmt = none` 的注册响应和登录断言。
 * 报文不经过被测的校验库，因此相关用例通过即说明服务端确实在校验挑战、来源、信赖方和签名。
 */
internal class WebAuthnSoftwareAuthenticator(
    private val rpId: String,
    private val origin: String,
    private val keyPair: KeyPair = generateKeyPair(),
    private val credentialId: ByteArray = ByteArray(CREDENTIAL_ID_BYTES).also { SecureRandom().nextBytes(it) },
) {
    private val encoder = Base64.getUrlEncoder().withoutPadding()

    /** 生成注册响应；[challenge] 是服务端下发的挑战原文。 */
    fun register(
        challenge: ByteArray,
        signCount: Int = 0,
        userVerification: Boolean = true,
        userPresent: Boolean = true,
        synced: Boolean = false,
    ): RegistrationResponse {
        val flags = (if (userPresent) FLAG_UP else 0) or FLAG_AT or
            (if (userVerification) FLAG_UV else 0) or
            (if (synced) FLAG_BE or FLAG_BS else 0)
        val authData = authenticatorData(flags, signCount) +
            ByteArray(AAGUID_BYTES) + uInt16(credentialId.size) + credentialId + cosePublicKey()
        val clientDataJson = clientData(TYPE_CREATE, challenge, origin)
        val attestationObject = cborMap(
            cborText("fmt") to cborText("none"),
            cborText("attStmt") to cborMap(),
            cborText("authData") to cborBytes(authData),
        )
        return RegistrationResponse(
            encode(credentialId),
            encode(clientDataJson),
            encode(attestationObject),
            encode(authData),
        )
    }

    /** 生成登录断言：用私钥对 `authenticatorData || SHA-256(clientDataJSON)` 签名。 */
    fun login(
        challenge: ByteArray,
        userHandle: ByteArray,
        signCount: Int = 1,
        userVerification: Boolean = true,
        userPresent: Boolean = true,
        synced: Boolean = false,
        origin: String = this.origin,
    ): LoginAssertion {
        val flags = (if (userPresent) FLAG_UP else 0) or
            (if (userVerification) FLAG_UV else 0) or
            (if (synced) FLAG_BE or FLAG_BS else 0)
        val authData = authenticatorData(flags, signCount)
        val clientDataJson = clientData(TYPE_GET, challenge, origin)
        val signature = Signature.getInstance("SHA256withECDSA").apply { initSign(keyPair.private) }
        signature.update(authData)
        signature.update(MessageDigest.getInstance("SHA-256").digest(clientDataJson))
        return LoginAssertion(
            encode(credentialId),
            encode(clientDataJson),
            encode(authData),
            encode(signature.sign()),
            encode(userHandle),
        )
    }

    private fun authenticatorData(flags: Int, signCount: Int): ByteArray =
        MessageDigest.getInstance("SHA-256").digest(rpId.toByteArray(Charsets.US_ASCII)) +
            byteArrayOf(flags.toByte()) + uInt32(signCount)

    /** COSE_Key：EC2 / ES256 / P-256，键为 1=kty、3=alg、-1=crv、-2=x、-3=y，公钥坐标固定补齐到 32 字节。 */
    private fun cosePublicKey(): ByteArray {
        val point = (keyPair.public as ECPublicKey).w
        return cborMap(
            cborUInt(1) to cborUInt(2), // kty: EC2
            cborUInt(3) to cborNegative(7), // alg: ES256
            cborNegative(1) to cborUInt(1), // crv: P-256
            cborNegative(2) to cborBytes(coordinate(point.affineX)), // x
            cborNegative(3) to cborBytes(coordinate(point.affineY)), // y
        )
    }

    private fun coordinate(value: BigInteger): ByteArray {
        val raw = value.toByteArray().let { if (it.size > COORDINATE_BYTES) it.copyOfRange(1, it.size) else it }
        return ByteArray(COORDINATE_BYTES - raw.size) + raw
    }

    private fun clientData(type: String, challenge: ByteArray, origin: String): ByteArray =
        """{"type":"$type","challenge":"${encode(challenge)}","origin":"$origin","crossOrigin":false}"""
            .toByteArray(Charsets.UTF_8)

    private fun encode(value: ByteArray): String = encoder.encodeToString(value)

    private fun uInt16(value: Int): ByteArray = byteArrayOf((value shr 8).toByte(), value.toByte())

    private fun uInt32(value: Int): ByteArray = byteArrayOf(
        (value ushr 24).toByte(),
        (value ushr 16).toByte(),
        (value ushr 8).toByte(),
        value.toByte(),
    )

    private fun cborText(value: String): ByteArray {
        val bytes = value.toByteArray(Charsets.UTF_8)
        return cborHead(MAJOR_TEXT_STRING, bytes.size) + bytes
    }

    private fun cborBytes(value: ByteArray): ByteArray = cborHead(MAJOR_BYTE_STRING, value.size) + value

    private fun cborUInt(value: Int): ByteArray = cborHead(MAJOR_UNSIGNED_INT, value)

    /** CBOR 负整数 `-value` 的参数部分编码为 `value - 1`，例如 `-7` 记作 6。 */
    private fun cborNegative(value: Int): ByteArray = cborHead(MAJOR_NEGATIVE_INT, value - 1)

    private fun cborMap(vararg pairs: Pair<ByteArray, ByteArray>): ByteArray {
        var result = cborHead(MAJOR_MAP, pairs.size)
        for ((key, value) in pairs) result += key + value
        return result
    }

    private fun cborHead(majorType: Int, length: Int): ByteArray = when {
        length < 24 -> byteArrayOf(((majorType shl 5) or length).toByte())
        length < 256 -> byteArrayOf(((majorType shl 5) or 24).toByte(), length.toByte())
        else -> byteArrayOf(((majorType shl 5) or 25).toByte(), (length shr 8).toByte(), length.toByte())
    }

    companion object {
        const val FLAG_UP = 0x01
        const val FLAG_UV = 0x04
        const val FLAG_BE = 0x08
        const val FLAG_BS = 0x10
        const val FLAG_AT = 0x40

        private const val CREDENTIAL_ID_BYTES = 32
        private const val AAGUID_BYTES = 16
        private const val COORDINATE_BYTES = 32

        private const val MAJOR_UNSIGNED_INT = 0
        private const val MAJOR_NEGATIVE_INT = 1
        private const val MAJOR_BYTE_STRING = 2
        private const val MAJOR_TEXT_STRING = 3
        private const val MAJOR_MAP = 5

        private const val TYPE_CREATE = "webauthn.create"
        private const val TYPE_GET = "webauthn.get"

        private fun generateKeyPair(): KeyPair = KeyPairGenerator.getInstance("EC").apply {
            initialize(ECGenParameterSpec("secp256r1"), SecureRandom())
        }.generateKeyPair()
    }
}
