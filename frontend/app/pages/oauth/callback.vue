<script setup lang="ts">
import { onMounted, ref } from 'vue'
import BrandLink from '~/components/foxfire/shell/BrandLink.vue'
import { sanitizeRedirectPath } from '~/components/foxfire/auth/redirect'

definePageMeta({ layout: false })

const { t } = useI18n()
const auth = useAuthStore()

const working = ref(true)
const errorMessage = ref('')

onMounted(async () => {
  const params = new URLSearchParams(window.location.hash.replace(/^#/, ''))
  history.replaceState(null, '', window.location.pathname + window.location.search)

  const failure = params.get('error')
  if (failure) {
    errorMessage.value = failure
    working.value = false
    return
  }

  if (params.get('bind') === 'ok') {
    await navigateTo(
      { path: '/account', query: { bound: params.get('provider') ?? '' } },
      { replace: true },
    )
    return
  }

  const token = params.get('token')
  if (!token) {
    errorMessage.value = t('foxfire.auth.oauth.missingPayload')
    working.value = false
    return
  }

  try {
    await auth.applyOAuthToken(token)
    await navigateTo(sanitizeRedirectPath(params.get('redirect')), { replace: true })
  } catch {
    await auth.logout()
    errorMessage.value = t('foxfire.auth.oauth.failed')
    working.value = false
  }
})

async function retryLogin() {
  await navigateTo({ path: '/', query: { auth: 'login' } })
}

async function backHome() {
  await navigateTo('/')
}
</script>

<template>
  <main class="oauth-callback">
    <div class="oauth-callback__card fx-card">
      <BrandLink class="oauth-callback__brand" />

      <template v-if="working">
        <span class="oauth-callback__spinner" aria-hidden="true" />
        <h1 class="oauth-callback__title">{{ t('foxfire.auth.oauth.working') }}</h1>
        <p class="oauth-callback__hint">{{ t('foxfire.auth.oauth.workingHint') }}</p>
      </template>

      <template v-else>
        <h1 class="oauth-callback__title">{{ t('foxfire.auth.oauth.errorTitle') }}</h1>
        <p class="oauth-callback__error" role="alert">{{ errorMessage }}</p>
        <div class="oauth-callback__actions">
          <NButton type="primary" @click="retryLogin">
            {{ t('foxfire.auth.oauth.retryLogin') }}
          </NButton>
          <NButton @click="backHome">{{ t('foxfire.auth.oauth.backHome') }}</NButton>
        </div>
      </template>
    </div>
  </main>
</template>

<style scoped>
.oauth-callback {
  display: grid;
  min-height: 100svh;
  padding: 24px;
  place-content: center;
  background: var(--fx-body);
  color: var(--fx-text);
}

.oauth-callback__card {
  width: min(100%, 380px);
  box-sizing: border-box;
  padding: 32px 28px;
  text-align: center;
}

.oauth-callback__brand {
  justify-content: center;
  margin-bottom: 24px;
}

.oauth-callback__title {
  margin: 0;
  font-size: 20px;
  font-weight: 700;
  line-height: 1.3;
}

.oauth-callback__hint,
.oauth-callback__error {
  margin: 10px 0 0;
  font-size: 14px;
  line-height: 1.7;
}

.oauth-callback__hint {
  color: var(--fx-muted);
}

.oauth-callback__error {
  color: var(--fx-error);
}

.oauth-callback__spinner {
  display: block;
  width: 26px;
  height: 26px;
  margin: 0 auto 18px;
  border: 2px solid var(--fx-line);
  border-top-color: var(--fx-primary);
  border-radius: 50%;
  animation: fx-oauth-spin 0.8s linear infinite;
}

.oauth-callback__actions {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  justify-content: center;
  margin-top: 24px;
}

@keyframes fx-oauth-spin {
  to {
    transform: rotate(360deg);
  }
}

@media (prefers-reduced-motion: reduce) {
  .oauth-callback__spinner {
    animation-duration: 0.01ms;
  }
}
</style>
