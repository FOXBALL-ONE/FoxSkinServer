/**
 * 退出登录：危险操作，统一用 useDialog().warning 二次确认。
 */
export function useSignOut() {
  const dialog = useDialog()
  const auth = useAuthStore()
  const { t } = useI18n()

  function signOut() {
    dialog.warning({
      title: t('foxfire.shell.logoutConfirmTitle'),
      content: t('foxfire.shell.logoutConfirmContent'),
      positiveText: t('foxfire.shell.logoutConfirmOk'),
      negativeText: t('foxfire.common.cancel'),
      onPositiveClick: async () => {
        await auth.logout()
        await navigateTo('/')
      },
    })
  }

  return { signOut }
}
