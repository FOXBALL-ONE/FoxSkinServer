package top.foxball.foxskinserver.service

import org.springframework.dao.DataIntegrityViolationException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import top.foxball.foxskinserver.entity.jdbc.SkinStation
import top.foxball.foxskinserver.config.SkinStationProperties
import top.foxball.foxskinserver.handler.ParamErrorException
import top.foxball.foxskinserver.handler.ResourceNotFoundException
import top.foxball.foxskinserver.repository.SkinStationRepository
import top.foxball.foxskinserver.repository.UserSkinStationBindingRepository
import java.net.URI
import java.time.LocalDateTime

@Service
class SkinStationService(
    private val repository: SkinStationRepository,
    private val bindings: UserSkinStationBindingRepository,
    private val properties: SkinStationProperties,
) {
    fun listAll(): List<SkinStation> {
        requireEnabled()
        return repository.findAllByOrderByIdAsc()
    }

    fun listEnabled(): List<SkinStation> {
        requireEnabled()
        return repository.findAllByEnabledTrueOrderByIdAsc()
    }

    fun get(id: Long): SkinStation? {
        requireEnabled()
        return repository.findById(id).orElse(null)
    }

    @Transactional
    fun create(code: String, name: String, apiUrl: String, enabled: Boolean): SkinStation {
        requireEnabled()
        val normalizedCode = validCode(code)
        if (repository.findByCode(normalizedCode) != null) throw ParamErrorException("皮肤站编码已存在")
        return try {
            repository.save(
                SkinStation(
                    code = normalizedCode,
                    name = validName(name),
                    apiUrl = validApiUrl(apiUrl),
                    enabled = enabled,
                ),
            )
        } catch (_: DataIntegrityViolationException) {
            throw ParamErrorException("皮肤站编码已存在")
        }
    }

    @Transactional
    fun update(id: Long, code: String?, name: String?, apiUrl: String?, enabled: Boolean?): SkinStation {
        requireEnabled()
        val station = repository.findById(id).orElseThrow { ResourceNotFoundException("皮肤站不存在") }
        code?.let {
            val normalized = validCode(it)
            repository.findByCode(normalized)?.takeIf { existing -> existing.id != id }?.let {
                throw ParamErrorException("皮肤站编码已存在")
            }
            station.code = normalized
        }
        name?.let { station.name = validName(it) }
        apiUrl?.let {
            val normalized = validApiUrl(it)
            if (normalized != station.apiUrl && bindings.existsByStationId(id)) {
                throw ParamErrorException("该皮肤站已有用户绑定，不能直接更换 API 地址")
            }
            station.apiUrl = normalized
        }
        enabled?.let { station.enabled = it }
        station.updatedAt = LocalDateTime.now()
        return repository.save(station)
    }

    @Transactional
    fun delete(id: Long) {
        requireEnabled()
        val station = repository.findById(id).orElseThrow { ResourceNotFoundException("皮肤站不存在") }
        if (bindings.existsByStationId(id)) throw ParamErrorException("皮肤站仍有用户绑定，不能删除")
        repository.delete(station)
    }

    private fun validCode(value: String): String {
        val normalized = value.trim()
        if (normalized.length !in 2..50 || !normalized.matches(Regex("[A-Za-z0-9_-]+"))) {
            throw ParamErrorException("皮肤站编码只能包含字母、数字、下划线和连字符")
        }
        return normalized
    }

    private fun requireEnabled() {
        if (!properties.enabled) throw ResourceNotFoundException("多皮肤站绑定模块未启用")
    }

    private fun validName(value: String): String = value.trim().takeIf { it.isNotBlank() && it.length <= 100 }
        ?: throw ParamErrorException("皮肤站名称不能为空且不能超过 100 个字符")

    private fun validApiUrl(value: String): String {
        val normalized = value.trim().trimEnd('/')
        val uri = runCatching { URI(normalized) }.getOrNull()
        if (uri == null || uri.scheme != "https" || uri.host.isNullOrBlank() || uri.userInfo != null ||
            uri.query != null || uri.fragment != null || normalized.any(Char::isWhitespace) ||
            uri.path.split('/').any { it == ".." }
        ) throw ParamErrorException("皮肤站 API 地址必须是合法的 HTTPS 地址")
        return normalized
    }
}
