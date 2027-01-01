package top.foxball.foxskinserver.entity.jdbc

import jakarta.persistence.*
import java.time.LocalDateTime

/** 用户在一个管理员配置的皮肤站上的账号绑定。 */
@Entity
@Table(
    name = "user_skin_station_bindings",
    uniqueConstraints = [
        UniqueConstraint(name = "uk_user_skin_station_binding_user_station", columnNames = ["user_id", "station_id"]),
        UniqueConstraint(name = "uk_user_skin_station_binding_external", columnNames = ["station_id", "external_user_id"]),
    ],
    indexes = [Index(name = "ix_user_skin_station_binding_user_id", columnList = "user_id")],
)
class UserSkinStationBinding(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Long? = null,

    @Column(name = "user_id", nullable = false)
    var userId: Long = 0,

    @Column(name = "station_id", nullable = false)
    var stationId: Long = 0,

    /** 上游 requestUser.id；没有该字段时使用规范化账号名的稳定回退值。 */
    @Column(name = "external_user_id", nullable = false, length = 128)
    var externalUserId: String = "",

    @Column(name = "external_username", nullable = false, length = 254)
    var externalUsername: String = "",

    @Column(name = "display_name", nullable = false, length = 100)
    var displayName: String = "",

    @Column(name = "created_at", nullable = false)
    var createdAt: LocalDateTime = LocalDateTime.now(),

    @Column(name = "updated_at", nullable = false)
    var updatedAt: LocalDateTime = LocalDateTime.now(),
)
