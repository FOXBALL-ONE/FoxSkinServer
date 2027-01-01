interface HttpErrorShape {
  statusMessage?: string
  message?: string
  data?: { message?: string; statusMessage?: string }
}

/** 取出后端业务错误文案：优先 data.message，其次 statusMessage。 */
export function errorMessage(error: unknown, fallback: string): string {
  const value = error as HttpErrorShape | null
  return value?.data?.message || value?.statusMessage || value?.message || fallback
}

export async function copyText(text: string): Promise<boolean> {
  try {
    await navigator.clipboard.writeText(text)
    return true
  } catch {
    return false
  }
}
