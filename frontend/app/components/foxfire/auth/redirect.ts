/**
 * 登录/注册成功后的跳转目标：只接受站内路径，并排除登录、注册与第三方登录回调页自身，避免循环跳转。
 */
export function sanitizeRedirectPath(value: unknown): string {
  if (typeof value !== 'string') return '/dashboard'
  const normalized = value.replace(/\\/g, '/')
  if (!value.startsWith('/') || normalized.startsWith('//')) return '/dashboard'
  const path = normalized.split(/[?#]/, 1)[0] ?? ''
  if (path === '/login' || path === '/register' || path === '/oauth/callback') return '/dashboard'
  return value
}
