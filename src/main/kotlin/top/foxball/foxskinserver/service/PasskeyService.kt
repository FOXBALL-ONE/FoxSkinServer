package top.foxball.foxskinserver.service

import com.webauthn4j.WebAuthnManager
import com.webauthn4j.converter.AttestationObjectConverter
import com.webauthn4j.converter.util.ObjectConverter
import com.webauthn4j.credential.CredentialRecordImpl
import com.webauthn4j.data.AuthenticationParameters
import com.webauthn4j.data.AuthenticationRequest
import com.webauthn4j.data.PublicKeyCredentialParameters
import com.webauthn4j.data.PublicKeyCredentialType
import com.webauthn4j.data.RegistrationParameters
import com.webauthn4j.data.RegistrationRequest
import com.webauthn4j.data.attestation.authenticator.AAGUID
import com.webauthn4j.data.attestation.authenticator.AttestedCredentialData
import com.webauthn4j.data.attestation.authenticator.COSEKey
import com.webauthn4j.data.attestation.statement.COSEAlgorithmIdentifier
import com.webauthn4j.data.client.Origin
import com.webauthn4j.data.client.challenge.DefaultChallenge
import com.webauthn4j.server.ServerProperty
import com.webauthn4j.util.exception.WebAuthnException
import org.slf4j.LoggerFactory
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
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
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.LocalDateTime
import java.util.Base64

/** 登录时交给浏览器调起 `navigator.credentials.get` 的参数；二进制字段已编码为 base64url。 */
data class PasskeyLoginOptions(
    val challengeId: String,
    val challenge: String,
    val rpId: String,
    val timeoutMillis: Long,
    val userVerification: String,
)

/** 注册参数里 `exclude_credentials` 的一项。 */
data class PasskeyCredentialDescriptor(val id: String, val transports: List<String>?)

/** 注册时交给浏览器调起 `navigator.credentials.create` 的参数；二进制字段已编码为 base64url。 */
data class PasskeyCreationOptions(
    val challengeId: String,
    val challenge: String,
    val rpId: String,
    val rpName: String,
    val userHandle: String,
    /** 允许的公钥算法（COSE 算法标识）。 */
    val algorithms: List<Long>,
    val excludeCredentials: List<PasskeyCredentialDescriptor>,
    val timeoutMillis: Long,
    val residentKey: String,
    val userVerification: String,
    val attestation: String,
)

/**
 * 通行密钥（Passkey / WebAuthn）的签发与校验。
 *
 * 注册响应和登录断言都交给 webauthn4j 校验（挑战、来源、信赖方、标志位、签名和签名计数）。
 * 本项目是无状态的 JWT 认证，因此不引入 Spring Security 的 WebAuthn 过滤器。
 */
