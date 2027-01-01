package top.foxball.foxskinserver.controller

import com.fasterxml.jackson.annotation.JsonProperty
import org.springframework.http.ResponseEntity
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.*
import top.foxball.foxskinserver.security.AuthenticatedUser
import top.foxball.foxskinserver.service.skin.UserSkinStationService
import top.foxball.foxskinserver.shared.Response
import top.foxball.foxskinserver.shared.ResponseBuilder
import java.time.LocalDateTime

/** 用户绑定管理员配置的多个皮肤站，并管理外部角色选择。 */
@RestController
class SkinStationController(
    private val service: UserSkinStationService,
    private val builder: ResponseBuilder,
) {
    @GetMapping("/api/account/skin-stations")
    fun list(@AuthenticationPrincipal principal: AuthenticatedUser): ResponseEntity<Response> {
        data class StationData(
            val id: Long,
            val code: String,
            val name: String,
            val enabled: Boolean,
        )
        data class ProfileData(
            val uuid: String,
            val name: String,
        )
        data class BindingData(
            val id: Long,
            @param:JsonProperty("station_id") val stationId: Long,
            val station: StationData,
            @param:JsonProperty("external_user_id") val externalUserId: String,
            @param:JsonProperty("external_username") val externalUsername: String,
            @param:JsonProperty("created_at") val createdAt: LocalDateTime,
            val profiles: List<ProfileData>,
        )
        data class ResponseData(
            val stations: List<StationData>,
            val bindings: List<BindingData>,
        )

        val views = service.list(principal.userId)
        val stations = (service.enabledStations() + views.map { it.station })
            .distinctBy { it.id }
            .map { station ->
            StationData(requireNotNull(station.id), station.code, station.name, station.enabled)
        }
        val bindings = views.map { view ->
            BindingData(
                requireNotNull(view.binding.id),
                view.binding.stationId,
                StationData(requireNotNull(view.station.id), view.station.code, view.station.name, view.station.enabled),
                view.binding.externalUserId,
                view.binding.externalUsername,
                view.binding.createdAt,
                view.profiles.map { ProfileData(it.profileUuid.toString(), it.profileName) },
            )
        }
        return builder.ok().data(ResponseData(stations, bindings)).build()
    }

    @PostMapping("/api/account/skin-stations/{station_id}/bindings")
    fun bind(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @PathVariable("station_id") stationId: Long,
        @RequestParam("username") username: String,
        @RequestParam("password") password: String,
    ): ResponseEntity<Response> {
        data class ProfileData(val uuid: String, val name: String)
        data class BindingData(
            val id: Long,
            @param:JsonProperty("station_id") val stationId: Long,
            @param:JsonProperty("external_user_id") val externalUserId: String,
            @param:JsonProperty("external_username") val externalUsername: String,
            val profiles: List<ProfileData>,
        )
        val view = service.bind(principal.userId, stationId, username, password)
        return builder.created().data(
            BindingData(
                requireNotNull(view.binding.id),
                view.binding.stationId,
                view.binding.externalUserId,
                view.binding.externalUsername,
                view.profiles.map { ProfileData(it.profileUuid.toString(), it.profileName) },
            ),
        ).build()
    }

    @DeleteMapping("/api/account/skin-stations/bindings/{binding_id}")
    fun unbind(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @PathVariable("binding_id") bindingId: Long,
    ): ResponseEntity<Response> {
        service.unbind(principal.userId, bindingId)
        return builder.ok().build()
    }
}
