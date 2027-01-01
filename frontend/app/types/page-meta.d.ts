export {}

declare global {
  interface PageMeta {
    /** 页面需要登录；未登录时由全局中间件跳转到登录弹窗。 */
    auth?: 'required'
  }
}
