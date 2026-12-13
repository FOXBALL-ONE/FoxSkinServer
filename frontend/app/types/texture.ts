/** 材质类型：steve / alex 是两种手臂宽度的皮肤模型，cape 是披风。 */
export type TextureType = 'steve' | 'alex' | 'cape'

/** 皮肤库列表项，来自 GET /skinlib。 */
export interface LibraryTexture {
  id: number
  name: string
  type: TextureType
  hash: string
  size: number
  uploader_id: number
  upload_at: string
  likes: number
}

/** 衣柜条目，来自 GET /users/me/closet。 */
export interface ClosetTexture {
  texture_id: number
  item_name: string | null
  name: string
  type: TextureType
  hash: string
  size: number
  uploader_id: number
  public: boolean
  upload_at: string
  likes: number
}

/** 列表接口共用的分页信息。 */
export interface TexturePagination {
  page: number
  size: number
  total: number
  total_pages: number
}

/** GET /skinlib 的响应。 */
export interface LibraryTextureList {
  list: LibraryTexture[]
  pagination: TexturePagination
}

/** GET /users/me/closet 的响应。 */
export interface ClosetTextureList {
  list: ClosetTexture[]
  pagination: TexturePagination
}

/** POST /skinlib 的响应；新材质的 likes 恒为 0，接口本身不返回该字段。 */
export interface UploadedTexture {
  id: number
  name: string
  type: TextureType
  hash: string
  size: number
  uploader_id: number
  public: boolean
  upload_at: string
}

/** POST /users/me/closet 的响应。 */
export interface ClosetAddResult {
  texture_id: number
  item_name: string | null
}

/** 材质来源：公开皮肤库，或当前用户的衣柜。 */
export type TextureSource = 'library' | 'closet'

/**
 * 详情弹窗与查看器使用的统一材质形态。
 * 衣柜条目的主键是 texture_id，这里统一成数字 id。
 */
export interface ResolvedTexture {
  id: number
  name: string
  item_name: string | null
  type: TextureType
  hash: string
  size: number
  uploader_id: number
  public: boolean
  upload_at: string
  likes: number
  source: TextureSource
}
