package top.foxball.foxskinserver

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.ArgumentMatchers
import org.mockito.ArgumentMatchers.any
import org.mockito.ArgumentMatchers.anyLong
import org.mockito.ArgumentMatchers.anyString
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.times
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.springframework.data.redis.core.StringRedisTemplate
import org.springframework.data.redis.core.ValueOperations
import tools.jackson.databind.json.JsonMapper
import tools.jackson.module.kotlin.KotlinModule
import top.foxball.foxskinserver.config.WebAuthnProperties
import top.foxball.foxskinserver.entity.jdbc.User
import top.foxball.foxskinserver.entity.jdbc.UserPasskey
import top.foxball.foxskinserver.handler.ParamErrorException
import top.foxball.foxskinserver.handler.UsernameOrPasswordErrorException
import top.foxball.foxskinserver.handler.VerificationCodeRateLimitException
import top.foxball.foxskinserver.repository.UserPasskeyRepository
import top.foxball.foxskinserver.repository.UserRepository
import top.foxball.foxskinserver.security.AuthenticatedUser
import top.foxball.foxskinserver.security.PasskeyChallengeStore
import top.foxball.foxskinserver.security.TotpLoginRateLimiter
import top.foxball.foxskinserver.service.AuthService
import top.foxball.foxskinserver.service.IssuedTokens
import top.foxball.foxskinserver.service.LoginResult
import top.foxball.foxskinserver.service.PasskeyService
import top.foxball.foxskinserver.service.TotpChallenge
import top.foxball.foxskinserver.service.TotpService
import top.foxball.foxskinserver.service.TotpStatus
import top.foxball.foxskinserver.service.UserService
import java.time.Duration
import java.time.LocalDateTime
import java.util.Base64

/**
 * 通行密钥的注册与登录。
 *
 * 校验环节使用真实的服务实现（内部是 webauthn4j），注册响应和登录断言由 [WebAuthnSoftwareAuthenticator] 用 JCA 现场签名，
 * 因此“通过”的用例证明服务端接受合法签名，“拒绝”的用例证明被篡改的报文过不了校验。
 */
class PasskeyServiceTest {
    private val properties = WebAuthnProperties()
    private val passkeyRepository = mock(UserPasskeyRepository::class.java)
    private val userRepository = mock(UserRepository::class.java)
    private val userService = mock(UserService::class.java)
    private val totpService = mock(TotpService::class.java)
    private val rateLimiter = mock(TotpLoginRateLimiter::class.java)
    private val authService = mock(AuthService::class.java)
    private val redisTemplate = mock(StringRedisTemplate::class.java)

    @Suppress("UNCHECKED_CAST")
    private val valueOperations = mock(ValueOperations::class.java) as ValueOperations<String, String>
    private val redisStore = LinkedHashMap<String, String>()
    private val stored = mutableListOf<UserPasskey>()
    private var nextId = 1L
    private var userHandle = ByteArray(0)

    private val user = User(
        id = USER_ID,
        email = "alice@example.com",
        password = "hash",
        username = "alice",
        nickname = "Alice",
    )
    private val authenticator = WebAuthnSoftwareAuthenticator(properties.rpId, ORIGIN)
    private val service = PasskeyService(
        properties,
        passkeyRepository,
        userRepository,
        userService,
        PasskeyChallengeStore(redisTemplate, JsonMapper.builder().addModule(KotlinModule.Builder().build()).build(), properties),
        totpService,
        rateLimiter,
        authService,
    )

    /** 一次尚未提交的注册：挑战 ID、认证器生成的凭据和服务端指定的用户句柄。 */
    private class PendingRegistration(
        val challengeId: String,
        val response: RegistrationResponse,
        val userHandle: ByteArray,
    )

