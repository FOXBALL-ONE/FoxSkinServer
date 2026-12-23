package top.foxball.foxskinserver

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.boot.test.context.runner.ApplicationContextRunner
import org.springframework.http.HttpMethod
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.test.web.client.MockRestServiceServer
import org.springframework.test.web.client.match.MockRestRequestMatchers.content
import org.springframework.test.web.client.match.MockRestRequestMatchers.method
import org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo
import org.springframework.test.web.client.response.MockRestResponseCreators.withStatus
import org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess
import org.springframework.web.client.RestTemplate
import top.foxball.foxskinserver.config.CapProperties
import top.foxball.foxskinserver.service.CapService

class CaptchaTest {
    private val restTemplate = RestTemplate()
    private val server = MockRestServiceServer.bindTo(restTemplate).build()
    private val configuredProperties = ApplicationContextRunner()
        .withUserConfiguration(CapTestConfiguration::class.java)
        .withPropertyValues(
            "foxball.cap.api=https://cap.example.com/base/",
            "foxball.cap.site-key=site-key",
            "foxball.cap.key-secret=site-secret",
        )

    @Test
    fun `uses the default verification path when the property is omitted`() {
        configuredProperties.run { context ->
            val service = CapService(context.getBean(CapProperties::class.java), restTemplate)
            expectSuccessfulVerification(
                "https://cap.example.com/base/site-key/siteverify",
                "site-secret",
                "token",
            )

            assertTrue(service.getVerifyStatus("token"))
            server.verify()
        }
    }

    @Test
    fun `uses the verification path supplied by Spring configuration`() {
        configuredProperties.withPropertyValues("foxball.cap.url=/verify/custom").run { context ->
            val service = CapService(context.getBean(CapProperties::class.java), restTemplate)
            expectSuccessfulVerification(
                "https://cap.example.com/base/site-key/verify/custom",
                "site-secret",
                "token",
            )

            assertTrue(service.getVerifyStatus("token"))
            server.verify()
        }
    }

    @Test
    fun `uses updated Cap properties for the next verification`() {
        val properties = CapProperties().apply {
            api = "https://cap.example.com/original"
            siteKey = "original-site"
            keySecret = "original-secret"
        }
        val service = CapService(properties, restTemplate)
        expectSuccessfulVerification(
            "https://cap.example.com/original/original-site/siteverify",
            "original-secret",
            "first-token",
        )

        expectSuccessfulVerification(
            "https://cap.example.com/updated/updated-site/verify",
            "updated-secret",
            "second-token",
        )

        assertTrue(service.getVerifyStatus("first-token"))

        properties.api = "https://cap.example.com/updated/"
        properties.siteKey = "updated-site"
        properties.keySecret = "updated-secret"
        properties.url = "/verify"

        assertTrue(service.getVerifyStatus("second-token"))
        server.verify()
    }

    @Test
    fun `rejects a blank token before reading Cap configuration`() {
        val service = CapService(CapProperties(), restTemplate)

        assertFalse(service.getVerifyStatus(" \t\n"))
        server.verify()
    }

    @Test
    fun `rejects a success body on an HTTP error and accepts the next successful response`() {
        val properties = CapProperties().apply {
            api = "https://cap.example.com"
            siteKey = "site-key"
            keySecret = "site-secret"
        }
        val service = CapService(properties, restTemplate)
        val endpoint = "https://cap.example.com/site-key/siteverify"
        server.expect(requestTo(endpoint))
            .andRespond(
                withStatus(HttpStatus.BAD_REQUEST)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body("""{"success":true}"""),
            )
        expectSuccessfulVerification(endpoint, "site-secret", "next-token")

        assertFalse(service.getVerifyStatus("first-token"))
        assertTrue(service.getVerifyStatus("next-token"))
        server.verify()
    }

    private fun expectSuccessfulVerification(url: String, secret: String, token: String) {
        server.expect(requestTo(url))
            .andExpect(method(HttpMethod.POST))
            .andExpect(content().json("""{"secret":"$secret","response":"$token"}"""))
            .andRespond(withSuccess("""{"success":true}""", MediaType.APPLICATION_JSON))
    }

    @TestConfiguration(proxyBeanMethods = false)
    @EnableConfigurationProperties(CapProperties::class)
    class CapTestConfiguration
}
