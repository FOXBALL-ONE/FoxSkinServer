package top.foxball.foxskinserver.repository

import org.springframework.data.jpa.repository.JpaRepository
import top.foxball.foxskinserver.entity.jdbc.UserSkinStationBinding

interface UserSkinStationBindingRepository : JpaRepository<UserSkinStationBinding, Long> {
    fun findAllByUserIdOrderByStationIdAsc(userId: Long): List<UserSkinStationBinding>
    fun findByIdAndUserId(id: Long, userId: Long): UserSkinStationBinding?
    fun findByUserIdAndStationId(userId: Long, stationId: Long): UserSkinStationBinding?
    fun findByStationIdAndExternalUserId(stationId: Long, externalUserId: String): UserSkinStationBinding?
    fun existsByStationId(stationId: Long): Boolean
}
