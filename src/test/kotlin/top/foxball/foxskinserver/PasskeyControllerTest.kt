package top.foxball.foxskinserver

import org.hamcrest.Matchers.containsString
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.ArgumentMatchers.anyString
import org.mockito.ArgumentMatchers.nullable
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.header
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import tools.jackson.core.type.TypeReference
import tools.jackson.databind.ObjectMapper
import tools.jackson.databind.json.JsonMapper
import tools.jackson.module.kotlin.KotlinModule
import top.foxball.foxskinserver.config.JwtProperties
import top.foxball.foxskinserver.controller.AuthController
import top.foxball.foxskinserver.controller.UserController
import top.foxball.foxskinserver.entity.jdbc.User
import top.foxball.foxskinserver.entity.jdbc.UserPasskey
import top.foxball.foxskinserver.handler.GlobalExceptionHandler
import top.foxball.foxskinserver.handler.UsernameOrPasswordErrorException
import top.foxball.foxskinserver.handler.VerificationCodeRateLimitException
import top.foxball.foxskinserver.security.AuthenticatedUser
import top.foxball.foxskinserver.service.AuthService
import top.foxball.foxskinserver.service.IssuedTokens
import top.foxball.foxskinserver.service.LoginResult
import top.foxball.foxskinserver.service.PasskeyCredentialDescriptor
import top.foxball.foxskinserver.service.PasskeyCreationOptions
import top.foxball.foxskinserver.service.PasskeyLoginOptions
import top.foxball.foxskinserver.service.PasskeyService
import top.foxball.foxskinserver.service.PlayerService
import top.foxball.foxskinserver.service.TotpService
import top.foxball.foxskinserver.service.UserService
import top.foxball.foxskinserver.shared.Response
import top.foxball.foxskinserver.shared.ResponseBuilder
import java.time.LocalDateTime

/** 通行密钥接口的对外形态：字段名、状态码与刷新 Cookie 都要与契约一致。 */
class PasskeyControllerTest {
    private val authService = mock(AuthService::class.java)
    private val userService = mock(UserService::class.java)
    private val passkeyService = mock(PasskeyService::class.java)
    private val responseBuilder = ResponseBuilder()
    private val objectMapper: ObjectMapper = JsonMapper.builder().addModule(KotlinModule.Builder().build()).build()
    private val mockMvc: MockMvc = MockMvcBuilders.standaloneSetup(
        AuthController(authService, userService, passkeyService, responseBuilder, JwtProperties()),
    ).setControllerAdvice(GlobalExceptionHandler()).build()
    private val userController = UserController(
        userService,
        mock(PlayerService::class.java),
        authService,
        responseBuilder,
        mock(TotpService::class.java),
        passkeyService,
    )
    private val principal = AuthenticatedUser(
        userId = USER_ID,
        email = "alice@example.com",
        loginUsername = "alice",
        nickname = "Alice",
        permission = User.NORMAL,
        verified = true,
    )

    @Test
    fun `login options expose snake_case public key fields`() {
        `when`(passkeyService.issueLoginOptions()).thenReturn(
            PasskeyLoginOptions("challenge-id", "challenge", "localhost", 300_000, "preferred")
        )

        mockMvc.perform(post("/api/auth/login/passkey/options"))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.status").value(200))
            .andExpect(jsonPath("$.data.challenge_id").value("challenge-id"))
            .andExpect(jsonPath("$.data.public_key.challenge").value("challenge"))
            .andExpect(jsonPath("$.data.public_key.rp_id").value("localhost"))
            .andExpect(jsonPath("$.data.public_key.timeout").value(300_000))
            .andExpect(jsonPath("$.data.public_key.user_verification").value("preferred"))
            .andExpect(jsonPath("$.data.public_key.allow_credentials").doesNotExist())
    }

