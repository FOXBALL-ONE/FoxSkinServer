package top.foxball.foxskinserver.service

import org.springframework.http.HttpEntity
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.web.client.RestClientException
import org.springframework.web.client.RestTemplate
import top.foxball.foxskinserver.config.CapProperties

class CapService(
    private val properties: CapProperties,
    private val restTemplate: RestTemplate = RestTemplate(),
) {
    fun getVerifyStatus(token: String): Boolean {
        if (token.isBlank()) return false

        val apiUrl = properties.api.trimEnd('/') + "/" + properties.siteKey.trim('/') +
            "/" + properties.url.trimStart('/')
        val headers = HttpHeaders().apply { contentType = MediaType.APPLICATION_JSON }
        // 使用站点的 key_secret，而不是控制台的 ADMIN_KEY。
        val payload = mapOf("secret" to properties.keySecret, "response" to token)
        val request = HttpEntity(payload, headers)

        return try {
            val response = restTemplate.postForObject(apiUrl, request, Map::class.java)
            response?.get("success") == true
        } catch (_: RestClientException) {
            false
        }
    }
}
