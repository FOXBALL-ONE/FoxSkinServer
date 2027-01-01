package top.foxball.foxskinserver.entity.jdbc

import jakarta.persistence.*
import java.time.LocalDateTime
import java.util.UUID

/** 绑定账号在外部皮肤站上可用的角色档案。 */
@Entity
@Table(
    name = "user_skin_station_profiles",
    uniqueConstraints = [UniqueConstraint(name = "uk_user_skin_station_profile_binding_uuid", columnNames = ["binding_id", "profile_uuid"])],
    indexes = [Index(name = "ix_user_skin_station_profile_binding_id", columnList = "binding_id")],
)
class UserSkinStationProfile(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Long? = null,

    @Column(name = "binding_id", nullable = false)
    var bindingId: Long = 0,

    @Column(name = "profile_uuid", nullable = false, length = 36)
    var profileUuid: UUID = UUID.randomUUID(),

    @Column(name = "profile_name", nullable = false, length = 50)
    var profileName: String = "",

    @Column(name = "updated_at", nullable = false)
    var updatedAt: LocalDateTime = LocalDateTime.now(),
)
