package top.foxball.foxskinserver.controller

import com.fasterxml.jackson.annotation.JsonProperty
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.*
import org.springframework.web.multipart.MultipartFile
import top.foxball.foxskinserver.security.AuthenticatedUser
import top.foxball.foxskinserver.service.AuthService
import top.foxball.foxskinserver.service.PasskeyService
import top.foxball.foxskinserver.service.PlayerService
import top.foxball.foxskinserver.service.UserService
import top.foxball.foxskinserver.service.TotpService
import top.foxball.foxskinserver.shared.Response
import top.foxball.foxskinserver.shared.ResponseBuilder
import java.time.LocalDateTime
import java.util.*

@RestController
class UserController(
    private val userService: UserService,
    private val playerService: PlayerService,
    private val authService: AuthService,
    private val responseBuilder: ResponseBuilder,
    private val totpService: TotpService,
    private val passkeyService: PasskeyService,
) {
    @GetMapping("/api/users/{id}")
    @PreAuthorize("#id == authentication.principal.userId or hasRole('ADMIN')")
    fun getUser(@PathVariable("id") id: Long): ResponseEntity<Response> {
        data class UserData(
            val id: Long,
            val username: String,
            val email: String
        )
        
        val user = userService.findById(id)
            ?: return responseBuilder.notFound().build()
        val rs = UserData(
            requireNotNull(user.id),
            user.username,
            user.email
        )
        return responseBuilder.ok().data(rs).build()
    }

    @GetMapping("/api/users/by-player")
    @PreAuthorize("hasRole('ADMIN')")
    fun getUserByPlayerName(
        @RequestParam("player_name") playerName: String,
    ): ResponseEntity<Response> {
        data class UserData(
            val id: Long,
            val username: String,
            val email: String,
        )
        
        val player = playerService.getPlayerByName(playerName)
            ?: return responseBuilder.notFound().build()
        val user = userService.findById(player.userId)
            ?: return responseBuilder.notFound().build()
        val rs = UserData(
            requireNotNull(user.id),
            user.username,
            user.email,
        )
        return responseBuilder.ok().data(rs).build()
    }

    /**
     * @api 获取当前登录用户的个人资料
     */
    @GetMapping("/api/users/me")
    fun getMyProfile(
        @AuthenticationPrincipal principal: AuthenticatedUser,
    ): ResponseEntity<Response> {
        data class UserData(
            @param:JsonProperty("user_id")
            val userId: Long,
            val email: String,
            val username: String,
            val nickname: String,
            val locale: String?,
            @param:JsonProperty("avatar_file_id")
            val avatarFileId: UUID?,
            @param:JsonProperty("avatar_url")
            val avatarUrl: String?,
            val score: Int,
            val permission: Int,
            val verified: Boolean,
            @param:JsonProperty("is_dark_mode")
            val isDarkMode: Boolean,
            val ip: String,
            @param:JsonProperty("last_sign_at")
            val lastSignAt: LocalDateTime,
            @param:JsonProperty("register_at")
            val registerAt: LocalDateTime,
        )
        
        val user = userService.findById(principal.userId)
            ?: return responseBuilder.notFound().build()
        val rs = UserData(
            userId = requireNotNull(user.id),
            email = user.email,
            username = user.username,
            nickname = user.nickname,
            locale = user.locale,
            avatarFileId = user.avatarFileId,
            avatarUrl = user.avatarFileId?.let { "/avatar/${requireNotNull(user.id)}" },
            score = user.score,
            permission = user.permission,
            verified = user.verified,
            isDarkMode = user.isDarkMode,
            ip = user.ip,
            lastSignAt = user.lastSignAt,
            registerAt = user.registerAt,
        )
        return responseBuilder.ok().data(rs).build()
    }
    
    /**
     * @api 更新当前登录用户的个人资料
     * @param nickname 昵称，省略表示不修改
     * @param locale 界面语言，传空串表示回退站点默认语言
     * @param isDarkMode 是否启用深色模式，省略表示不修改
     */
    @PatchMapping("/api/users/me")
    fun updateMyProfile(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @RequestParam("nickname", required = false) nickname: String?,
        @RequestParam("locale", required = false) locale: String?,
        @RequestParam("is_dark_mode", required = false) isDarkMode: Boolean?,
    ): ResponseEntity<Response> {
        data class UserData(
            @param:JsonProperty("user_id")
            val userId: Long,
            val email: String,
            val username: String,
            val nickname: String,
            val locale: String?,
            @param:JsonProperty("avatar_file_id")
            val avatarFileId: UUID?,
            @param:JsonProperty("avatar_url")
            val avatarUrl: String?,
            val score: Int,
            val permission: Int,
            val verified: Boolean,
            @param:JsonProperty("is_dark_mode")
            val isDarkMode: Boolean,
            val ip: String,
            @param:JsonProperty("last_sign_at")
            val lastSignAt: LocalDateTime,
            @param:JsonProperty("register_at")
            val registerAt: LocalDateTime,
        )
        
        val user = userService.updateProfile(principal.userId, nickname, locale, isDarkMode)
        val rs = UserData(
            userId = requireNotNull(user.id),
            email = user.email,
            username = user.username,
            nickname = user.nickname,
            locale = user.locale,
            avatarFileId = user.avatarFileId,
            avatarUrl = user.avatarFileId?.let { "/avatar/${requireNotNull(user.id)}" },
            score = user.score,
            permission = user.permission,
            verified = user.verified,
            isDarkMode = user.isDarkMode,
            ip = user.ip,
            lastSignAt = user.lastSignAt,
            registerAt = user.registerAt,
        )
        return responseBuilder.ok().data(rs).build()
    }
    
    /**
     * @api 修改当前登录用户的密码
     * @param currentPassword 当前密码
     * @param newPassword 新密码
     */
    @PostMapping("/api/users/me/password")
    fun changeMyPassword(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @RequestParam("current_password") currentPassword: String,
        @RequestParam("new_password") newPassword: String,
    ): ResponseEntity<Response> {
        data class Response(
            val changed: Boolean,
        )
        
        authService.changePassword(principal.userId, currentPassword, newPassword)
        val rs = Response(true)
        return responseBuilder.ok().data(rs).build()
    }

    @GetMapping("/api/users/me/totp")
    fun getMyTotp(@AuthenticationPrincipal principal: AuthenticatedUser)
    : ResponseEntity<Response> {
        data class TotpData(
            val enabled: Boolean,
            @param:JsonProperty("confirmed_at")
            val confirmedAt: LocalDateTime?,
            @param:JsonProperty("remaining_backup_codes")
            val remainingBackupCodes: Long,
        )
        val status = totpService.status(principal.userId)
        return responseBuilder.ok().data(TotpData(status.enabled, status.confirmedAt, status.remainingBackupCodes)).build()
    }

    @PostMapping("/api/users/me/totp/setup")
    fun setupTotp(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @RequestParam("current_password") currentPassword: String,
    ): ResponseEntity<Response> {
        data class SetupData(
            @param:JsonProperty("otpauth_uri") val otpauthUri: String,
            val secret: String,
        )
        val user = userService.findById(principal.userId)
            ?: return responseBuilder.notFound().build()
        val passwordValid = userService.verifyPassword(principal.userId, currentPassword)
        val setup = totpService.setup(principal.userId, passwordValid, user.email)
        return responseBuilder.ok().data(SetupData(setup.otpauthUri, setup.secret)).build()
    }

    @PostMapping("/api/users/me/totp/confirm")
    fun confirmTotp(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @RequestParam("current_password") currentPassword: String,
        @RequestParam("code") code: String,
    ): ResponseEntity<Response> {
        data class BackupCodesData(
            val enabled: Boolean,
            @param:JsonProperty("backup_codes")
            val backupCodes: List<String>,
        )
        val passwordValid = userService.verifyPassword(principal.userId, currentPassword)
        val backupCodes = totpService.confirm(principal.userId, passwordValid, code)
        return responseBuilder.ok().data(BackupCodesData(true, backupCodes)).build()
    }

    @PostMapping("/api/users/me/totp/disable")
    fun disableTotp(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @RequestParam("current_password") currentPassword: String,
        @RequestParam("code") code: String,
    ): ResponseEntity<Response> {
        data class DisabledData(val enabled: Boolean)
        val passwordValid = userService.verifyPassword(principal.userId, currentPassword)
        totpService.disable(principal.userId, passwordValid, code)
        return responseBuilder.ok().data(DisabledData(false)).build()
    }

    @PostMapping("/api/users/me/totp/backup-codes/regenerate")
    fun regenerateTotpBackupCodes(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @RequestParam("current_password") currentPassword: String,
        @RequestParam("code") code: String,
    ): ResponseEntity<Response> {
        data class BackupCodesData(
            @param:JsonProperty("backup_codes")
            val backupCodes: List<String>,
        )
        val passwordValid = userService.verifyPassword(principal.userId, currentPassword)
        val backupCodes = totpService.regenerateBackupCodes(principal.userId, passwordValid, code)
        return responseBuilder.ok().data(BackupCodesData(backupCodes)).build()
    }
    
    /** 当前用户登记的通行密钥列表。 */
    @GetMapping("/api/users/me/passkeys")
    fun getMyPasskeys(@AuthenticationPrincipal principal: AuthenticatedUser): ResponseEntity<Response> {
        data class PasskeyData(
            val id: Long,
            val name: String,
            @param:JsonProperty("created_at")
            val createdAt: LocalDateTime,
            @param:JsonProperty("last_used_at")
            val lastUsedAt: LocalDateTime?,
            @param:JsonProperty("backup_eligible")
            val backupEligible: Boolean,
            @param:JsonProperty("backup_state")
            val backupState: Boolean,
        )
        val rs = passkeyService.listPasskeys(principal.userId).map {
            PasskeyData(
                requireNotNull(it.id),
                it.name,
                it.createdAt,
                it.lastUsedAt,
                it.backupEligible,
                it.backupState,
            )
        }
        return responseBuilder.ok().data(rs).build()
    }

    /**
     * @api 开始登记一条通行密钥：换取调起认证器所需的参数
     * @param currentPassword 当前密码，防止被劫持的会话直接登记
     * @param code 两步验证码，账号已启用两步验证时必填
     * @param name 通行密钥名称，省略时由服务端生成
     */
    @PostMapping("/api/users/me/passkeys/options")
    fun issuePasskeyCreationOptions(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @RequestParam("current_password") currentPassword: String,
        @RequestParam("code", required = false) code: String?,
        @RequestParam("name", required = false) name: String?,
    ): ResponseEntity<Response> {
        data class UserData(val id: String, val name: String, @param:JsonProperty("display_name") val displayName: String)
        data class PublicKeyCredentialParamData(val type: String, val alg: Long)
        data class CredentialDescriptorData(
            val type: String,
            val id: String,
            val transports: List<String>,
        )
        data class AuthenticatorSelectionData(
            @param:JsonProperty("resident_key")
            val residentKey: String,
            @param:JsonProperty("user_verification")
            val userVerification: String,
        )
        data class PublicKeyData(
            val challenge: String,
            @param:JsonProperty("rp_id")
            val rpId: String,
            @param:JsonProperty("rp_name")
            val rpName: String,
            val user: UserData,
            @param:JsonProperty("pub_key_cred_params")
            val pubKeyCredParams: List<PublicKeyCredentialParamData>,
            val timeout: Long,
            @param:JsonProperty("exclude_credentials")
            val excludeCredentials: List<CredentialDescriptorData>,
            @param:JsonProperty("authenticator_selection")
            val authenticatorSelection: AuthenticatorSelectionData,
            val attestation: String,
        )
        data class Response(
            @param:JsonProperty("challenge_id")
            val challengeId: String,
            @param:JsonProperty("public_key")
            val publicKey: PublicKeyData,
        )

        val user = userService.findById(principal.userId)
            ?: return responseBuilder.notFound().build()
        val options = passkeyService.issueCreationOptions(principal.userId, currentPassword, code, name)
        val rs = Response(
            options.challengeId,
            PublicKeyData(
                challenge = options.challenge,
                rpId = options.rpId,
                rpName = options.rpName,
                user = UserData(options.userHandle, user.email, user.nickname),
                pubKeyCredParams = options.algorithms.map { PublicKeyCredentialParamData("public-key", it) },
                timeout = options.timeoutMillis,
                excludeCredentials = options.excludeCredentials.map {
                    CredentialDescriptorData("public-key", it.id, it.transports.orEmpty())
                },
                authenticatorSelection = AuthenticatorSelectionData(options.residentKey, options.userVerification),
                attestation = options.attestation,
            ),
        )
        return responseBuilder.ok().data(rs).build()
    }

    /**
     * @api 完成登记：提交认证器生成的凭据
     * @param name 通行密钥名称，省略时沿用开始登记时的名称或由服务端生成
     */
    @PostMapping("/api/users/me/passkeys/verify")
    fun verifyPasskeyRegistration(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @RequestParam("challenge_id") challengeId: String,
        @RequestParam("credential_id") credentialId: String,
        @RequestParam("client_data_json") clientDataJson: String,
        @RequestParam("attestation_object") attestationObject: String,
        @RequestParam("authenticator_data") authenticatorData: String,
        @RequestParam("transports", required = false) transports: String?,
        @RequestParam("name", required = false) name: String?,
        @RequestHeader(value = "Origin", required = false) origin: String?,
    ): ResponseEntity<Response> {
        data class PasskeyData(
            val id: Long,
            val name: String,
            @param:JsonProperty("created_at")
            val createdAt: LocalDateTime,
            @param:JsonProperty("last_used_at")
            val lastUsedAt: LocalDateTime?,
            @param:JsonProperty("backup_eligible")
            val backupEligible: Boolean,
            @param:JsonProperty("backup_state")
            val backupState: Boolean,
        )
        val passkey = passkeyService.registerPasskey(
            principal.userId,
            challengeId,
            credentialId,
            clientDataJson,
            attestationObject,
            authenticatorData,
            transports,
            name,
            origin,
        )
        val rs = PasskeyData(
            requireNotNull(passkey.id),
            passkey.name,
            passkey.createdAt,
            passkey.lastUsedAt,
            passkey.backupEligible,
            passkey.backupState,
        )
        return responseBuilder.created().data(rs).build()
    }

    /** 删除当前用户的一条通行密钥。 */
    @DeleteMapping("/api/users/me/passkeys/{id}")
    fun deleteMyPasskey(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @PathVariable("id") id: Long,
    ): ResponseEntity<Response> {
        data class Response(
            val removed: Boolean,
        )

        if (!passkeyService.deletePasskey(principal.userId, id)) return responseBuilder.notFound().build()
        val rs = Response(true)
        return responseBuilder.ok().data(rs).build()
    }

    /**
     * @api 上传并替换当前用户头像
     * @param file 图片文件，需为可解码格式，边长 16-1024 像素且不超过 2MB
     */
    @PostMapping("/api/users/me/avatar", consumes = [MediaType.MULTIPART_FORM_DATA_VALUE])
    fun uploadAvatar(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @RequestPart("file") file: MultipartFile,
    ): ResponseEntity<Response> {
        data class AvatarData(
            @param:JsonProperty("avatar_file_id")
            val avatarFileId: UUID,
            @param:JsonProperty("avatar_url")
            val avatarUrl: String,
        )
        
        val user = userService.replaceAvatar(principal.userId, file)
        val rs = AvatarData(
            avatarFileId = requireNotNull(user.avatarFileId),
            avatarUrl = "/avatar/${requireNotNull(user.id)}",
        )
        return responseBuilder.ok().data(rs).build()
    }
    
    /**
     * @api 移除当前用户头像
     */
    @DeleteMapping("/api/users/me/avatar")
    fun deleteAvatar(
        @AuthenticationPrincipal principal: AuthenticatedUser,
    ): ResponseEntity<Response> {
        data class Response(
            val removed: Boolean,
        )
        
        if (!userService.removeAvatar(principal.userId)) return responseBuilder.notFound().build()
        val rs = Response(true)
        return responseBuilder.ok().data(rs).build()
    }
}
