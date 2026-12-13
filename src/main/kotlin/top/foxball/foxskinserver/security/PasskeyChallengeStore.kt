package top.foxball.foxskinserver.security

import org.springframework.data.redis.core.StringRedisTemplate
import org.springframework.stereotype.Repository
import tools.jackson.databind.ObjectMapper
import top.foxball.foxskinserver.config.WebAuthnProperties
import java.security.SecureRandom
import java.time.Duration
import java.util.Base64

/**
 * 通行密钥一次性挑战的存储。
 *
 * 服务端每次只下发随机生成的 `challenge_id`，挑战本身保存在 Redis 中；验证时用 `GETDEL`
 * 原子取出并删除，因此无论验证成功还是失败，同一个挑战都不能被再次使用。
 */
@Repository
class PasskeyChallengeStore(
    private val redis: StringRedisTemplate,
    private val objectMapper: ObjectMapper,
    private val properties: WebAuthnProperties,
) {
    /**
     * 一条挑战。
     *
     * [userId]、[userHandle]、[name] 只在注册挑战中填写：注册挑战绑定到发起它的用户，
     * 换一个登录会话或拿去登录都会被拒绝。
     */
    data class Challenge(
        val challenge: ByteArray,
        val userId: Long? = null,
        val userHandle: ByteArray? = null,
        val name: String? = null,
    )

    private val random = SecureRandom()
    private val encoder = Base64.getUrlEncoder().withoutPadding()

    /** 登记一条挑战并返回浏览器后续请求要携带的 `challenge_id`。 */
    fun issue(challenge: Challenge): String {
        val challengeId = encoder.encodeToString(ByteArray(CHALLENGE_ID_BYTES).also(random::nextBytes))
        redis.opsForValue()
            .set(
                key(challengeId),
                objectMapper.writeValueAsString(challenge),
                Duration.ofSeconds(properties.challengeTtlSeconds)
            )
        return challengeId
    }

    /** 取出并删除一条挑战；不存在、已过期或内容损坏都返回 null。 */
    fun consume(challengeId: String): Challenge? {
        if (challengeId.length != CHALLENGE_ID_LENGTH) return null
        val raw = redis.opsForValue().getAndDelete(key(challengeId)) ?: return null
        return try {
            objectMapper.readValue(raw, Challenge::class.java)
        } catch (_: Exception) {
            null
        }
    }

    private fun key(challengeId: String) = "auth:passkey-challenge:$challengeId"

    private companion object {
        const val CHALLENGE_ID_BYTES = 32

        /** 32 字节做 base64url 编码、不带填充后的长度。 */
        const val CHALLENGE_ID_LENGTH = 43
    }
}
