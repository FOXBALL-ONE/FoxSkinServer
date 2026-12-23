package top.foxball.foxskinserver.config

import org.springframework.boot.context.properties.ConfigurationProperties

@ConfigurationProperties(prefix = "foxball.cap")
class CapProperties {
    lateinit var api: String
    lateinit var keySecret: String
    lateinit var siteKey: String
    var url: String = "/siteverify"
}
