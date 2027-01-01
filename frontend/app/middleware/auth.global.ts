export default defineNuxtRouteMiddleware((to) => {
  const auth = useAuthStore()

  if (to.path === '/login' || to.path === '/register') {
    return navigateTo(
      {
        path: '/',
        query: {
          ...to.query,
          auth: to.path === '/login' ? 'login' : 'register',
        },
      },
      { replace: true },
    )
  }

  if (to.meta.auth === 'required' && !auth.isAuthenticated) {
    return navigateTo(
      {
        path: '/',
        query: { auth: 'login', redirect: to.fullPath },
      },
      { replace: true },
    )
  }
})