    @BeforeEach
    fun setUp() {
        `when`(redisTemplate.opsForValue()).thenReturn(valueOperations)
        `when`(valueOperations.set(anyString(), anyString(), any(Duration::class.java))).thenAnswer {
            redisStore[it.getArgument<String>(0)] = it.getArgument<String>(1)
            null
        }
        `when`(valueOperations.getAndDelete(anyString())).thenAnswer { redisStore.remove(it.getArgument<String>(0)) }
        `when`(passkeyRepository.findByCredentialId(anyCredentialId())).thenAnswer { invocation ->
            stored.firstOrNull { it.credentialId.contentEquals(invocation.getArgument<ByteArray>(0)) }
        }
        `when`(passkeyRepository.findAllByUserIdOrderByIdAsc(anyLong())).thenAnswer { invocation ->
            stored.filter { it.userId == invocation.getArgument<Long>(0) }.sortedBy { it.id }
        }
        `when`(passkeyRepository.countByUserId(anyLong())).thenAnswer { invocation ->
            stored.count { it.userId == invocation.getArgument<Long>(0) }.toLong()
        }
        `when`(passkeyRepository.save(any(UserPasskey::class.java))).thenAnswer { store(it.getArgument(0)) }
        `when`(passkeyRepository.saveAndFlush(any(UserPasskey::class.java))).thenAnswer { store(it.getArgument(0)) }
        `when`(passkeyRepository.deleteOwnedById(anyLong(), anyLong())).thenAnswer { invocation ->
            val removed = stored.filter { it.id == invocation.getArgument<Long>(0) && it.userId == invocation.getArgument<Long>(1) }
            stored.removeAll(removed.toSet())
            removed.size
        }
        `when`(userRepository.findUserById(USER_ID)).thenReturn(user)
        `when`(rateLimiter.tryAcquire(anyLong(), anyString())).thenReturn(true)
        `when`(totpService.status(anyLong())).thenReturn(TotpStatus(enabled = false, confirmedAt = null, remainingBackupCodes = 0))
        `when`(authService.issue(anyPrincipal())).thenReturn(IssuedTokens("access-token", "refresh-token", 1800))
    }

    @Test
    fun `login issues tokens when the assertion is verified`() {
        register()
        val (challengeId, challenge) = beginLogin()

        val result = submitLogin(challengeId, authenticator.login(challenge, userHandle))

        val tokens = (result as LoginResult.Authenticated).tokens
        assertEquals("access-token", tokens.accessToken)
        assertEquals("refresh-token", tokens.refreshToken)
        verify(authService, times(1)).issue(anyPrincipal())
        verify(totpService, never()).issueChallenge(anyLong())
    }

    @Test
    fun `login returns totp challenge without issuing tokens when totp is enabled`() {
        register()
        `when`(totpService.status(USER_ID)).thenReturn(TotpStatus(enabled = true, confirmedAt = null, remainingBackupCodes = 10))
        `when`(totpService.issueChallenge(USER_ID)).thenReturn(TotpChallenge("totp-challenge", 300))
        val (challengeId, challenge) = beginLogin()

        val result = submitLogin(challengeId, authenticator.login(challenge, userHandle))

        assertEquals(LoginResult.TotpRequired("totp-challenge", 300), result)
        verify(authService, never()).issue(anyPrincipal())
    }

    @Test
    fun `login challenge can only be used once`() {
        register()
        val (challengeId, challenge) = beginLogin()
        submitLogin(challengeId, authenticator.login(challenge, userHandle, signCount = 1))

        assertThrows(UsernameOrPasswordErrorException::class.java) {
            submitLogin(challengeId, authenticator.login(challenge, userHandle, signCount = 2))
        }

        verify(authService, times(1)).issue(anyPrincipal())
    }

    @Test
    fun `login with unknown or expired challenge is rejected`() {
        register()
        val (_, challenge) = beginLogin()
        val assertion = authenticator.login(challenge, userHandle)

        assertThrows(UsernameOrPasswordErrorException::class.java) { submitLogin("A".repeat(43), assertion) }
        assertThrows(UsernameOrPasswordErrorException::class.java) { submitLogin("", assertion) }

        // 挑战在 Redis 中到期后被清除，再次提交针对它的断言也不应通过。
        val (expiredId, expiredChallenge) = beginLogin()
        redisStore.clear()
        assertThrows(UsernameOrPasswordErrorException::class.java) {
            submitLogin(expiredId, authenticator.login(expiredChallenge, userHandle))
        }
        verify(authService, never()).issue(anyPrincipal())
    }

