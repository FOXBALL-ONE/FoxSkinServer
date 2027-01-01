package top.foxball.foxskinserver

import org.hamcrest.Matchers.containsString
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.springframework.http.HttpMethod
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.test.web.client.MockRestServiceServer
import org.springframework.test.web.client.match.MockRestRequestMatchers.content
import org.springframework.test.web.client.match.MockRestRequestMatchers.method
import org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo
import org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess
import org.springframework.web.client.RestClient
import top.foxball.foxskinserver.entity.jdbc.SkinStation
import top.foxball.foxskinserver.handler.UnauthorizedException
import top.foxball.foxskinserver.service.skin.SkinStationClient
import tools.jackson.databind.json.JsonMapper

/** 标准 Yggdrasil 站点绑定协议：只提取账号标识和角色 UUID。 */
class SkinStationClientTest {
    @Test
    fun `authenticate extracts stable user and available profiles`() {
        val builder = RestClient.builder()
        val server = MockRestServiceServer.bindTo(builder).build()
        server.expect(requestTo("https://skin.example.com/api/yggdrasil/authserver/authenticate"))
            .andExpect(method(HttpMethod.POST))
            .andExpect(content().string(containsString("\"requestUser\":true")))
            .andRespond(
                withSuccess(
                    """{"accessToken":"discard-me","user":{"id":"u-7"},"availableProfiles":[{"id":"12345678123442348234123456789abc","name":"Steve"}]}""",
                    MediaType.APPLICATION_JSON,
                ),
            )

        val result = SkinStationClient(builder, JsonMapper.builder().build()).authenticate(
            SkinStation(apiUrl = "https://skin.example.com/api/yggdrasil"),
            "alice",
            "secret",
        )

        assertEquals("u-7", result.externalUserId)
        assertEquals("alice", result.externalUsername)
        assertEquals("12345678-1234-4234-8234-123456789abc", result.profiles.single().uuid.toString())
        server.verify()
    }

    @Test
    fun `upstream forbidden response is unauthorized`() {
        val builder = RestClient.builder()
        val server = MockRestServiceServer.bindTo(builder).build()
        server.expect(requestTo("https://skin.example.com/api/yggdrasil/authserver/authenticate"))
            .andRespond(
                org.springframework.test.web.client.response.MockRestResponseCreators.withStatus(HttpStatus.FORBIDDEN),
            )

        assertThrows(UnauthorizedException::class.java) {
            SkinStationClient(builder, JsonMapper.builder().build()).authenticate(
                SkinStation(apiUrl = "https://skin.example.com/api/yggdrasil"),
                "alice",
                "bad",
            )
        }
        server.verify()
    }
}
