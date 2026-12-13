package top.foxball.foxskinserver.entity.jdbc

import jakarta.persistence.*
import org.hibernate.annotations.JdbcTypeCode
import org.hibernate.type.SqlTypes
import java.time.LocalDateTime

/**
 * 用户登记的一条通行密钥（可发现凭据）。
 *
 * 二进制列统一按 VARBINARY 映射：PostgreSQL 方言会把它落成 `bytea`。不能加 `@Lob`，
 * 否则 Hibernate 会按 BLOB 处理，在 PostgreSQL 上生成 `oid` 类型的列。
 */
@Entity
@Table(
    name = "user_passkey",
    indexes = [Index(name = "ix_user_passkey_user_id", columnList = "user_id")],
    uniqueConstraints = [UniqueConstraint(name = "uk_user_passkey_credential_id", columnNames = ["credential_id"])],
)
class UserPasskey(
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Long? = null,
    /** 所属用户主键；不使用 JPA 关联，删除用户时不会级联加载用户实体。 */
    @Column(name = "user_id", nullable = false)
    var userId: Long = 0,
    /** 认证器生成的凭据 ID，全局唯一；登录时先用它定位凭据。 */
    @JdbcTypeCode(SqlTypes.VARBINARY)
    @Column(name = "credential_id", nullable = false)
    var credentialId: ByteArray = ByteArray(0),
    /** COSE 编码的公钥，登录时用于校验断言签名。 */
    @JdbcTypeCode(SqlTypes.VARBINARY)
    @Column(name = "public_key", nullable = false)
    var publicKey: ByteArray = ByteArray(0),
    /** 注册时交给认证器的随机用户句柄；登录时浏览器原样返回，必须与之一致。 */
    @JdbcTypeCode(SqlTypes.VARBINARY)
    @Column(name = "user_handle", nullable = false)
    var userHandle: ByteArray = ByteArray(0),
    /** 认证器的签名计数，每次登录成功后更新；回退的计数会被判为克隆凭据。 */
    @Column(name = "sign_count", nullable = false)
    var signCount: Long = 0,
    /** 该凭据是否曾经以用户验证（UV）方式使用过。 */
    @Column(name = "uv_initialized", nullable = false)
    var uvInitialized: Boolean = false,
    /** 该凭据是否允许同步到云端密码管理工具（BE 标志）。 */
    @Column(name = "backup_eligible", nullable = false)
    var backupEligible: Boolean = false,
    /** 该凭据当前是否处于已同步状态（BS 标志）。 */
    @Column(name = "backup_state", nullable = false)
    var backupState: Boolean = false,
    /** 注册时浏览器上报的传输方式提示，逗号分隔；仅用于优化后续注册时的排除提示。 */
    @Column(length = 255)
    var transports: String? = null,
    /** 用户可见的名称，最长 50 个字符。 */
    @Column(nullable = false, length = 50)
    var name: String = "",
    @Column(name = "created_at", nullable = false)
    var createdAt: LocalDateTime = LocalDateTime.now(),
    /** 最近一次登录成功的时间；尚未用于登录时为空。 */
    @Column(name = "last_used_at")
    var lastUsedAt: LocalDateTime? = null,
)