    @Test
    fun `login with mismatched user handle is rejected`() {
        register()
        val (challengeId, challenge) = beginLogin()

        assertThrows(UsernameOrPasswordErrorException::class.java) {
            submitLogin(challengeId, authenticator.login(challenge, ByteArray(userHandle.size)))
        }

        verify(authService, never()).issue(anyPrincipal())
    }

    @Test
    fun `login for banned account is rejected without recording usage`() {
        val passkey = register()
        user.permission = User.BANNED
        val (challengeId, challenge) = beginLogin()

        assertThrows(UsernameOrPasswordErrorException::class.java) {
            submitLogin(challengeId, authenticator.login(challenge, userHandle))
        }

        assertEquals(0L, passkey.signCount)
        assertNull(passkey.lastUsedAt)
        verify(authService, never()).issue(anyPrincipal())
    }

    @Test
    fun `login with assertion signed by another key is rejected`() {
        val passkey = register()
        val (challengeId, challenge) = beginLogin()
        val attacker = WebAuthnSoftwareAuthenticator(properties.rpId, ORIGIN, credentialId = passkey.credentialId)

        assertThrows(UsernameOrPasswordErrorException::class.java) {
            submitLogin(challengeId, attacker.login(challenge, userHandle))
        }

        verify(authService, never()).issue(anyPrincipal())
    }

    @Test
    fun `login with assertion for another challenge or origin is rejected`() {
        register()
        val (challengeId, challenge) = beginLogin()

        assertThrows(UsernameOrPasswordErrorException::class.java) {
            submitLogin(challengeId, authenticator.login(ByteArray(CHALLENGE_BYTES), userHandle))
        }
        val (otherId, otherChallenge) = beginLogin()
        assertThrows(UsernameOrPasswordErrorException::class.java) {
            submitLogin(otherId, authenticator.login(otherChallenge, userHandle, origin = "https://evil.example"))
        }
        verify(authService, never()).issue(anyPrincipal())
    }

    @Test
    fun `login from origin outside the allowlist is rejected`() {
        register()
        val (challengeId, challenge) = beginLogin()
        val assertion = authenticator.login(challenge, userHandle)

        assertThrows(UsernameOrPasswordErrorException::class.java) {
            submitLogin(challengeId, assertion, origin = "https://evil.example")
        }
        assertThrows(UsernameOrPasswordErrorException::class.java) {
            submitLogin(challengeId, assertion, origin = null)
        }

        verify(authService, never()).issue(anyPrincipal())
    }

    @Test
    fun `login with rolled back signature counter is rejected`() {
        register()
        val (firstId, firstChallenge) = beginLogin()
        submitLogin(firstId, authenticator.login(firstChallenge, userHandle, signCount = 5))
        val (secondId, secondChallenge) = beginLogin()

        assertThrows(UsernameOrPasswordErrorException::class.java) {
            submitLogin(secondId, authenticator.login(secondChallenge, userHandle, signCount = 5))
        }

        verify(authService, times(1)).issue(anyPrincipal())
    }

    @Test
    fun `login still works when authenticator never reports a counter`() {
        register()
        repeat(2) {
            val (challengeId, challenge) = beginLogin()
            submitLogin(challengeId, authenticator.login(challenge, userHandle, signCount = 0))
        }

        verify(authService, times(2)).issue(anyPrincipal())
    }

    @Test
    fun `login succeeds when neither registration nor assertion performed user verification`() {
        val passkey = register(userVerification = false)
        assertFalse(passkey.uvInitialized)
        val (challengeId, challenge) = beginLogin()

        val result = submitLogin(challengeId, authenticator.login(challenge, userHandle, userVerification = false))

        assertTrue(result is LoginResult.Authenticated)
        assertFalse(passkey.uvInitialized)
        verify(authService, times(1)).issue(anyPrincipal())
    }

