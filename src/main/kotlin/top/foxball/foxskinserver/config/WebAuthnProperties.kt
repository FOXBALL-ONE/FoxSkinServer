package top.foxball.foxskinserver.config

import org.springframework.boot.context.properties.ConfigurationProperties

/**
 * 通行密钥（Passkey / WebAuthn）信赖方配置。
 *
 * 浏览器要求信赖方标识是站点域名的可注册后缀，并且拒绝 IP 地址，因此本地开发只能通过
 * `http://localhost:<端口>` 访问站点，`rp-id` 保持为 `localhost`。
 */
@ConfigurationProperties(prefix = "foxskin.webauthn")
data class WebAuthnProperties(
    /** 信赖方标识（RP ID），须与浏览器地址栏里的域名一致或是它的可注册后缀。 */
    var rpId: String = "localhost",
    /** 信赖方名称，显示在认证器的授权提示中。 */
    var rpName: String = "FoxSkin",
    /** 允许发起通行密钥操作的站点来源（协议 + 主机 + 端口）；请求的 Origin 请求头必须命中其中之一。 */
    var origins: List<String> = listOf("http://localhost:7048"),
    /** 一次性挑战的有效期（秒）。 */
    var challengeTtlSeconds: Long = 300,
    /** 每个用户最多可以登记的通行密钥数量。 */
    var maxPasskeysPerUser: Int = 10,
)
