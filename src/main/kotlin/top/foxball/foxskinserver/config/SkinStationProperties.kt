package top.foxball.foxskinserver.config

import org.springframework.boot.context.properties.ConfigurationProperties

/** 多皮肤站绑定模块开关。默认关闭，开启后才读取和使用管理员配置的站点。 */
@ConfigurationProperties(prefix = "foxskin.skin-stations")
data class SkinStationProperties(
    var enabled: Boolean = false,
)