    @Test
    fun `login rejects assertion without user verification once the passkey has been verified before`() {
        val passkey = register()
        assertTrue(passkey.uvInitialized)
        val (challengeId, challenge) = beginLogin()

        assertThrows(UsernameOrPasswordErrorException::class.java) {
            submitLogin(challengeId, authenticator.login(challenge, userHandle, userVerification = false))
        }

        assertEquals(0L, passkey.signCount)
        assertNull(passkey.lastUsedAt)
        verify(authService, never()).issue(anyPrincipal())
    }

    @Test
    fun `login without user verification is rejected after the passkey was once used with it`() {
        val passkey = register(userVerification = false)
        val (verifiedId, verifiedChallenge) = beginLogin()
        submitLogin(verifiedId, authenticator.login(verifiedChallenge, userHandle))
        assertTrue(passkey.uvInitialized)
        val (unverifiedId, unverifiedChallenge) = beginLogin()

        assertThrows(UsernameOrPasswordErrorException::class.java) {
            submitLogin(unverifiedId, authenticator.login(unverifiedChallenge, userHandle, userVerification = false))
        }

        verify(authService, times(1)).issue(anyPrincipal())
    }

    @Test
    fun `login rejects assertion without user presence`() {
        register()
        val (challengeId, challenge) = beginLogin()

        assertThrows(UsernameOrPasswordErrorException::class.java) {
            submitLogin(challengeId, authenticator.login(challenge, userHandle, userPresent = false))
        }

        verify(authService, never()).issue(anyPrincipal())
    }

    @Test
    fun `login is rate limited like totp login`() {
        register()
        `when`(rateLimiter.tryAcquire(USER_ID, "203.0.113.9")).thenReturn(false)
        val (challengeId, challenge) = beginLogin()

        assertThrows(VerificationCodeRateLimitException::class.java) {
            submitLogin(challengeId, authenticator.login(challenge, userHandle), clientAddress = "203.0.113.9")
        }

        verify(authService, never()).issue(anyPrincipal())
    }

    @Test
    fun `login with unknown credential is rejected`() {
        val (challengeId, challenge) = beginLogin()

        assertThrows(UsernameOrPasswordErrorException::class.java) {
            submitLogin(challengeId, authenticator.login(challenge, userHandle))
        }

        verify(rateLimiter, never()).tryAcquire(anyLong(), anyString())
        verify(authService, never()).issue(anyPrincipal())
    }

    @Test
    fun `creation options reject wrong current password`() {
        `when`(userService.verifyPassword(USER_ID, "wrong-password")).thenReturn(false)

        val error = assertThrows(ParamErrorException::class.java) {
            service.issueCreationOptions(USER_ID, "wrong-password", null, null)
        }

        assertEquals("当前密码不正确", error.message)
        assertTrue(redisStore.isEmpty())
    }

    @Test
    fun `creation options require valid code when totp is enabled`() {
        `when`(totpService.status(USER_ID)).thenReturn(TotpStatus(enabled = true, confirmedAt = null, remainingBackupCodes = 10))
        allowPassword()

        assertEquals(
            "验证码错误",
            assertThrows(ParamErrorException::class.java) {
                service.issueCreationOptions(USER_ID, PASSWORD, null, null)
            }.message,
        )
        `when`(totpService.verifyUserCode(USER_ID, "000000")).thenReturn(false)
        assertEquals(
            "验证码错误",
            assertThrows(ParamErrorException::class.java) {
                service.issueCreationOptions(USER_ID, PASSWORD, "000000", null)
            }.message,
        )

        `when`(totpService.verifyUserCode(USER_ID, "123456")).thenReturn(true)
        val options = service.issueCreationOptions(USER_ID, PASSWORD, "123456", null)
        assertEquals(43, options.challengeId.length)
        assertEquals(32, decode(options.challenge).size)
    }

