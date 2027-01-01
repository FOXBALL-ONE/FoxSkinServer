package top.foxball.foxskinserver.entity.jdbc

import jakarta.persistence.*
import java.time.LocalDateTime

/** 管理员预先配置的外部 Yggdrasil 皮肤站。 */
@Entity
@Table(
    name = "skin_stations",
    uniqueConstraints = [UniqueConstraint(name = "uk_skin_station_code", columnNames = ["code"])],
)
class SkinStation(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Long? = null,

    /** 站点稳定标识，用于管理和日志，不作为用户凭据。 */
    @Column(nullable = false, length = 50)
    var code: String = "",

    /** 展示名称。 */
    @Column(nullable = false, length = 100)
    var name: String = "",

    /** Yggdrasil API 根地址，不包含 `/authserver/authenticate`。 */
    @Column(name = "api_url", nullable = false, length = 500)
    var apiUrl: String = "",

    @Column(nullable = false)
    var enabled: Boolean = true,

    @Column(name = "created_at", nullable = false)
    var createdAt: LocalDateTime = LocalDateTime.now(),

    @Column(name = "updated_at", nullable = false)
    var updatedAt: LocalDateTime = LocalDateTime.now(),
)
