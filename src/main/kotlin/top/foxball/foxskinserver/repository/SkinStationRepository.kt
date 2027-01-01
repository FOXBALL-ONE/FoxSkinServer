package top.foxball.foxskinserver.repository

import org.springframework.data.jpa.repository.JpaRepository
import top.foxball.foxskinserver.entity.jdbc.SkinStation

interface SkinStationRepository : JpaRepository<SkinStation, Long> {
    fun findByCode(code: String): SkinStation?
    fun findAllByEnabledTrueOrderByIdAsc(): List<SkinStation>
    fun findAllByOrderByIdAsc(): List<SkinStation>
}
