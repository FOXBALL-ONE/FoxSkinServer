/** 当前用户的 Minecraft 正版身份绑定，来自 GET /api/account/mojang-bindings。 */
export interface MojangBinding {
  id: number
  player_id: number
  mojang_uuid: string
  mojang_name: string
  verified_at: string
  created_at: string
}
