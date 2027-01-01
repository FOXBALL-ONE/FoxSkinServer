/**
 * 页面内操作的登录拦截：已登录返回 true，否则跳转到登录弹窗并返回 false。
 */
export function useRequireLogin() {
  const auth = useAuthStore()
  const route = useRoute()

  function ensureLogin(): boolean {
    if (auth.isAuthenticated) return true
    void navigateTo({
      path: '/',
      query: { auth: 'login', redirect: route.fullPath },
    })
    return false
  }

  return { ensureLogin }
}
