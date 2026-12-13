import { computed } from 'vue'

/**
 * 由 URL query 驱动的全局弹窗状态，例如 ?auth=login 或 ?texture=<id>。
 * 弹窗开关因此可以分享、刷新保持，并随浏览器前进后退同步。
 */
export function useModalQuery<T extends string = string>(key: string) {
  const route = useRoute()
  const router = useRouter()

  const value = computed<T | null>(() => {
    const raw = route.query[key]
    const next = Array.isArray(raw) ? raw[0] : raw
    return typeof next === 'string' && next.length > 0 ? (next as T) : null
  })

  const isOpen = computed(() => value.value !== null)

  async function open(next: T) {
    await router.push({ query: { ...route.query, [key]: next } })
  }

  async function close() {
    const { [key]: removed, ...rest } = route.query
    if (removed === undefined) return
    await router.replace({ query: rest })
  }

  return { value, isOpen, open, close }
}
