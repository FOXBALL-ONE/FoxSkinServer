/** 我的角色，来自 GET /users/me/players。 */
export interface PlayerCharacter {
  id: number
  name: string
  uuid: string
  /** 绑定的皮肤材质主键，-1 表示未绑定。 */
  skin_texture_id: number
  skin_hash: string | null
  /** 绑定的披风材质主键，0 表示未绑定。 */
  cape_texture_id: number
  cape_hash: string | null
  skin_station_binding_id: number | null
  skin_station_profile_uuid: string | null
  skin_station_profile_name: string | null
  last_modified: string
}

/** GET /users/me/players 的响应。 */
export interface PlayerCharacterList {
  list: PlayerCharacter[]
}

/** POST /users/me/players 与 PATCH /users/me/players/{player_id} 的响应。 */
export interface PlayerMutationResult {
  id: number
  name: string
  uuid: string
  last_modified: string
}

/** PUT /users/me/players/{player_id}/textures 的响应。 */
export interface PlayerTexturesResult {
  id: number
  name: string
  uuid: string
  skin_texture_id: number
  cape_texture_id: number
  last_modified: string
}

/** 换装位置：皮肤或披风。 */
export type PlayerTextureKind = 'skin' | 'cape'
