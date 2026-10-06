# 多皮肤站绑定与角色 UUID 配置

## 目标

管理员先配置多个支持标准 Yggdrasil 的皮肤站。用户登录 FoxSkin 后，分别绑定自己在这些站点上的账号；绑定响应同步该账号的全部外部角色 UUID。用户再为每个 FoxSkin 角色选择一个已绑定站点的外部角色 UUID。

FoxSkin 的本地角色主键 UUID 保持不变。外部 UUID 只作为该角色对外的 Yggdrasil Profile ID 和材质来源，不会替换数据库内部身份。

## 管理员接口

```text
GET    /api/admin/skin-stations
POST   /api/admin/skin-stations
PATCH  /api/admin/skin-stations/{station_id}
DELETE /api/admin/skin-stations/{station_id}
```

新增站点需要 `code`、`name`、`api_url` 和可选的 `enabled`。`api_url` 必须是 HTTPS 的 Yggdrasil API 根地址，例如 `https://skin.example.com/api/yggdrasil`。

删除仍有用户绑定的站点会被拒绝。停用站点不会删除绑定，但用户不能新建绑定，已有角色的外部材质会回退到本地材质。

## 用户接口

```text
GET    /api/account/skin-stations
POST   /api/account/skin-stations/{station_id}/bindings
DELETE /api/account/skin-stations/bindings/{binding_id}
PUT    /api/users/me/players/{player_id}/skin-station
DELETE /api/users/me/players/{player_id}/skin-station
```

绑定接口提交 `username` 和 `password`。服务端把凭据转发给指定站点的 `/authserver/authenticate`，只保存上游 `user.id`、账号名和 `availableProfiles` 中的 UUID/名称，不保存 access token 或密码。

`PUT` 提交 `binding_id` 与 `profile_uuid`。服务端检查绑定属于当前用户且 UUID 属于该绑定，之后角色的 Yggdrasil Profile 使用该外部 UUID，并从对应站点 Profile 的 `textures` 属性读取皮肤和披风地址。FoxSkin 会使用自己的 RSA 私钥重新签名 Profile。

同一个外部 UUID 不能被多个 FoxSkin 角色使用，以避免 `profile/{uuid}` 和 `hasJoined` 无法确定角色。解绑正在使用中的站点绑定也会被拒绝，必须先清除或切换角色配置。

## 登录和进服

该功能不是外部站点登录入口。启动器仍登录 FoxSkinServer 的 Yggdrasil API；站点账号绑定只用于确认外部角色并读取外部材质。`availableProfiles`、`join`、`hasJoined` 和 `profile` 会使用角色当前选择的外部 UUID，未选择时继续使用 FoxSkin 本地 UUID 和本地材质。
