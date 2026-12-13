package top.foxball.foxskinserver

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer
import org.springframework.boot.test.context.runner.ApplicationContextRunner
import org.springframework.context.annotation.Configuration
import org.springframework.data.redis.core.StringRedisTemplate
import tools.jackson.databind.ObjectMapper
import tools.jackson.databind.json.JsonMapper
import tools.jackson.module.kotlin.KotlinModule
import top.foxball.foxskinserver.config.WebAuthnProperties
import top.foxball.foxskinserver.repository.UserPasskeyRepository
import top.foxball.foxskinserver.repository.UserRepository
import top.foxball.foxskinserver.security.PasskeyChallengeStore
import top.foxball.foxskinserver.security.TotpLoginRateLimiter
import top.foxball.foxskinserver.service.AuthService
import top.foxball.foxskinserver.service.PasskeyService
import top.foxball.foxskinserver.service.TotpService
import top.foxball.foxskinserver.service.UserService
import java.util.function.Supplier

/**
 * 完整的应用上下文要连上 PostgreSQL 才能启动，这里只装入通行密钥相关的 Bean：
 * 配置类直接从 `application.yaml` 绑定，其余协作者用替身，用来确认配置项名称和构造器注入没有写错。
 */
class PasskeyContextWiringTest {

    @Configuration
    @EnableConfigurationProperties(WebAuthnProperties::class)
    class PasskeyConfiguration

    private val context = ApplicationContextRunner()
        .withInitializer(ConfigDataApplicationContextInitializer())
        .withBean(ObjectMapper::class.java, Supplier { JsonMapper.builder().addModule(KotlinModule.Builder().build()).build() })
        .withBean(StringRedisTemplate::class.java, Supplier { mock(StringRedisTemplate::class.java) })
        .withBean(UserPasskeyRepository::class.java, Supplier { mock(UserPasskeyRepository::class.java) })
        .withBean(UserRepository::class.java, Supplier { mock(UserRepository::class.java) })
        .withBean(UserService::class.java, Supplier { mock(UserService::class.java) })
        .withBean(TotpService::class.java, Supplier { mock(TotpService::class.java) })
        .withBean(TotpLoginRateLimiter::class.java, Supplier { mock(TotpLoginRateLimiter::class.java) })
        .withBean(AuthService::class.java, Supplier { mock(AuthService::class.java) })
        .withUserConfiguration(PasskeyConfiguration::class.java, PasskeyChallengeStore::class.java, PasskeyService::class.java)

    @Test
    fun `webauthn settings bind from application yaml and passkey beans are created`() {
        context.run { applicationContext ->
            assertNull(applicationContext.startupFailure)
            val properties = applicationContext.getBean(WebAuthnProperties::class.java)
            assertEquals("localhost", properties.rpId)
            assertEquals("FoxSkin", properties.rpName)
            assertEquals(listOf("http://localhost:7048"), properties.origins)
            assertEquals(300L, properties.challengeTtlSeconds)
            assertEquals(10, properties.maxPasskeysPerUser)
            assertNotNull(applicationContext.getBean(PasskeyService::class.java))
            assertNotNull(applicationContext.getBean(PasskeyChallengeStore::class.java))
        }
    }
}