@Service
class PasskeyService(
    private val properties: WebAuthnProperties,
    private val passkeyRepository: UserPasskeyRepository,
    private val userRepository: UserRepository,
    private val userService: UserService,
    private val challengeStore: PasskeyChallengeStore,
    private val totpService: TotpService,
    private val rateLimiter: TotpLoginRateLimiter,
    private val authService: AuthService,
) {
    private val webAuthnManager = WebAuthnManager.createNonStrictWebAuthnManager()
    private val objectConverter = ObjectConverter()
    private val attestationObjectConverter = AttestationObjectConverter(objectConverter)
    private val random = SecureRandom()
    private val encoder = Base64.getUrlEncoder().withoutPadding()
    private val decoder = Base64.getUrlDecoder()
    private val log = LoggerFactory.getLogger(PasskeyService::class.java)

    /** 注册参数对外公布的算法，同时也是校验注册响应时允许的算法列表。 */
    private val publicKeyParameters = listOf(
        PublicKeyCredentialParameters(PublicKeyCredentialType.PUBLIC_KEY, COSEAlgorithmIdentifier.ES256),
        PublicKeyCredentialParameters(PublicKeyCredentialType.PUBLIC_KEY, COSEAlgorithmIdentifier.RS256),
    )

    init {
        require(properties.rpId.isNotBlank()) { "WebAuthn 信赖方标识不能为空" }
        require(properties.origins.any { it.isNotBlank() }) { "WebAuthn 允许的来源不能为空" }
        require(properties.challengeTtlSeconds > 0) { "WebAuthn 挑战 TTL 必须为正数" }
        require(properties.maxPasskeysPerUser > 0) { "通行密钥数量上限必须为正数" }
    }

    /** 生成登录挑战。登录使用可发现凭据，不需要用户名，因此不返回 `allow_credentials`。 */
    fun issueLoginOptions(): PasskeyLoginOptions {
        val challenge = newChallenge()
        val challengeId = challengeStore.issue(PasskeyChallengeStore.Challenge(challenge))
        return PasskeyLoginOptions(
            challengeId = challengeId,
            challenge = encoder.encodeToString(challenge),
            rpId = properties.rpId,
            timeoutMillis = timeoutMillis(),
            userVerification = USER_VERIFICATION_PREFERRED,
        )
    }

    /**
     * 用通行密钥完成登录中“证明身份”的这一步，成功后的走向与密码登录一致：
     * 未启用两步验证时直接签发令牌，已启用时返回两步验证挑战。
     *
     * 挑战不存在或过期、来源不允许、凭据未知、断言无效、账号被封禁，一律抛出与密码错误相同的异常，
     * 不向调用方区分原因。
     */
    @Transactional
    fun loginWithPasskey(
        challengeId: String,
        credentialId: String,
        clientDataJson: String,
        authenticatorData: String,
        signature: String,
        userHandle: String?,
        origin: String?,
        clientAddress: String,
    ): LoginResult {
        val challenge = challengeStore.consume(challengeId)
        val expectedOrigin = allowedOrigin(origin)
        // 注册挑战不能挪用来登录；来源不从 Host 推导，只认白名单里的 Origin 请求头。
        if (challenge == null || challenge.userId != null || expectedOrigin == null) throw UsernameOrPasswordErrorException()
        val credentialIdBytes = decode(credentialId) ?: throw UsernameOrPasswordErrorException()
        val passkey = passkeyRepository.findByCredentialId(credentialIdBytes) ?: throw UsernameOrPasswordErrorException()
        if (!rateLimiter.tryAcquire(passkey.userId, clientAddress)) {
            throw VerificationCodeRateLimitException("登录尝试过于频繁，请稍后再试")
        }
        val userHandleBytes = userHandle?.let { decode(it) ?: throw UsernameOrPasswordErrorException() }
        // 校验库不比对用户句柄，这一步由调用方负责：句柄与登记时不一致即视为凭据混淆。
        if (userHandleBytes != null && !MessageDigest.isEqual(userHandleBytes, passkey.userHandle)) {
            throw UsernameOrPasswordErrorException()
        }
        val authenticator = try {
            webAuthnManager.verify(
                AuthenticationRequest(
                    credentialIdBytes,
                    userHandleBytes,
                    decode(authenticatorData) ?: throw UsernameOrPasswordErrorException(),
                    decode(clientDataJson) ?: throw UsernameOrPasswordErrorException(),
                    decode(signature) ?: throw UsernameOrPasswordErrorException(),
                ),
                AuthenticationParameters(
                    serverProperty(expectedOrigin, challenge.challenge),
                    // 把已登记的签名计数、备份标志和公钥一并交给校验器，用来发现计数器回退和备份状态异常。
                    CredentialRecordImpl(
                        null,
                        passkey.uvInitialized,
                        passkey.backupEligible,
                        passkey.backupState,
                        passkey.signCount,
                        AttestedCredentialData(
                            AAGUID.ZERO,
                            passkey.credentialId,
                            objectConverter.cborMapper.readValue(passkey.publicKey, COSEKey::class.java),
                        ),
                        null,
                        null,
                        null,
                        null,
                    ),
                    listOf(credentialIdBytes),
                    USER_VERIFICATION_REQUIRED,
                    USER_PRESENCE_REQUIRED,
                ),
            ).authenticatorData
        } catch (ex: RuntimeException) {
            // 除 WebAuthnException 外，畸形报文的解析失败也按验证失败处理。
            log.info("通行密钥登录验证失败: user_id={}, reason={}", passkey.userId, failureReason(ex))
            throw UsernameOrPasswordErrorException()
        } ?: throw UsernameOrPasswordErrorException()
        // 校验库（webauthn4j 0.32.1）只会在本次断言带 UV 时把 uvInitialized 置为 true，
        // 不会反过来拒绝降级，因此这里显式检查：已经用 UV 登记过的凭据，某次断言没有 UV 就视为降级，按登录失败处理。
        if (passkey.uvInitialized && !authenticator.isFlagUV) {
            log.info("通行密钥登录缺少用户验证被拒绝: user_id={}", passkey.userId)
            throw UsernameOrPasswordErrorException()
        }
        val user = userRepository.findUserById(passkey.userId) ?: throw UsernameOrPasswordErrorException()
        if (user.permission == User.BANNED) throw UsernameOrPasswordErrorException()
        passkey.signCount = authenticator.signCount
        passkey.backupState = authenticator.isFlagBS
        if (authenticator.isFlagUV) passkey.uvInitialized = true
        passkey.lastUsedAt = LocalDateTime.now()
        passkeyRepository.save(passkey)
        val principal = AuthenticatedUser.from(user)
        if (totpService.status(principal.userId).enabled) {
            // 通行密钥只替代密码这一步：启用了两步验证的账号继续走现有的两步验证挑战。
            val totpChallenge = totpService.issueChallenge(principal.userId)
            return LoginResult.TotpRequired(totpChallenge.challengeToken, totpChallenge.expiresIn)
        }
        return LoginResult.Authenticated(authService.issue(principal))
    }

    fun listPasskeys(userId: Long): List<UserPasskey> = passkeyRepository.findAllByUserIdOrderByIdAsc(userId)

    /**
     * 生成注册挑战。签发前重新校验当前密码（启用了两步验证时还要校验验证码）；
     * 挑战绑定到发起它的用户，只有同一个登录会话才能拿它完成注册。
     */
    fun issueCreationOptions(
        userId: Long,
        currentPassword: String,
        code: String?,
        name: String?,
    ): PasskeyCreationOptions {
        if (!userService.verifyPassword(userId, currentPassword)) throw ParamErrorException("当前密码不正确")
        if (totpService.status(userId).enabled && (code.isNullOrBlank() || !totpService.verifyUserCode(userId, code))) {
            throw ParamErrorException("验证码错误")
        }
        val existing = passkeyRepository.findAllByUserIdOrderByIdAsc(userId)
        if (existing.size >= properties.maxPasskeysPerUser) throw ParamErrorException("通行密钥数量已达上限")
        val challenge = newChallenge()
        val userHandle = ByteArray(USER_HANDLE_BYTES).also(random::nextBytes)
        val challengeId = challengeStore.issue(
            PasskeyChallengeStore.Challenge(challenge, userId, userHandle, normalizeName(name))
        )
        return PasskeyCreationOptions(
            challengeId = challengeId,
            challenge = encoder.encodeToString(challenge),
            rpId = properties.rpId,
            rpName = properties.rpName,
            userHandle = encoder.encodeToString(userHandle),
            algorithms = publicKeyParameters.map { it.alg.value },
            excludeCredentials = existing.map {
                PasskeyCredentialDescriptor(
                    encoder.encodeToString(it.credentialId),
                    it.transports?.split(',')?.filter(String::isNotEmpty),
                )
            },
            timeoutMillis = timeoutMillis(),
            residentKey = RESIDENT_KEY_REQUIRED,
            userVerification = USER_VERIFICATION_PREFERRED,
            attestation = ATTESTATION_NONE,
        )
    }

    /** 消费一次性挑战并登记凭据；任何一环不通过都返回同一个“验证失败”错误。 */
    @Transactional
    fun registerPasskey(
        userId: Long,
        challengeId: String,
        credentialId: String,
        clientDataJson: String,
        attestationObject: String,
        authenticatorData: String,
        transports: String?,
        name: String?,
        origin: String?,
    ): UserPasskey {
        val challenge = challengeStore.consume(challengeId)
        val expectedOrigin = allowedOrigin(origin)
        val userHandle = challenge?.userHandle
        // 登录挑战不能挪用来注册，别人的挑战也不能用。
        if (challenge == null || challenge.userId != userId || userHandle == null || expectedOrigin == null) {
            throw registrationFailure()
        }
        val credentialIdBytes = decode(credentialId) ?: throw registrationFailure()
        val attestationObjectBytes = decode(attestationObject) ?: throw registrationFailure()
        val reportedAuthenticatorData = decode(authenticatorData) ?: throw registrationFailure()
        val clientDataJsonBytes = decode(clientDataJson) ?: throw registrationFailure()
        // 传输方式只是给浏览器的提示，格式不合法的值直接丢弃，不能让它影响注册结果。
        val transportHints: Set<String>? = transports?.split(',')
            ?.map(String::trim)
            ?.filter { it.matches(TRANSPORT_PATTERN) }
            ?.distinct()
            ?.take(MAX_TRANSPORT_HINTS)
            ?.takeIf { it.isNotEmpty() }
            ?.toSet()
        val attestation = try {
            webAuthnManager.verify(
                RegistrationRequest(attestationObjectBytes, clientDataJsonBytes, transportHints),
                RegistrationParameters(
                    serverProperty(expectedOrigin, challenge.challenge),
                    publicKeyParameters,
                    USER_VERIFICATION_REQUIRED,
                    USER_PRESENCE_REQUIRED,
                ),
            ).attestationObject
        } catch (ex: RuntimeException) {
            // 除 WebAuthnException 外，畸形报文的解析失败也按验证失败处理。
            log.info("通行密钥注册验证失败: user_id={}, reason={}", userId, failureReason(ex))
            throw registrationFailure()
        } ?: throw registrationFailure()
        val authenticator = attestation.authenticatorData
        val attested = authenticator.attestedCredentialData ?: throw registrationFailure()
        // 表单里的 credential_id、authenticator_data 必须与证明对象中的内容一致。
        if (!MessageDigest.isEqual(credentialIdBytes, attested.credentialId)) throw registrationFailure()
        val embeddedAuthenticatorData = attestationObjectConverter.extractAuthenticatorData(attestationObjectBytes)
        if (embeddedAuthenticatorData == null || !MessageDigest.isEqual(embeddedAuthenticatorData, reportedAuthenticatorData)) {
            throw registrationFailure()
        }
        // 不在 exclude_credentials 里的重复创建（例如同一凭据已登记在别的账号下）按验证失败处理。
        if (passkeyRepository.findByCredentialId(attested.credentialId) != null) throw registrationFailure()
        if (passkeyRepository.countByUserId(userId) >= properties.maxPasskeysPerUser) {
            throw ParamErrorException("通行密钥数量已达上限")
        }
        val passkey = UserPasskey(
            userId = userId,
            credentialId = attested.credentialId,
            publicKey = objectConverter.cborMapper.writeValueAsBytes(attested.getCOSEKey()),
            userHandle = userHandle,
            signCount = authenticator.signCount,
            uvInitialized = authenticator.isFlagUV,
            backupEligible = authenticator.isFlagBE,
            backupState = authenticator.isFlagBS,
            transports = transportHints?.joinToString(","),
            name = normalizeName(name) ?: challenge.name ?: "通行密钥 ${passkeyRepository.countByUserId(userId) + 1}",
        )
        return try {
            passkeyRepository.saveAndFlush(passkey)
        } catch (_: DataIntegrityViolationException) {
            // 两个请求并发登记同一个凭据 ID 时，由唯一约束兜底。
            throw registrationFailure()
        }
    }

    /** 删除当前用户的一条通行密钥；不存在或不属于当前用户时返回 false。 */
    @Transactional
    fun deletePasskey(userId: Long, id: Long): Boolean = passkeyRepository.deleteOwnedById(id, userId) == 1

    private fun registrationFailure(): ParamErrorException = ParamErrorException("通行密钥验证失败，请重试")

    private fun newChallenge(): ByteArray = ByteArray(CHALLENGE_BYTES).also(random::nextBytes)

    /** 浏览器等待用户操作的时间，与服务端挑战的有效期保持一致。 */
    private fun timeoutMillis(): Long = properties.challengeTtlSeconds * 1000

    /** 请求的 Origin 必须与配置中的某个来源一致（忽略大小写），否则返回 null。 */
    private fun allowedOrigin(origin: String?): String? {
        val value = origin?.trim().orEmpty()
        return value.takeIf { candidate -> properties.origins.any { it.trim().equals(candidate, ignoreCase = true) } }
    }

    private fun serverProperty(origin: String, challenge: ByteArray): ServerProperty = ServerProperty.builder()
        .origin(Origin(origin))
        .rpId(properties.rpId)
        .challenge(DefaultChallenge(challenge))
        .build()

    /** 按 base64url 解码；不是合法编码时返回 null。 */
    private fun decode(value: String?): ByteArray? = try {
        value?.let { decoder.decode(it) }
    } catch (_: IllegalArgumentException) {
        null
    }

    /** 去掉首尾空白并校验长度；未提供时返回 null，由调用方决定默认名称。 */
    private fun normalizeName(name: String?): String? {
        val trimmed = name?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        if (trimmed.length > NAME_MAX_LENGTH) throw ParamErrorException("通行密钥名称不能超过 $NAME_MAX_LENGTH 个字符")
        return trimmed
    }

    /** 写进日志的失败原因：校验库的异常带上它自己的说明，其余异常只记类名。 */
    private fun failureReason(ex: RuntimeException): String =
        if (ex is WebAuthnException) "${ex.javaClass.simpleName}: ${ex.message}" else ex.javaClass.simpleName

    private companion object {
        /** 挑战的随机字节数，与 webauthn4j 默认挑战长度一致。 */
        const val CHALLENGE_BYTES = 32

        /** 用户句柄的随机字节数；不包含邮箱等可识别信息。 */
        const val USER_HANDLE_BYTES = 32

        /** 与 `user_passkey.name` 列的长度一致。 */
        const val NAME_MAX_LENGTH = 50

        /** 最多保留的传输方式提示条数，确保拼接后不超过列宽。 */
        const val MAX_TRANSPORT_HINTS = 6

        const val USER_VERIFICATION_PREFERRED = "preferred"
        const val RESIDENT_KEY_REQUIRED = "required"
        const val ATTESTATION_NONE = "none"

        /**
         * 校验参数里「是否强制用户验证」的取值，注册和登录相同。下发给浏览器的是 `user_verification = preferred`，
         * 校验也必须一致：不支持用户验证的认证器（例如没有设置 PIN 的安全密钥）可以注册并登录。
         */
        const val USER_VERIFICATION_REQUIRED = false

        /** 校验参数里「是否要求用户在场」的取值：注册响应和登录断言都必须带 UP 标志。 */
        const val USER_PRESENCE_REQUIRED = true

        val TRANSPORT_PATTERN = Regex("[A-Za-z0-9-]{1,32}")
    }
}
