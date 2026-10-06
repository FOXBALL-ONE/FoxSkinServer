package top.foxball.foxskinserver.repository

import org.springframework.data.jpa.repository.JpaRepository
import top.foxball.foxskinserver.entity.jdbc.UserSkinStationProfile
import java.util.UUID

interface UserSkinStationProfileRepository : JpaRepository<UserSkinStationProfile, Long> {
    fun findAllByBindingIdOrderByProfileNameAsc(bindingId: Long): List<UserSkinStationProfile>
    fun findByBindingIdAndProfileUuid(bindingId: Long, profileUuid: UUID): UserSkinStationProfile?
    fun deleteAllByBindingId(bindingId: Long)
}
