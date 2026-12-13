/**
 * 资源地址解析。后端可能部署在另一个域名上，根相对路径需要补全来源。
 */
export function useAssetUrl() {
  const runtimeConfig = useRuntimeConfig()
  const requestUrl = useRequestURL()

  const apiBase = String(runtimeConfig.public.apiBase ?? '')
  const isAbsoluteApiBase = /^https?:\/\//i.test(apiBase)

  let backendOrigin = requestUrl.origin
  if (isAbsoluteApiBase) {
    try {
      backendOrigin = new URL(apiBase).origin
    } catch {
      backendOrigin = requestUrl.origin
    }
  }
  const isCrossOrigin = backendOrigin !== requestUrl.origin

  function texture(hash: string) {
    return `${backendOrigin}/textures/${hash}`
  }

  function resolve(pathOrUrl?: string | null) {
    const value = (pathOrUrl ?? '').trim()
    if (!value) return ''
    if (/^https?:\/\//i.test(value)) return value
    if (!value.startsWith('/')) return value
    return isCrossOrigin ? `${backendOrigin}${value}` : value
  }

  return { backendOrigin, texture, resolve }
}
