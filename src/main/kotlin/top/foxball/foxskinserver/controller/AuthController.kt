package top.foxball.foxskinserver.controller

import com.fasterxml.jackson.annotation.JsonProperty
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.http.ResponseCookie
import org.springframework.http.ResponseEntity
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import top.foxball.foxskinserver.config.JwtProperties
import top.foxball.foxskinserver.security.AuthenticatedUser
import top.foxball.foxskinserver.service.AuthService
import top.foxball.foxskinserver.service.LoginResult
import top.foxball.foxskinserver.service.PasskeyService
import top.foxball.foxskinserver.service.UserService
import top.foxball.foxskinserver.shared.Response
import top.foxball.foxskinserver.shared.ResponseBuilder

@RestController
class AuthController(
    private val authService: AuthService,
    private val userService: UserService,
    private val passkeyService: PasskeyService,
    private val responseBuilder: ResponseBuilder,
    private val jwtProperties: JwtProperties,
) {
    @PostMapping("/api/auth/login")
    fun login(
        @RequestParam("username", required = false) username: String?,
        @RequestParam("email", required = false) email: String?,
        @RequestParam("password") password: String,
        response: HttpServletResponse
    ): ResponseEntity<Response> {
        data class TokenData(
            @param:JsonProperty("access_token") val accessToken: String,
            @param:JsonProperty("refresh_token") val refreshToken: String,
            @param:JsonProperty("expires_in") val expiresIn: Long,
        )
        
        val identifier = username?.takeIf { it.isNotBlank() } ?: email ?: ""
        return when (val result = authService.login(identifier, password)) {
            is top.foxball.foxskinserver.service.LoginResult.Authenticated -> {
                val tokens = result.tokens
                response.addHeader("Set-Cookie", refreshCookie(tokens.refreshToken).toString())
                responseBuilder.ok().data(TokenData(tokens.accessToken, tokens.refreshToken, tokens.expiresIn)).build()
            }
            is top.foxball.foxskinserver.service.LoginResult.TotpRequired -> {
                data class TotpChallengeData(
                    @param:JsonProperty("requires_totp") val requiresTotp: Boolean,
                    @param:JsonProperty("challenge_token") val challengeToken: String,
                    @param:JsonProperty("expires_in") val expiresIn: Long,
                )
                responseBuilder.ok().data(TotpChallengeData(true, result.challengeToken, result.expiresIn)).build()
            }
        }
    }

    @PostMapping("/api/auth/login/totp")
    fun loginTotp(
        request: HttpServletRequest,
        @RequestParam("challenge_token") challengeToken: String,
        @RequestParam("code") code: String,
        response: HttpServletResponse,
    ): ResponseEntity<Response> {
        data class TokenData(
            @param:JsonProperty("access_token") val accessToken: String,
            @param:JsonProperty("refresh_token") val refreshToken: String,
            @param:JsonProperty("expires_in") val expiresIn: Long,
        )
        val tokens = authService.loginTotp(challengeToken, code, request.remoteAddr ?: "unknown")
        response.addHeader("Set-Cookie", refreshCookie(tokens.refreshToken).toString())
        return responseBuilder.ok().data(TokenData(tokens.accessToken, tokens.refreshToken, tokens.expiresIn)).build()
    }
    
    /** 通行密钥登录第一步：换取调起认证器所需的挑战，不需要用户名。 */
    @PostMapping("/api/auth/login/passkey/options")
    fun passkeyLoginOptions(): ResponseEntity<Response> {
        data class PublicKeyData(
            val challenge: String,
            @param:JsonProperty("rp_id") val rpId: String,
            val timeout: Long,
            @param:JsonProperty("user_verification") val userVerification: String,
        )
        data class Response(
            @param:JsonProperty("challenge_id") val challengeId: String,
            @param:JsonProperty("public_key") val publicKey: PublicKeyData,
        )

        val options = passkeyService.issueLoginOptions()
        val rs = Response(
            options.challengeId,
            PublicKeyData(options.challenge, options.rpId, options.timeoutMillis, options.userVerification),
        )
        return responseBuilder.ok().data(rs).build()
    }

    /** 通行密钥登录第二步：用登录断言换取令牌；启用了两步验证的账号在这里得到两步验证挑战。 */
    @PostMapping("/api/auth/login/passkey/verify")
    fun passkeyLoginVerify(
        request: HttpServletRequest,
        response: HttpServletResponse,
        @RequestParam("challenge_id") challengeId: String,
        @RequestParam("credential_id") credentialId: String,
        @RequestParam("client_data_json") clientDataJson: String,
        @RequestParam("authenticator_data") authenticatorData: String,
        @RequestParam("signature") signature: String,
        @RequestParam("user_handle", required = false) userHandle: String?,
        @RequestHeader(value = "Origin", required = false) origin: String?,
    ): ResponseEntity<Response> {
        return when (
            val result = passkeyService.loginWithPasskey(
                challengeId,
                credentialId,
                clientDataJson,
                authenticatorData,
                signature,
                userHandle,
                origin,
                request.remoteAddr ?: "unknown",
            )
        ) {
            is LoginResult.Authenticated -> {
                data class TokenData(
                    @param:JsonProperty("access_token") val accessToken: String,
                    @param:JsonProperty("refresh_token") val refreshToken: String,
                    @param:JsonProperty("expires_in") val expiresIn: Long,
                )
                val tokens = result.tokens
                response.addHeader("Set-Cookie", refreshCookie(tokens.refreshToken).toString())
                val rs = TokenData(tokens.accessToken, tokens.refreshToken, tokens.expiresIn)
                responseBuilder.ok().data(rs).build()
            }
            is LoginResult.TotpRequired -> {
                data class TotpChallengeData(
                    @param:JsonProperty("requires_totp") val requiresTotp: Boolean,
                    @param:JsonProperty("challenge_token") val challengeToken: String,
                    @param:JsonProperty("expires_in") val expiresIn: Long,
                )
                val rs = TotpChallengeData(true, result.challengeToken, result.expiresIn)
                responseBuilder.ok().data(rs).build()
            }
        }
    }

    @PostMapping("/api/auth/register")
    fun register(
        @RequestParam("email") email: String,
        @RequestParam("username") username: String,
        @RequestParam("password") password: String,
        @RequestParam("nickname", required = false) nickname: String?,
        response: HttpServletResponse
    ): ResponseEntity<Response> {
        data class TokenData(
            @param:JsonProperty("access_token") val accessToken: String,
            @param:JsonProperty("refresh_token") val refreshToken: String,
            @param:JsonProperty("expires_in") val expiresIn: Long,
        )
        
        val user = userService.register(email, username, password, nickname)
        // 与登录一致：注册完成即签发令牌，省去一次重复输入；改密/封禁等既有吊销机制同样覆盖该会话。
        val tokens = authService.issue(AuthenticatedUser.from(user))
        response.addHeader("Set-Cookie", refreshCookie(tokens.refreshToken).toString())
        return responseBuilder.created().data(TokenData(tokens.accessToken, tokens.refreshToken, tokens.expiresIn))
            .build()
    }
    
    @PostMapping("/api/auth/refresh")
    fun refresh(
        request: HttpServletRequest,
        @RequestParam("refresh_token", required = false) refreshToken: String?,
        response: HttpServletResponse
    ): ResponseEntity<Response> {
        data class TokenData(
            @param:JsonProperty("access_token") val accessToken: String,
            @param:JsonProperty("refresh_token") val refreshToken: String,
            @param:JsonProperty("expires_in") val expiresIn: Long,
        )
        
        val cookieToken = request.cookies?.firstOrNull { it.name == jwtProperties.refresh.cookie.name }?.value
        val tokens = authService.refresh(cookieToken ?: refreshToken ?: "")
        response.addHeader("Set-Cookie", refreshCookie(tokens.refreshToken).toString())
        return responseBuilder.ok().data(TokenData(tokens.accessToken, tokens.refreshToken, tokens.expiresIn)).build()
    }
    
    @PostMapping("/api/auth/logout")
    fun logout(
        request: HttpServletRequest,
        @RequestParam("refresh_token", required = false) refreshToken: String?,
        response: HttpServletResponse
    ): ResponseEntity<Response> {
        val cookieToken = request.cookies?.firstOrNull { it.name == jwtProperties.refresh.cookie.name }?.value
        authService.revoke(cookieToken ?: refreshToken)
        response.addHeader("Set-Cookie", refreshCookie("", 0).toString())
        return responseBuilder.ok().build()
    }
    
    @org.springframework.web.bind.annotation.GetMapping("/api/auth/me")
    fun me(@AuthenticationPrincipal principal: AuthenticatedUser): ResponseEntity<Response> {
        data class UserData(
            @param:JsonProperty("user_id") val userId: Long,
            val email: String,
            val username: String,
            val nickname: String,
            val permission: Int,
            val verified: Boolean,
        )
        return responseBuilder.ok().data(
            UserData(
                principal.userId,
                principal.email,
                principal.loginUsername,
                principal.nickname,
                principal.permission,
                principal.verified
            )
        ).build()
    }
    
    private fun refreshCookie(token: String, maxAgeOverride: Long? = null): ResponseCookie {
        val config = jwtProperties.refresh.cookie
        val builder =
            ResponseCookie.from(config.name, token).httpOnly(config.httpOnly).secure(config.secure).path(config.path)
                .sameSite(config.sameSite).maxAge(maxAgeOverride ?: jwtProperties.refresh.ttlSeconds)
        if (config.domain.isNotBlank()) builder.domain(config.domain)
        return builder.build()
    }
}