    @Test
    fun `creation options check password before the code`() {
        `when`(totpService.status(USER_ID)).thenReturn(TotpStatus(enabled = true, confirmedAt = null, remainingBackupCodes = 10))
        `when`(userService.verifyPassword(USER_ID, "wrong-password")).thenReturn(false)

        val error = assertThrows(ParamErrorException::class.java) {
            service.issueCreationOptions(USER_ID, "wrong-password", "123456", null)
        }

        assertEquals("当前密码不正确", error.message)
        verify(totpService, never()).verifyUserCode(anyLong(), anyString())
    }

    @Test
    fun `creation options reject passkey count over the limit`() {
        properties.maxPasskeysPerUser = 2
        register()
        register(device = newAuthenticator())

        val error = assertThrows(ParamErrorException::class.java) {
            service.issueCreationOptions(USER_ID, PASSWORD, null, null)
        }

        assertEquals("通行密钥数量已达上限", error.message)
    }

    @Test
    fun `creation options reject name longer than fifty characters`() {
        allowPassword()

        val error = assertThrows(ParamErrorException::class.java) {
            service.issueCreationOptions(USER_ID, PASSWORD, null, "n".repeat(NAME_MAX_LENGTH + 1))
        }

        assertEquals("通行密钥名称不能超过 $NAME_MAX_LENGTH 个字符", error.message)
        assertTrue(redisStore.isEmpty())
    }

    @Test
    fun `registration stores credential and login updates counter and last used time`() {
        val registeredAt = LocalDateTime.now()
        val passkey = register(name = "  YubiKey  ")

        assertEquals(1, stored.size)
        assertEquals(USER_ID, passkey.userId)
        assertEquals("YubiKey", passkey.name)
        assertTrue(passkey.uvInitialized)
        assertFalse(passkey.backupEligible)
        assertFalse(passkey.backupState)
        assertEquals(0L, passkey.signCount)
        assertNull(passkey.lastUsedAt)
        assertEquals("internal", passkey.transports)
        assertEquals(32, passkey.userHandle.size)
        assertTrue(userHandle.contentEquals(passkey.userHandle))

        val (challengeId, challenge) = beginLogin()
        submitLogin(challengeId, authenticator.login(challenge, userHandle, signCount = 42))

        assertEquals(42L, passkey.signCount)
        assertNotNull(passkey.lastUsedAt)
        assertFalse(passkey.lastUsedAt!!.isBefore(registeredAt))
    }

    @Test
    fun `registration records synced passkey flags`() {
        val passkey = register(synced = true, transports = "usb,nfc")

        assertTrue(passkey.backupEligible)
        assertTrue(passkey.backupState)
        assertEquals(3L, passkey.signCount)
        assertEquals("usb,nfc", passkey.transports)
    }

    @Test
    fun `registration rejects response without user presence`() {
        allowPassword()
        val options = service.issueCreationOptions(USER_ID, PASSWORD, null, null)
        val response = authenticator.register(decode(options.challenge), userPresent = false)

        val error = assertThrows(ParamErrorException::class.java) {
            service.registerPasskey(
                USER_ID, options.challengeId, response.credentialId, response.clientDataJson,
                response.attestationObject, response.authenticatorData, null, null, ORIGIN,
            )
        }

        assertEquals("通行密钥验证失败，请重试", error.message)
        assertTrue(stored.isEmpty())
    }

    @Test
    fun `registration applies a default name and excludes registered credentials`() {
        assertEquals("通行密钥 1", register().name)
        assertEquals("通行密钥 2", register(device = newAuthenticator()).name)
        allowPassword()

        val options = service.issueCreationOptions(USER_ID, PASSWORD, null, null)

        assertEquals(listOf(-7L, -257L), options.algorithms)
        assertEquals("localhost", options.rpId)
        assertEquals("FoxSkin", options.rpName)
        assertEquals(300_000L, options.timeoutMillis)
        assertEquals(stored.map { encode(it.credentialId) }, options.excludeCredentials.map { it.id })
        assertEquals(listOf(listOf("internal"), listOf("internal")), options.excludeCredentials.map { it.transports })
    }