    @Test
    fun `login verify returns tokens and sets the refresh cookie`() {
        `when`(passkeyService.loginWithPasskey(
            "challenge-id", "credential-id", "client-data", "auth-data", "signature", "user-handle", ORIGIN, "127.0.0.1",
        )).thenReturn(LoginResult.Authenticated(IssuedTokens("access-token", "refresh-token", 1800)))

        mockMvc.perform(
            post("/api/auth/login/passkey/verify")
                .header("Origin", ORIGIN)
                .param("challenge_id", "challenge-id")
                .param("credential_id", "credential-id")
                .param("client_data_json", "client-data")
                .param("authenticator_data", "auth-data")
                .param("signature", "signature")
                .param("user_handle", "user-handle")
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.data.access_token").value("access-token"))
            .andExpect(jsonPath("$.data.refresh_token").value("refresh-token"))
            .andExpect(jsonPath("$.data.expires_in").value(1800))
            .andExpect(jsonPath("$.data.requires_totp").doesNotExist())
            .andExpect(header().string("Set-Cookie", containsString("refresh_token=refresh-token")))
    }

    @Test
    fun `login verify returns totp challenge without tokens or cookie`() {
        `when`(passkeyService.loginWithPasskey(
            anyString(), anyString(), anyString(), anyString(), anyString(), nullable(String::class.java), nullable(String::class.java), anyString(),
        ))
            .thenReturn(LoginResult.TotpRequired("totp-challenge", 300))

        val response = mockMvc.perform(
            post("/api/auth/login/passkey/verify")
                .param("challenge_id", "challenge-id")
                .param("credential_id", "credential-id")
                .param("client_data_json", "client-data")
                .param("authenticator_data", "auth-data")
                .param("signature", "signature")
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.data.requires_totp").value(true))
            .andExpect(jsonPath("$.data.challenge_token").value("totp-challenge"))
            .andExpect(jsonPath("$.data.expires_in").value(300))
            .andExpect(jsonPath("$.data.access_token").doesNotExist())
            .andReturn().response

        assertNull(response.getHeader("Set-Cookie"))
    }

    @Test
    fun `login verify failures look like a wrong password`() {
        `when`(passkeyService.loginWithPasskey(
            anyString(), anyString(), anyString(), anyString(), anyString(), nullable(String::class.java), nullable(String::class.java), anyString(),
        ))
            .thenThrow(UsernameOrPasswordErrorException())

        mockMvc.perform(
            post("/api/auth/login/passkey/verify")
                .param("challenge_id", "challenge-id")
                .param("credential_id", "credential-id")
                .param("client_data_json", "client-data")
                .param("authenticator_data", "auth-data")
                .param("signature", "signature")
        )
            .andExpect(status().isUnauthorized)
            .andExpect(jsonPath("$.status").value(401))
            .andExpect(jsonPath("$.message").value("用户名或密码错误"))
            .andExpect(jsonPath("$.data.access_token").doesNotExist())
    }

    @Test
    fun `login verify reports rate limit as too many requests`() {
        `when`(passkeyService.loginWithPasskey(
            anyString(), anyString(), anyString(), anyString(), anyString(), nullable(String::class.java), nullable(String::class.java), anyString(),
        ))
            .thenThrow(VerificationCodeRateLimitException("登录尝试过于频繁，请稍后再试"))

        mockMvc.perform(
            post("/api/auth/login/passkey/verify")
                .param("challenge_id", "challenge-id")
                .param("credential_id", "credential-id")
                .param("client_data_json", "client-data")
                .param("authenticator_data", "auth-data")
                .param("signature", "signature")
        )
            .andExpect(status().isTooManyRequests)
            .andExpect(jsonPath("$.message").value("登录尝试过于频繁，请稍后再试"))
    }

    @Test
    fun `creation options expose snake_case fields for navigator credentials create`() {
        `when`(userService.findById(USER_ID)).thenReturn(user())
        `when`(passkeyService.issueCreationOptions(USER_ID, "password", "123456", "钥匙"))
            .thenReturn(
                PasskeyCreationOptions(
                    challengeId = "challenge-id",
                    challenge = "challenge",
                    rpId = "localhost",
                    rpName = "FoxSkin",
                    userHandle = "user-handle",
                    algorithms = listOf(-7L, -257L),
                    excludeCredentials = listOf(
                        PasskeyCredentialDescriptor("cred-1", listOf("internal")),
                        PasskeyCredentialDescriptor("cred-2", null),
                    ),
                    timeoutMillis = 300_000,
                    residentKey = "required",
                    userVerification = "preferred",
                    attestation = "none",
                )
            )

        val response = userController.issuePasskeyCreationOptions(principal, "password", "123456", "钥匙")
        val data = data(response) as Map<*, *>
        val publicKey = data["public_key"] as Map<*, *>

        assertEquals(200, response.statusCode.value())
        assertEquals("challenge-id", data["challenge_id"])
        assertEquals("challenge", publicKey["challenge"])
        assertEquals("localhost", publicKey["rp_id"])
        assertEquals("FoxSkin", publicKey["rp_name"])
        assertEquals(300_000L, publicKey["timeout"])
        assertEquals("none", publicKey["attestation"])
        assertEquals(
            mapOf("id" to "user-handle", "name" to "alice@example.com", "display_name" to "Alice"),
            publicKey["user"],
        )
        assertEquals(
            listOf(mapOf("type" to "public-key", "alg" to -7L), mapOf("type" to "public-key", "alg" to -257L)),
            publicKey["pub_key_cred_params"],
        )
        assertEquals(
            listOf(
                mapOf("type" to "public-key", "id" to "cred-1", "transports" to listOf("internal")),
                mapOf("type" to "public-key", "id" to "cred-2", "transports" to emptyList<String>()),
            ),
            publicKey["exclude_credentials"],
        )
        assertEquals(
            mapOf("resident_key" to "required", "user_verification" to "preferred"),
            publicKey["authenticator_selection"],
        )
    }

    @Test
    fun `creation options pass optional inputs through to the service`() {
        `when`(userService.findById(USER_ID)).thenReturn(user())
        `when`(passkeyService.issueCreationOptions(USER_ID, "password", null, null)).thenReturn(
            PasskeyCreationOptions(
                "challenge-id", "challenge", "localhost", "FoxSkin", "user-handle",
                listOf(-7L), emptyList(), 300_000, "required", "preferred", "none",
            )
        )

        val response = userController.issuePasskeyCreationOptions(principal, "password", null, null)
        val publicKey = data(response) as Map<*, *>

        assertEquals(200, response.statusCode.value())
        assertEquals(emptyList<Any?>(), (publicKey["public_key"] as Map<*, *>)["exclude_credentials"])
    }

    @Test
    fun `registration verify responds with created status and the record`() {
        `when`(
            passkeyService.registerPasskey(
                USER_ID, "challenge-id", "credential-id", "client-data", "attestation", "auth-data", "usb,nfc", "钥匙", ORIGIN,
            )
        ).thenReturn(passkey())
        val response = userController.verifyPasskeyRegistration(
            principal, "challenge-id", "credential-id", "client-data", "attestation", "auth-data", "usb,nfc", "钥匙", ORIGIN,
        )
        val data = data(response) as Map<*, *>

        assertEquals(201, response.statusCode.value())
        assertEquals(3L, data["id"])
        assertEquals("钥匙", data["name"])
        assertTrue(data["created_at"] is String)
        assertEquals("2026-12-14T10:20:05", data["created_at"])
        assertNull(data["last_used_at"])
        assertEquals(true, data["backup_eligible"])
        assertEquals(false, data["backup_state"])
    }

    @Test
    fun `passkey list exposes snake_case record fields`() {
        `when`(passkeyService.listPasskeys(USER_ID)).thenReturn(listOf(passkey()))

        val data = data(userController.getMyPasskeys(principal)) as List<*>

        assertEquals(1, data.size)
        assertEquals(
            mapOf(
                "id" to 3L,
                "name" to "钥匙",
                "created_at" to "2026-12-14T10:20:05",
                "last_used_at" to null,
                "backup_eligible" to true,
                "backup_state" to false,
            ),
            data.single(),
        )
    }

    @Test
    fun `delete returns removed flag or not found`() {
        `when`(passkeyService.deletePasskey(USER_ID, 3L)).thenReturn(true, false)

        val removed = userController.deleteMyPasskey(principal, 3L)
        val missing = userController.deleteMyPasskey(principal, 3L)

        assertEquals(200, removed.statusCode.value())
        assertEquals(mapOf("removed" to true), data(removed) as Map<*, *>)
        assertEquals(404, missing.statusCode.value())
        assertTrue((data(missing) as Map<*, *>).isEmpty())
    }

    private fun user() = User(
        id = USER_ID,
        email = "alice@example.com",
        password = "hash",
        username = "alice",
        nickname = "Alice",
    )

    private fun passkey() = UserPasskey(
        id = 3L,
        userId = USER_ID,
        name = "钥匙",
        backupEligible = true,
        createdAt = LocalDateTime.of(2026, 12, 14, 10, 20, 5),
    )

    /** 按线上的 JSON 形态读取响应：序列化后再解析，字段名即前端实际收到的名字。 */
    private fun data(response: org.springframework.http.ResponseEntity<Response>): Any? =
        objectMapper.convertValue(response.body, object : TypeReference<Map<String, Any?>>() {})["data"]

    private companion object {
        const val USER_ID = 7L
        const val ORIGIN = "http://localhost:7048"
    }
}
