package top.foxball.foxskinserver.service.skin

import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.stereotype.Service
import org.springframework.web.client.RestClient
import org.springframework.web.client.RestClientException
import org.springframework.web.client.RestClientResponseException
import tools.jackson.databind.ObjectMapper
import top.foxball.foxskinserver.entity.jdbc.SkinStation
import top.foxball.foxskinserver.handler.BusinessException
import top.foxball.foxskinserver.handler.UnauthorizedException
import java.net.URI
import java.util.UUID

data class SkinStationLoginResult(
    val externalUserId: String,
    val externalUsername: String,
    val profiles: List<SkinStationProfileResult>,
)

data class SkinStationProfileResult(
    val uuid: UUID,
    val name: String,
)

/** 只负责调用管理员配置的上游 Yggdrasil 站点，不保存上游 accessToken。 */
@Service
class SkinStationClient(
    builder: RestClient.Builder,
    private val objectMapper: ObjectMapper,
) {
    private val client = builder.build()

    fun authenticate(station: SkinStation, username: String, password: String): SkinStationLoginResult {
        if (username.trim().isBlank() || username.length > 254 || password.isEmpty() || password.length > 4096) {
            throw top.foxball.foxskinserver.handler.ParamErrorException("皮肤站账号或密码格式错误")
        }
        val body = linkedMapOf<String, Any>(
            "username" to username.trim(),
            "password" to password,
            "requestUser" to true,
        )
        val fields = postJson(station, "/authserver/authenticate", body)
        if (text(fields["error"]).isNotBlank() || text(fields["errorMessage"]).isNotBlank()) {
            throw UnauthorizedException("外部皮肤站账号或密码错误")
        }
        if (text(fields["accessToken"]).isBlank()) {
            throw BusinessException(HttpStatus.BAD_GATEWAY, "外部皮肤站返回的登录结果无效")
        }
        val profiles = (fields["availableProfiles"] as? List<*>)
            ?.mapNotNull { profile ->
                val map = profile as? Map<*, *> ?: return@mapNotNull null
                val uuid = parseUuid(text(map["id"])) ?: return@mapNotNull null
                val name = text(map["name"]).takeIf { it.isNotBlank() } ?: return@mapNotNull null
                SkinStationProfileResult(uuid, name)
            }
            .orEmpty()
            .distinctBy { it.uuid }
            .take(MAX_PROFILES)
            .toList()
        if (profiles.isEmpty()) throw BusinessException(HttpStatus.BAD_GATEWAY, "外部皮肤站没有可用角色")
        val user = fields["user"] as? Map<*, *>
        val externalUserId = text(user?.get("id")).ifBlank {
            "username:${username.trim().lowercase()}"
        }
        val displayName = profiles.firstOrNull()?.name ?: username.trim()
        return SkinStationLoginResult(externalUserId.take(MAX_EXTERNAL_USER_ID), username.trim(), profiles.map {
            it.copy(name = it.name.ifBlank { displayName })
        })
    }

    /** 读取上游公开 Profile 的 textures 属性，调用方会用 FoxSkin 自己的密钥重新签名。 */
    fun texturePayload(station: SkinStation, profileUuid: UUID): Map<String, Any>? {
        val fields = getJson(station, "/sessionserver/session/minecraft/profile/${profileUuid.toString().replace("-", "")}")
        val properties = fields["properties"] as? List<*> ?: return null
        val texture = properties.asSequence()
            .mapNotNull { it as? Map<*, *> }
            .firstOrNull { text(it["name"]) == "textures" }
        val encoded = text(texture?.get("value"))
        if (encoded.isBlank()) return null
        return runCatching {
            @Suppress("UNCHECKED_CAST")
            objectMapper.readValue(
                String(java.util.Base64.getDecoder().decode(encoded), Charsets.UTF_8),
                Map::class.java,
            ) as Map<String, Any>
        }.getOrNull()
    }

    fun skinDomains(station: SkinStation): List<String> {
        val fields = getJson(station, "")
        return (fields["skinDomains"] as? List<*>)
            .orEmpty()
            .mapNotNull { raw ->
                val value = raw?.toString()?.trim().orEmpty()
                runCatching { URI(if (value.contains("://")) value else "https://$value").host?.lowercase() }
                    .getOrNull()
            }
            .distinct()
    }

    private fun postJson(station: SkinStation, path: String, body: Any): Map<String, Any?> {
        val raw = try {
            client.post()
                .uri(uri(station, path))
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(String::class.java)
                .orEmpty()
        } catch (exception: RestClientResponseException) {
            if (exception.statusCode.value() == 401 || exception.statusCode.value() == 403) {
                throw UnauthorizedException("外部皮肤站账号或密码错误")
            }
            throw upstreamUnavailable()
        } catch (_: RestClientException) {
            throw upstreamUnavailable()
        }
        return parseJson(raw)
    }

    private fun getJson(station: SkinStation, path: String): Map<String, Any?> {
        val raw = try {
            client.get().uri(uri(station, path)).retrieve().body(String::class.java).orEmpty()
        } catch (_: RestClientException) {
            return emptyMap()
        }
        return runCatching { parseJson(raw) }.getOrDefault(emptyMap())
    }

    private fun parseJson(raw: String): Map<String, Any?> = try {
        @Suppress("UNCHECKED_CAST")
        objectMapper.readValue(raw, Map::class.java) as Map<String, Any?>
    } catch (_: Exception) {
        throw upstreamUnavailable()
    }

    private fun uri(station: SkinStation, path: String): String {
        val base = station.apiUrl.trim().trimEnd('/')
        val parsed = runCatching { URI(base) }.getOrNull()
            ?: throw BusinessException(HttpStatus.BAD_GATEWAY, "皮肤站地址配置无效")
        if (parsed.scheme != "https" || parsed.host.isNullOrBlank() || parsed.userInfo != null ||
            parsed.query != null || parsed.fragment != null || base.any(Char::isWhitespace) ||
            parsed.path.split('/').any { it == ".." }
        ) throw BusinessException(HttpStatus.BAD_GATEWAY, "皮肤站地址配置无效")
        return "$base$path"
    }

    private fun parseUuid(value: String): UUID? = runCatching {
        val compact = value.replace("-", "")
        require(compact.length == 32)
        UUID.fromString(
            "${compact.substring(0, 8)}-${compact.substring(8, 12)}-${compact.substring(12, 16)}-" +
                "${compact.substring(16, 20)}-${compact.substring(20)}",
        )
    }.getOrNull()

    private fun text(value: Any?): String = value?.toString()?.trim().orEmpty()

    private fun upstreamUnavailable(): BusinessException =
        BusinessException(HttpStatus.BAD_GATEWAY, "外部皮肤站暂不可用")

    private companion object {
        const val MAX_PROFILES = 100
        const val MAX_EXTERNAL_USER_ID = 128
    }
}