    @Test
    fun `registration challenge is bound to its user and a single use`() {
        val pending = prepareRegistration()

        val error = assertThrows(ParamErrorException::class.java) { submitRegistration(pending, userId = USER_ID + 1) }
        assertEquals("通行密钥验证失败，请重试", error.message)

        // 挑战已被上一次提交消费，即使本人拿同一份响应重试也不能通过。
        assertThrows(ParamErrorException::class.java) { submitRegistration(pending) }
        assertTrue(stored.isEmpty())
    }

    @Test
    fun `registration rejects login challenge and unknown challenge`() {
        val (loginId, loginChallenge) = beginLogin()
        val loginResponse = authenticator.register(loginChallenge)

        assertThrows(ParamErrorException::class.java) {
            service.registerPasskey(
                USER_ID, loginId, loginResponse.credentialId, loginResponse.clientDataJson,
                loginResponse.attestationObject, loginResponse.authenticatorData, null, null, ORIGIN,
            )
        }
        assertThrows(ParamErrorException::class.java) {
            service.registerPasskey(
                USER_ID, "A".repeat(43), loginResponse.credentialId, loginResponse.clientDataJson,
                loginResponse.attestationObject, loginResponse.authenticatorData, null, null, ORIGIN,
            )
        }
        assertTrue(stored.isEmpty())
    }

    @Test
    fun `registration rejects credential id that is already registered`() {
        register()

        val error = assertThrows(ParamErrorException::class.java) { register() }

        assertEquals("通行密钥验证失败，请重试", error.message)
        assertEquals(1, stored.size)
    }

    @Test
    fun `registration rejects fields inconsistent with attestation object`() {
        val tamperedData = encode(decode(prepareRegistration().response.authenticatorData).also { it[0] = (it[0].toInt() xor 1).toByte() })

        assertThrows(ParamErrorException::class.java) {
            submitRegistration(prepareRegistration(), credentialId = encode(ByteArray(32)))
        }
        assertThrows(ParamErrorException::class.java) {
            submitRegistration(prepareRegistration(), authenticatorData = tamperedData)
        }
        assertTrue(stored.isEmpty())
    }

    @Test
    fun `registration from origin outside the allowlist is rejected`() {
        val pending = prepareRegistration()

        assertThrows(ParamErrorException::class.java) { submitRegistration(pending, origin = "https://evil.example") }
        assertThrows(ParamErrorException::class.java) { submitRegistration(prepareRegistration(), origin = null) }
        assertTrue(stored.isEmpty())
    }

    @Test
    fun `registration over the limit is rejected when verifying`() {
        properties.maxPasskeysPerUser = 1
        val pending = prepareRegistration()
        // 拿到注册参数之后，另一个会话先把名额用掉。
        register(device = newAuthenticator())

        val error = assertThrows(ParamErrorException::class.java) { submitRegistration(pending) }

        assertEquals("通行密钥数量已达上限", error.message)
        assertEquals(1, stored.size)
    }

    @Test
    fun `delete removes only passkeys owned by the current user`() {
        val passkey = register()
        val id = requireNotNull(passkey.id)

        assertFalse(service.deletePasskey(USER_ID + 1, id))
        assertEquals(1, stored.size)
        assertTrue(service.deletePasskey(USER_ID, id))
        assertTrue(stored.isEmpty())
        assertFalse(service.deletePasskey(USER_ID, id))
    }

    @Test
    fun `list returns only passkeys of the user`() {
        register()
        stored.add(UserPasskey(userId = USER_ID + 1, credentialId = ByteArray(32) { 9 }, publicKey = ByteArray(1), userHandle = ByteArray(1)))

        assertEquals(listOf("通行密钥 1"), service.listPasskeys(USER_ID).map { it.name })
        assertEquals(1, service.listPasskeys(USER_ID + 1).size)
    }

