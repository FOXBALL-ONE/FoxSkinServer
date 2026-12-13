package top.foxball.foxskinserver

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.ArgumentCaptor
import org.mockito.ArgumentMatchers.anyString
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.springframework.data.redis.core.StringRedisTemplate
import org.springframework.data.redis.core.ValueOperations
import tools.jackson.databind.ObjectMapper
import tools.jackson.databind.json.JsonMapper
import tools.jackson.module.kotlin.KotlinModule
import top.foxball.foxskinserver.config.WebAuthnProperties
import top.foxball.foxskinserver.security.PasskeyChallengeStore
import java.time.Duration

/** 通行密钥挑战的存取：TTL 透传、一次性取出与非法输入。 */
class PasskeyChallengeStoreTest {
    private val properties = WebAuthnProperties().apply { challengeTtlSeconds = 120 }
    private val objectMapper: ObjectMapper = JsonMapper.builder().addModule(KotlinModule.Builder().build()).build()
    private val redisTemplate = mock(StringRedisTemplate::class.java)

    @Suppress("UNCHECKED_CAST")
    private val valueOperations = mock(ValueOperations::class.java) as ValueOperations<String, String>
    private val store = PasskeyChallengeStore(redisTemplate, objectMapper, properties)
    private val challenge = PasskeyChallengeStore.Challenge(
        challenge = ByteArray(32) { (it * 7).toByte() },
        userId = 7L,
        userHandle = ByteArray(8) { 1 },
        name = "钥匙",
    )

    @BeforeEach
    fun setUp() {
        `when`(redisTemplate.opsForValue()).thenReturn(valueOperations)
    }

    @Test
    fun `issued challenge is stored with configured ttl and survives the json round trip`() {
        val challengeId = store.issue(challenge)
        val key = ArgumentCaptor.forClass(String::class.java)
        val payload = ArgumentCaptor.forClass(String::class.java)
        val ttl = ArgumentCaptor.forClass(Duration::class.java)
        verify(valueOperations).set(key.capture(), payload.capture(), ttl.capture())

        assertEquals(43, challengeId.length)
        assertEquals("auth:passkey-challenge:$challengeId", key.value)
        assertEquals(Duration.ofSeconds(120), ttl.value)

        // 浏览器后续只回传 challenge_id，挑战内容要能从 Redis 里的 JSON 原样读回。
        val restored = objectMapper.readValue(payload.value, PasskeyChallengeStore.Challenge::class.java)
        assertTrue(restored.challenge.contentEquals(challenge.challenge))
        assertEquals(7L, restored.userId)
        assertTrue(restored.userHandle!!.contentEquals(challenge.userHandle))
        assertEquals("钥匙", restored.name)
    }

    @Test
    fun `consume reads a challenge only once`() {
        var remaining: String? = objectMapper.writeValueAsString(challenge)
        val challengeId = "c".repeat(43)
        `when`(valueOperations.getAndDelete("auth:passkey-challenge:$challengeId")).thenAnswer {
            remaining.also { remaining = null }
        }

        val consumed = store.consume(challengeId)

        assertTrue(consumed!!.challenge.contentEquals(challenge.challenge))
        assertNull(store.consume(challengeId))
    }

    @Test
    fun `consume returns null for expired or damaged entry`() {
        `when`(valueOperations.getAndDelete(anyString())).thenReturn(null, "{not json")

        assertNull(store.consume("c".repeat(43)))
        assertNull(store.consume("c".repeat(43)))
    }

    @Test
    fun `consume ignores challenge id of unexpected length without touching redis`() {
        assertNull(store.consume("c".repeat(42)))
        assertNull(store.consume("c".repeat(44)))
        assertNull(store.consume(""))

        verify(valueOperations, never()).getAndDelete(anyString())
    }
}
