/** 统一提取请求错误文案，优先使用 useHttp 透传的后端 message。 */
export function describeCharacterError(error: unknown, fallback: string): string {
  const value = error as {
    statusMessage?: string
    data?: { message?: string }
    message?: string
  }
  return value.statusMessage || value.data?.message || value.message || fallback
}