    private fun store(passkey: UserPasskey): UserPasskey {
        if (passkey.id == null) passkey.id = nextId++
        stored.removeAll(stored.filter { it.id == passkey.id })
        stored.add(passkey)
        return passkey
    }

    private fun allowPassword() {
        `when`(userService.verifyPassword(USER_ID, PASSWORD)).thenReturn(true)
    }

    /** 另一台认证器，持有不同的凭据 ID 和密钥。 */
    private fun newAuthenticator() = WebAuthnSoftwareAuthenticator(properties.rpId, ORIGIN)

    /** Kotlin 会在调用点检查 `any()` 的返回值非空，因此配一个占位值；匹配本身仍由 `any()` 完成。 */
    private fun anyCredentialId(): ByteArray = ArgumentMatchers.any<ByteArray>() ?: ByteArray(0)

    private fun anyPrincipal(): AuthenticatedUser = ArgumentMatchers.any<AuthenticatedUser>() ?: AuthenticatedUser.from(user)

    /** 走一遍完整的注册：换取参数 → 认证器生成凭据 → 提交验证。 */
    private fun register(
        name: String? = null,
        device: WebAuthnSoftwareAuthenticator = authenticator,
        synced: Boolean = false,
        transports: String? = "internal",
        userVerification: Boolean = true,
    ): UserPasskey {
        val pending = prepareRegistration(device, synced, userVerification)
        userHandle = pending.userHandle
        return submitRegistration(pending, transports = transports, name = name)
    }

    /** 换取一次注册参数，并让认证器据此生成一份注册响应。 */
    private fun prepareRegistration(
        device: WebAuthnSoftwareAuthenticator = authenticator,
        synced: Boolean = false,
        userVerification: Boolean = true,
    ): PendingRegistration {
        allowPassword()
        val options = service.issueCreationOptions(USER_ID, PASSWORD, null, null)
        return PendingRegistration(
            options.challengeId,
            device.register(
                decode(options.challenge),
                signCount = if (synced) 3 else 0,
                userVerification = userVerification,
                synced = synced,
            ),
            decode(options.userHandle),
        )
    }

    private fun submitRegistration(
        pending: PendingRegistration,
        credentialId: String = pending.response.credentialId,
        authenticatorData: String = pending.response.authenticatorData,
        transports: String? = "internal",
        name: String? = null,
        origin: String? = ORIGIN,
        userId: Long = USER_ID,
    ): UserPasskey = service.registerPasskey(
        userId,
        pending.challengeId,
        credentialId,
        pending.response.clientDataJson,
        pending.response.attestationObject,
        authenticatorData,
        transports,
        name,
        origin,
    )

    /** 发起登录，返回挑战 ID 与挑战原文。 */
    private fun beginLogin(): Pair<String, ByteArray> {
        val options = service.issueLoginOptions()
        assertEquals("localhost", options.rpId)
        assertEquals(300_000L, options.timeoutMillis)
        assertEquals("preferred", options.userVerification)
        return options.challengeId to decode(options.challenge)
    }

    private fun submitLogin(
        challengeId: String,
        assertion: LoginAssertion,
        origin: String? = ORIGIN,
        clientAddress: String = "127.0.0.1",
    ): LoginResult = service.loginWithPasskey(
        challengeId,
        assertion.credentialId,
        assertion.clientDataJson,
        assertion.authenticatorData,
        assertion.signature,
        assertion.userHandle,
        origin,
        clientAddress,
    )

    private fun decode(value: String): ByteArray = Base64.getUrlDecoder().decode(value)

    private fun encode(value: ByteArray): String = Base64.getUrlEncoder().withoutPadding().encodeToString(value)

    private companion object {
        const val USER_ID = 7L
        const val PASSWORD = "correct-password"
        const val ORIGIN = "http://localhost:7048"
        const val CHALLENGE_BYTES = 32
        const val NAME_MAX_LENGTH = 50
    }
}
