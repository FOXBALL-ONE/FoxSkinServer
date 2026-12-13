import { watch } from 'vue'
import type {
  ClosetTexture,
  ClosetTextureList,
  LibraryTexture,
  LibraryTextureList,
  ResolvedTexture,
  TexturePagination,
  TextureSource,
} from '~/types/texture'

/** 列表查找时每页的数量，也是后端允许的最大值。 */
const LOOKUP_PAGE_SIZE = 100
/** 皮肤库与衣柜两次查找合计的最大请求数。 */
const LOOKUP_MAX_REQUESTS = 12

interface RequestBudget {
  count: number
}

const textureCache = new Map<number, ResolvedTexture>()

/** 深链里的材质既不在公开皮肤库、也不在当前用户衣柜时抛出。 */
export class TextureNotFoundError extends Error {
  constructor(readonly id: number) {
    super(`texture ${id} not found`)
    this.name = 'TextureNotFoundError'
  }
}

function textureIdOf(texture: LibraryTexture | ClosetTexture): number {
  return 'texture_id' in texture ? texture.texture_id : texture.id
}

/** 把皮肤库条目或衣柜条目整理成统一的数字主键形态。 */
export function normalizeTexture(
  texture: LibraryTexture | ClosetTexture,
  source: TextureSource,
): ResolvedTexture {
  if ('texture_id' in texture) {
    return {
      id: texture.texture_id,
      name: texture.name,
      item_name: texture.item_name,
      type: texture.type,
      hash: texture.hash,
      size: texture.size,
      uploader_id: texture.uploader_id,
      public: texture.public,
      upload_at: texture.upload_at,
      likes: texture.likes,
      source,
    }
  }
  return {
    id: texture.id,
    name: texture.name,
    item_name: null,
    type: texture.type,
    hash: texture.hash,
    size: texture.size,
    uploader_id: texture.uploader_id,
    public: true,
    upload_at: texture.upload_at,
    likes: texture.likes,
    source,
  }
}

/**
 * 在按 id 倒序的分页列表里二分查找目标 id。
 * 每页最小 id 随页码递减，因此可以判断目标在当前页的左侧还是右侧。
 */
async function findTexture<T>(
  fetchPage: (page: number) => Promise<{ list: T[]; pagination: TexturePagination }>,
  itemId: (item: T) => number,
  target: number,
  budget: RequestBudget,
): Promise<T | null> {
  let low = 1
  let high = Number.MAX_SAFE_INTEGER
  while (low <= high) {
    if (budget.count >= LOOKUP_MAX_REQUESTS) return null
    const page = high === Number.MAX_SAFE_INTEGER ? low : Math.floor((low + high) / 2)
    budget.count += 1
    const data = await fetchPage(page)
    const totalPages = Math.max(1, Math.trunc(data.pagination.total_pages) || 1)
    if (high === Number.MAX_SAFE_INTEGER) high = totalPages
    if (page > totalPages) return null
    const list = data.list
    if (list.length === 0) return null
    const hit = list.find((item) => itemId(item) === target)
    if (hit) return hit
    const first = list[0]
    const last = list[list.length - 1]
    if (!first || !last) return null
    const largest = itemId(first)
    const smallest = itemId(last)
    if (target > largest) high = page - 1
    else if (target < smallest) low = page + 1
    else return null
  }
  return null
}

export function useTextureLookup() {
  const http = useHttp()
  const auth = useAuthStore()

  watch(
    () => auth.user?.user_id,
    () => textureCache.clear(),
  )

  /** 记住列表里出现过的材质，详情弹窗再次打开时无需重新查找。 */
  function remember(texture: LibraryTexture | ClosetTexture | ResolvedTexture): void {
    if ('source' in texture) {
      textureCache.set(texture.id, texture)
      return
    }
    const source: TextureSource = 'texture_id' in texture ? 'closet' : 'library'
    textureCache.set(textureIdOf(texture), normalizeTexture(texture, source))
  }

  /** 收藏成功后把材质标记为衣柜条目，详情弹窗随即隐藏收藏按钮。 */
  function rememberCloset(texture: ResolvedTexture, itemName: string | null): void {
    textureCache.set(texture.id, { ...texture, item_name: itemName, source: 'closet' })
  }

  function clear(): void {
    textureCache.clear()
  }

  /** 按数字主键解析材质：缓存命中直接返回，否则依次查找皮肤库与衣柜。 */
  async function resolve(id: number): Promise<ResolvedTexture> {
    const cached = textureCache.get(id)
    if (cached) return cached

    const budget: RequestBudget = { count: 0 }
    const libraryHit = await findTexture(
      (page) => http.get<LibraryTextureList>('/skinlib', { page, size: LOOKUP_PAGE_SIZE }),
      (item) => item.id,
      id,
      budget,
    )
    if (libraryHit) {
      const resolved = normalizeTexture(libraryHit, 'library')
      textureCache.set(id, resolved)
      return resolved
    }

    if (auth.isAuthenticated) {
      const closetHit = await findTexture(
        (page) => http.get<ClosetTextureList>('/users/me/closet', { page, size: LOOKUP_PAGE_SIZE }),
        (item) => item.texture_id,
        id,
        budget,
      )
      if (closetHit) {
        const resolved = normalizeTexture(closetHit, 'closet')
        textureCache.set(id, resolved)
        return resolved
      }
    }

    throw new TextureNotFoundError(id)
  }

  return { remember, rememberCloset, resolve, clear }
}
