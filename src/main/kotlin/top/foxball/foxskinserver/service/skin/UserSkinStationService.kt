package top.foxball.foxskinserver.service.skin

import org.springframework.dao.DataIntegrityViolationException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import top.foxball.foxskinserver.entity.jdbc.Player
import top.foxball.foxskinserver.entity.jdbc.SkinStation
import top.foxball.foxskinserver.entity.jdbc.UserSkinStationBinding
import top.foxball.foxskinserver.entity.jdbc.UserSkinStationProfile
import top.foxball.foxskinserver.config.SkinStationProperties
import top.foxball.foxskinserver.handler.ParamErrorException
import top.foxball.foxskinserver.handler.ResourceNotFoundException
import top.foxball.foxskinserver.repository.PlayerRepository
import top.foxball.foxskinserver.repository.SkinStationRepository
import top.foxball.foxskinserver.repository.UserSkinStationBindingRepository
import top.foxball.foxskinserver.repository.UserSkinStationProfileRepository
import java.time.LocalDateTime
import java.net.URI
import java.util.UUID

data class UserSkinStationBindingView(
    val binding: UserSkinStationBinding,
    val station: SkinStation,
    val profiles: List<UserSkinStationProfile>,
)

/** 用户绑定管理员配置的多个皮肤站，并为角色选择其中一个外部 Profile UUID。 */
@Service
class UserSkinStationService(
    private val stations: SkinStationRepository,
    private val bindings: UserSkinStationBindingRepository,
    private val profiles: UserSkinStationProfileRepository,
    private val players: PlayerRepository,
    private val client: SkinStationClient,
    private val properties: SkinStationProperties,
) {
    fun enabledStations(): List<SkinStation> {
        if (!properties.enabled) return emptyList()
        return stations.findAllByEnabledTrueOrderByIdAsc()
    }

    fun effectiveProfileUuid(player: Player): UUID =
        if (properties.enabled) player.skinStationProfileUuid ?: player.uuid else player.uuid

    fun playerByExternalProfileUuid(uuid: UUID): Player? =
        if (!properties.enabled) null else players.findAllBySkinStationProfileUuid(uuid).singleOrNull()

    fun skinDomains(): List<String> = enabledStations().mapNotNull { station ->
        runCatching { URI(station.apiUrl).host?.lowercase() }.getOrNull()
    }.plus(enabledStations().flatMap { station -> client.skinDomains(station) }).distinct()

    fun list(userId: Long): List<UserSkinStationBindingView> {
        requireEnabled()
        return bindings.findAllByUserIdOrderByStationIdAsc(userId).mapNotNull { binding ->
        val station = stations.findById(binding.stationId).orElse(null) ?: return@mapNotNull null
        UserSkinStationBindingView(binding, station, profiles.findAllByBindingIdOrderByProfileNameAsc(requireNotNull(binding.id)))
        }
    }

    @Transactional
    fun bind(userId: Long, stationId: Long, username: String, password: String): UserSkinStationBindingView {
        requireEnabled()
        val station = stations.findById(stationId).orElseThrow { ResourceNotFoundException("皮肤站不存在") }
        if (!station.enabled) throw ParamErrorException("该皮肤站暂未开放")
        if (bindings.findByUserIdAndStationId(userId, stationId) != null) {
            throw ParamErrorException("当前用户已绑定该皮肤站")
        }
        val result = client.authenticate(station, username, password)
        if (bindings.findByStationIdAndExternalUserId(stationId, result.externalUserId) != null) {
            throw ParamErrorException("该皮肤站账号已绑定其他 FoxSkin 用户")
        }
        val now = LocalDateTime.now()
        val binding = try {
            bindings.save(
                UserSkinStationBinding(
                    userId = userId,
                    stationId = stationId,
                    externalUserId = result.externalUserId,
                    externalUsername = result.externalUsername,
                    displayName = result.profiles.firstOrNull()?.name ?: result.externalUsername,
                    createdAt = now,
                    updatedAt = now,
                ),
            )
        } catch (_: DataIntegrityViolationException) {
            throw ParamErrorException("该皮肤站账号已被绑定")
        }
        val bindingId = requireNotNull(binding.id)
        val savedProfiles = result.profiles.map {
            profiles.save(
                UserSkinStationProfile(
                    bindingId = bindingId,
                    profileUuid = it.uuid,
                    profileName = it.name,
                    updatedAt = now,
                ),
            )
        }
        return UserSkinStationBindingView(binding, station, savedProfiles)
    }

    @Transactional
    fun unbind(userId: Long, bindingId: Long) {
        requireEnabled()
        val binding = bindings.findByIdAndUserId(bindingId, userId)
            ?: throw ResourceNotFoundException("皮肤站绑定不存在")
        if (players.existsBySkinStationBindingId(bindingId)) {
            throw ParamErrorException("该绑定正在被角色使用，请先切换角色的皮肤站配置")
        }
        profiles.deleteAllByBindingId(bindingId)
        bindings.delete(binding)
    }

    @Transactional
    fun selectForPlayer(userId: Long, playerId: Long, bindingId: Long, profileUuid: UUID): Player {
        requireEnabled()
        val player = players.findById(playerId).orElse(null)
        if (player == null || player.userId != userId) throw ResourceNotFoundException("角色不存在")
        val binding = bindings.findByIdAndUserId(bindingId, userId)
            ?: throw ResourceNotFoundException("皮肤站绑定不存在")
        val profile = profiles.findByBindingIdAndProfileUuid(bindingId, profileUuid)
            ?: throw ResourceNotFoundException("外部角色不存在")
        val conflicting = players.findByUuid(profileUuid)?.takeIf { it.id != player.id }
            ?: players.findAllBySkinStationProfileUuid(profileUuid).firstOrNull { it.id != player.id }
        if (conflicting != null) {
            throw ParamErrorException("该皮肤站 UUID 已被其他角色使用")
        }
        player.skinStationBindingId = bindingId
        player.skinStationProfileUuid = profile.profileUuid
        player.skinStationProfileName = profile.profileName
        player.lastModified = LocalDateTime.now()
        return players.save(player)
    }

    @Transactional
    fun clearPlayerSelection(userId: Long, playerId: Long): Player {
        requireEnabled()
        val player = players.findById(playerId).orElse(null)
        if (player == null || player.userId != userId) throw ResourceNotFoundException("角色不存在")
        player.skinStationBindingId = null
        player.skinStationProfileUuid = null
        player.skinStationProfileName = null
        player.lastModified = LocalDateTime.now()
        return players.save(player)
    }

    /** 返回外部 textures JSON，失败时由调用方回退到本地材质。 */
    fun externalTextures(player: Player): Map<String, Any>? {
        if (!properties.enabled) return null
        val bindingId = player.skinStationBindingId ?: return null
        val profileUuid = player.skinStationProfileUuid ?: return null
        val binding = bindings.findById(bindingId).orElse(null) ?: return null
        if (binding.userId != player.userId) return null
        val station = stations.findById(binding.stationId).orElse(null) ?: return null
        if (!station.enabled) return null
        if (profiles.findByBindingIdAndProfileUuid(bindingId, profileUuid) == null) return null
        return client.texturePayload(station, profileUuid)
    }

    private fun requireEnabled() {
        if (!properties.enabled) throw ResourceNotFoundException("多皮肤站绑定模块未启用")
    }
}
