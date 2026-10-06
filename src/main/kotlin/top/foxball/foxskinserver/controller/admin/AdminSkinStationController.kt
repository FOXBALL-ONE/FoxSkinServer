package top.foxball.foxskinserver.controller.admin

import com.fasterxml.jackson.annotation.JsonProperty
import org.springframework.http.ResponseEntity
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.web.bind.annotation.*
import top.foxball.foxskinserver.service.SkinStationService
import top.foxball.foxskinserver.shared.Response
import top.foxball.foxskinserver.shared.ResponseBuilder

/** 管理员维护可供用户绑定的外部皮肤站。 */
@RestController
@RequestMapping("/api/admin/skin-stations")
@PreAuthorize("hasRole('ADMIN')")
class AdminSkinStationController(
    private val service: SkinStationService,
    private val builder: ResponseBuilder,
) {
    @GetMapping
    fun list(): ResponseEntity<Response> {
        data class StationData(
            val id: Long,
            val code: String,
            val name: String,
            @param:JsonProperty("api_url") val apiUrl: String,
            val enabled: Boolean,
        )
        val rs = service.listAll().map { station ->
            StationData(requireNotNull(station.id), station.code, station.name, station.apiUrl, station.enabled)
        }
        return builder.ok().data(rs).build()
    }

    @PostMapping
    fun create(
        @RequestParam("code") code: String,
        @RequestParam("name") name: String,
        @RequestParam("api_url") apiUrl: String,
        @RequestParam("enabled", defaultValue = "true") enabled: Boolean,
    ): ResponseEntity<Response> {
        data class StationData(
            val id: Long,
            val code: String,
            val name: String,
            @param:JsonProperty("api_url") val apiUrl: String,
            val enabled: Boolean,
        )
        val station = service.create(code, name, apiUrl, enabled)
        return builder.created().data(
            StationData(requireNotNull(station.id), station.code, station.name, station.apiUrl, station.enabled),
        ).build()
    }

    @PatchMapping("/{station_id}")
    fun update(
        @PathVariable("station_id") stationId: Long,
        @RequestParam("code", required = false) code: String?,
        @RequestParam("name", required = false) name: String?,
        @RequestParam("api_url", required = false) apiUrl: String?,
        @RequestParam("enabled", required = false) enabled: Boolean?,
    ): ResponseEntity<Response> {
        data class StationData(
            val id: Long,
            val code: String,
            val name: String,
            @param:JsonProperty("api_url") val apiUrl: String,
            val enabled: Boolean,
        )
        val station = service.update(stationId, code, name, apiUrl, enabled)
        return builder.ok().data(
            StationData(requireNotNull(station.id), station.code, station.name, station.apiUrl, station.enabled),
        ).build()
    }

    @DeleteMapping("/{station_id}")
    fun delete(@PathVariable("station_id") stationId: Long): ResponseEntity<Response> {
        data class DeleteData(
            val id: Long,
            val deleted: Boolean,
        )
        service.delete(stationId)
        return builder.ok().data(DeleteData(stationId, true)).build()
    }

}
