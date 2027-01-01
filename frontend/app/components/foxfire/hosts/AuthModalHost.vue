<script setup lang="ts">
import { computed, onMounted, watch } from 'vue'
import LoginModal from '~/components/foxfire/auth/LoginModal.vue'
import RegisterModal from '~/components/foxfire/auth/RegisterModal.vue'
import { sanitizeRedirectPath } from '~/components/foxfire/auth/redirect'

const authModal = useModalQuery<'login' | 'register'>('auth')

defineExpose({ authModal })

const auth = useAuthStore()
const route = useRoute()
const router = useRouter()
const authMode = authModal.value

const mode = computed<'login' | 'register' | null>(() =>
  authMode.value === 'login' || authMode.value === 'register' ? authMode.value : null,
)
const redirectPath = computed(() => sanitizeRedirectPath(route.query.redirect))

async function clearAuthQuery() {
  auth.cancelTotp()
  const { auth: removedAuth, redirect: removedRedirect, ...rest } = route.query
  if (removedAuth === undefined && removedRedirect === undefined) return
  await router.replace({ query: rest })
}

async function finish() {
  await navigateTo(redirectPath.value, { replace: true })
}

function switchTo(next: 'login' | 'register') {
  void authModal.open(next)
}

onMounted(() => {
  if (mode.value && auth.isAuthenticated) void finish()
})

watch([mode, () => auth.isAuthenticated], ([currentMode, authenticated]) => {
  if (currentMode && authenticated) void finish()
})
</script>

<template>
  <!-- 登录/注册弹窗只在客户端挂载：NModal 在 SSR 与客户端的渲染树不一致，深链直开会 hydration 不匹配。 -->
  <ClientOnly>
    <LoginModal
      v-if="mode === 'login' && !auth.isAuthenticated"
      :redirect="redirectPath"
      @close="clearAuthQuery"
      @switch="switchTo('register')"
    />
    <RegisterModal
      v-else-if="mode === 'register' && !auth.isAuthenticated"
      @close="clearAuthQuery"
      @switch="switchTo('login')"
    />
  </ClientOnly>
</template>
