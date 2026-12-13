<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import FoxMark from '~/components/foxfire/shell/FoxMark.vue'
import TextureCard from '~/components/foxfire/texture/TextureCard.vue'
import SkinViewer3D from '~/components/foxfire/viewer/SkinViewer3D.vue'
import { useTextureLookup } from '~/components/foxfire/texture/useTextureLookup'
import { describeTextureError } from '~/components/foxfire/texture/textureError'
import type {
  ClosetTexture,
  LibraryTexture,
  LibraryTextureList,
} from '~/types/texture'

definePageMeta({ layout: 'public' })

/** 首页只展示最新的一小批公开材质。 */
const LATEST_SIZE = 8
/** 探活请求的超时时间，避免接口无响应时一直停在「检测中」。 */
const HEALTH_TIMEOUT = 4000

type CopyState = 'idle' | 'copied' | 'failed'
type ServiceStatus = 'checking' | 'online' | 'offline' | 'unknown'
type LatestState = 'loading' | 'ready' | 'empty' | 'error'

const { t } = useI18n()
const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const http = useHttp()
const runtimeConfig = useRuntimeConfig()
const requestUrl = useRequestURL()
const { remember } = useTextureLookup()

const apiBase = String(runtimeConfig.public.apiBase ?? '/api')
  .trim()
  .replace(/\/+$/, '')

/**
 * 探活地址：先按约定访问 apiBase 下的 actuator，失败时再试部署根路径上的 actuator。
 * 后端的 management 端点默认挂在服务器根路径，反向代理不一定把它并入 /api。
 */
const healthUrls = computed(() => {
  const urls = [`${apiBase}/actuator/health`]
  try {
    const root = `${new URL(apiBase, requestUrl.origin).origin}/actuator/health`
    if (root !== urls[0]) urls.push(root)
  } catch {
    // apiBase 无法解析时只保留第一个地址。
  }
  return urls
})

/** authlib-injector 的根地址：apiBase 之后紧跟 yggdrasil，相对地址补上当前站点来源。 */
const yggdrasilRoot = computed(() => {
  const root = `${apiBase}/yggdrasil`
  if (/^https?:\/\//i.test(root)) return root
  try {
    return new URL(root, requestUrl.origin).toString()
  } catch {
    return root
  }
})

const latest = ref<LibraryTexture[]>([])
const latestState = ref<LatestState>('loading')
const latestError = ref('')

const heroSkin = computed(() => latest.value.find((item) => item.type !== 'cape') ?? null)

const copyState = ref<CopyState>('idle')
const serviceStatus = ref<ServiceStatus>('checking')
let copyTimer: ReturnType<typeof setTimeout> | null = null

const STATUS_LABEL_KEYS = {
  checking: 'foxfire.library.home.statusChecking',
  online: 'foxfire.library.home.statusOnline',
  offline: 'foxfire.library.home.statusOffline',
  unknown: 'foxfire.library.home.statusUnknown',
} as const

const statusLabel = computed(() => t(STATUS_LABEL_KEYS[serviceStatus.value]))

const copyLabel = computed(() => {
  if (copyState.value === 'copied') return t('foxfire.library.home.copied')
  if (copyState.value === 'failed') return t('foxfire.library.home.copyFailed')
  return t('foxfire.library.home.copy')
})

const steps = computed(() => [
  {
    title: t('foxfire.library.home.step1Title'),
    text: t('foxfire.library.home.step1Text'),
  },
  {
    title: t('foxfire.library.home.step2Title'),
    text: t('foxfire.library.home.step2Text'),
  },
  {
    title: t('foxfire.library.home.step3Title'),
    text: t('foxfire.library.home.step3Text'),
  },
])

useHead(() => ({
  title: `${t('foxfire.library.home.pageTitle')} · ${t('foxfire.shell.brand')}`,
  meta: [{ name: 'description', content: t('foxfire.library.home.pageDescription') }],
}))

async function loadLatest() {
  latestState.value = 'loading'
  latestError.value = ''
  try {
    const data = await http.get<LibraryTextureList>('/skinlib', {
      page: 1,
      size: LATEST_SIZE,
    })
    latest.value = data.list
    latestState.value = data.list.length > 0 ? 'ready' : 'empty'
  } catch (error) {
    latest.value = []
    latestError.value = describeTextureError(error, t('foxfire.library.home.latestFailed'))
    latestState.value = 'error'
  }
}

async function probeService() {
  serviceStatus.value = 'checking'
  for (const url of healthUrls.value) {
    try {
      const health = await $fetch<{ status?: string }>(url, { timeout: HEALTH_TIMEOUT })
      serviceStatus.value = health?.status === 'UP' ? 'online' : 'offline'
      return
    } catch {
      // 当前地址不可用时继续尝试下一个候选地址。
    }
  }
  serviceStatus.value = 'unknown'
}

async function copyYggdrasil() {
  try {
    if (!navigator.clipboard) throw new Error('clipboard unavailable')
    await navigator.clipboard.writeText(yggdrasilRoot.value)
    copyState.value = 'copied'
  } catch {
    copyState.value = 'failed'
  }
  if (copyTimer) clearTimeout(copyTimer)
  copyTimer = setTimeout(() => {
    copyState.value = 'idle'
  }, 2400)
}

function openLogin() {
  void router.push({ query: { ...route.query, auth: 'login' } })
}

function openTexture(texture: LibraryTexture | ClosetTexture) {
  const id = 'texture_id' in texture ? texture.texture_id : texture.id
  remember(texture)
  void router.push({ query: { ...route.query, texture: String(id) } })
}

onMounted(() => {
  void loadLatest()
  void probeService()
})

onBeforeUnmount(() => {
  if (copyTimer) clearTimeout(copyTimer)
})
</script>

<template>
  <main class="fx-home">
    <section class="fx-home__hero fx-page">
      <div class="fx-home__copy">
        <p class="fx-home__kicker">
          <FoxMark :size="18" />
          <span>{{ t('foxfire.library.home.kicker') }}</span>
        </p>
        <h1 class="fx-home__title">{{ t('foxfire.library.home.title') }}</h1>
        <p class="fx-home__lead">{{ t('foxfire.library.home.lead') }}</p>
        <div class="fx-home__actions">
          <NButton
            v-if="auth.isAuthenticated"
            size="large"
            type="primary"
            @click="navigateTo('/dashboard')"
          >
            {{ t('foxfire.library.home.userPrimary') }}
          </NButton>
          <NButton v-else size="large" type="primary" @click="navigateTo('/skinlib')">
            {{ t('foxfire.library.home.guestPrimary') }}
          </NButton>
          <NButton
            v-if="auth.isAuthenticated"
            size="large"
            @click="navigateTo('/closet')"
          >
            {{ t('foxfire.library.home.userSecondary') }}
          </NButton>
          <NButton v-else size="large" @click="openLogin">
            {{ t('foxfire.library.home.guestSecondary') }}
          </NButton>
        </div>
      </div>

      <div class="fx-home__stage fx-card">
        <div class="fx-home__stage-head">
          <span class="fx-home__stage-label">{{ t('foxfire.library.home.previewLabel') }}</span>
          <span v-if="heroSkin" class="fx-home__stage-name">{{ heroSkin.name }}</span>
        </div>
        <div v-if="heroSkin" class="fx-home__viewer">
          <SkinViewer3D :skin-hash="heroSkin.hash" :model="heroSkin.type" />
        </div>
        <div v-else-if="latestState === 'loading'" class="fx-home__viewer">
          <NSkeleton height="100%" :sharp="false" />
        </div>
        <div v-else class="fx-home__viewer fx-home__viewer--empty">
          <FoxMark :size="48" />
          <p class="fx-home__viewer-note">{{ t('foxfire.library.home.previewUnavailable') }}</p>
        </div>
      </div>
    </section>

    <section class="fx-home__section fx-page">
      <div class="fx-home__head">
        <div class="fx-home__head-text">
          <div class="fx-pixel-rule fx-home__rule" />
          <p class="fx-home__eyebrow">{{ t('foxfire.library.home.latestKicker') }}</p>
          <h2 class="fx-home__heading">{{ t('foxfire.library.home.latestTitle') }}</h2>
          <p class="fx-home__section-lead">{{ t('foxfire.library.home.latestLead') }}</p>
        </div>
        <NuxtLink class="fx-home__more" to="/skinlib">
          <span>{{ t('foxfire.library.home.viewAll') }}</span>
          <svg
            aria-hidden="true"
            fill="none"
            stroke="currentColor"
            stroke-linecap="square"
            stroke-width="1.75"
            viewBox="0 0 24 24"
          >
            <path d="M5 12h14M13 6l6 6-6 6" />
          </svg>
        </NuxtLink>
      </div>

      <div v-if="latestState === 'loading'" class="fx-grid fx-home__grid">
        <NSkeleton v-for="index in 4" :key="index" height="300px" :sharp="false" />
      </div>
      <div v-else-if="latestState === 'error'" class="fx-home__state">
        <p class="fx-home__state-text">{{ latestError }}</p>
        <NButton @click="loadLatest">{{ t('foxfire.common.retry') }}</NButton>
      </div>
      <div v-else-if="latestState === 'empty'" class="fx-home__state fx-home__state--center">
        <NEmpty :description="t('foxfire.library.home.latestEmpty')" />
      </div>
      <div v-else class="fx-grid fx-home__grid">
        <TextureCard
          v-for="item in latest"
          :key="item.id"
          :texture="item"
          @select="openTexture"
        />
      </div>
    </section>

    <section class="fx-home__section fx-page">
      <div class="fx-home__head">
        <div class="fx-home__head-text">
          <div class="fx-pixel-rule fx-home__rule" />
          <p class="fx-home__eyebrow">{{ t('foxfire.library.home.guideKicker') }}</p>
          <h2 class="fx-home__heading">{{ t('foxfire.library.home.guideTitle') }}</h2>
          <p class="fx-home__section-lead">{{ t('foxfire.library.home.guideLead') }}</p>
        </div>
      </div>

      <div class="fx-home__guide fx-card">
        <div class="fx-home__api">
          <div class="fx-home__api-text">
            <span class="fx-home__api-label">{{ t('foxfire.library.home.apiRootLabel') }}</span>
            <code class="fx-mono fx-home__api-url">{{ yggdrasilRoot }}</code>
          </div>
          <NButton
            :type="copyState === 'copied' ? 'primary' : 'default'"
            @click="copyYggdrasil"
          >
            {{ copyLabel }}
          </NButton>
        </div>

        <p
          class="fx-home__status"
          :class="`fx-home__status--${serviceStatus}`"
          role="status"
        >
          <span class="fx-home__dot" aria-hidden="true" />
          {{ statusLabel }}
        </p>

        <ol class="fx-home__steps" role="list">
          <li v-for="(step, index) in steps" :key="step.title" class="fx-home__step">
            <span class="fx-home__step-no fx-mono">{{ index + 1 }}</span>
            <div class="fx-home__step-body">
              <h3 class="fx-home__step-title">{{ step.title }}</h3>
              <p class="fx-home__step-text">{{ step.text }}</p>
            </div>
          </li>
        </ol>
      </div>
    </section>
  </main>
</template>

<style scoped>
.fx-home {
  padding-bottom: 72px;
}

.fx-home__hero {
  display: grid;
  grid-template-columns: minmax(0, 1fr);
  gap: 32px;
  align-items: center;
  padding-block: 48px 24px;
}

.fx-home__kicker {
  display: flex;
  gap: 8px;
  align-items: center;
  margin: 0 0 14px;
  color: var(--fx-muted);
  font-size: 13px;
  letter-spacing: 0.02em;
}

.fx-home__title {
  margin: 0;
  color: var(--fx-text);
  font-size: clamp(34px, 5.2vw, 54px);
  font-weight: 700;
  letter-spacing: -0.02em;
  line-height: 1.12;
}

.fx-home__lead {
  max-width: 46ch;
  margin: 18px 0 0;
  color: var(--fx-text-soft);
  font-size: 16px;
  line-height: 1.75;
}

.fx-home__actions {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  margin-top: 28px;
}

.fx-home__stage {
  width: 100%;
  max-width: 440px;
  padding: 12px;
  justify-self: center;
}

.fx-home__stage-head {
  display: flex;
  gap: 12px;
  align-items: baseline;
  justify-content: space-between;
  padding: 2px 2px 10px;
}

.fx-home__stage-label {
  color: var(--fx-muted);
  font-size: 12px;
  letter-spacing: 0.08em;
  text-transform: uppercase;
}

.fx-home__stage-name {
  overflow: hidden;
  color: var(--fx-text);
  font-size: 13px;
  font-weight: 600;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.fx-home__viewer {
  position: relative;
  aspect-ratio: 1 / 1;
  overflow: hidden;
  border-radius: var(--fx-radius-card);
}

.fx-home__viewer--empty {
  display: flex;
  flex-direction: column;
  gap: 12px;
  align-items: center;
  justify-content: center;
  background: var(--fx-card-muted);
}

.fx-home__viewer-note {
  margin: 0;
  color: var(--fx-muted);
  font-size: 13px;
}

.fx-home__section {
  padding-block: 40px;
}

.fx-home__head {
  display: flex;
  flex-wrap: wrap;
  gap: 12px 24px;
  align-items: flex-end;
  justify-content: space-between;
  margin-bottom: 24px;
}

.fx-home__head-text {
  min-width: 0;
}

.fx-home__rule {
  width: 96px;
  margin-bottom: 16px;
}

.fx-home__eyebrow {
  margin: 0 0 6px;
  color: var(--fx-primary);
  font-size: 12px;
  font-weight: 600;
  letter-spacing: 0.14em;
  text-transform: uppercase;
}

.fx-home__heading {
  margin: 0;
  color: var(--fx-text);
  font-size: clamp(24px, 3vw, 32px);
  font-weight: 700;
  letter-spacing: -0.01em;
  line-height: 1.25;
}

.fx-home__section-lead {
  max-width: 56ch;
  margin: 8px 0 0;
  color: var(--fx-muted);
  font-size: 14px;
}

.fx-home__more {
  display: inline-flex;
  flex: none;
  gap: 8px;
  align-items: center;
  padding: 8px 14px;
  color: var(--fx-text);
  font-size: 13px;
  text-decoration: none;
  background: var(--fx-card);
  border: 1px solid var(--fx-line);
  border-radius: var(--fx-radius);
  transition: color 0.2s, border-color 0.2s;
}

.fx-home__more:hover {
  color: var(--fx-primary);
  border-color: var(--fx-primary);
}

.fx-home__more svg {
  width: 16px;
  height: 16px;
}

.fx-home__state {
  display: flex;
  gap: 16px;
  align-items: center;
  justify-content: space-between;
  padding: 24px;
  background: var(--fx-card);
  border: 1px solid var(--fx-line);
  border-radius: var(--fx-radius-card);
}

.fx-home__state--center {
  justify-content: center;
}

.fx-home__state-text {
  margin: 0;
  color: var(--fx-error);
  font-size: 14px;
}

.fx-home__guide {
  display: grid;
  gap: 20px;
  padding: clamp(16px, 3vw, 24px);
}

.fx-home__api {
  display: flex;
  flex-wrap: wrap;
  gap: 12px 16px;
  align-items: center;
  justify-content: space-between;
}

.fx-home__api-text {
  flex: 1 1 320px;
  min-width: 0;
}

.fx-home__api-label {
  display: block;
  margin-bottom: 4px;
  color: var(--fx-muted);
  font-size: 12px;
  letter-spacing: 0.06em;
}

.fx-home__api-url {
  display: block;
  overflow-wrap: anywhere;
  color: var(--fx-text);
  font-size: 14px;
}

.fx-home__status {
  display: flex;
  gap: 8px;
  align-items: center;
  margin: 0;
  color: var(--fx-muted);
  font-size: 13px;
}

.fx-home__dot {
  flex: none;
  width: 8px;
  height: 8px;
  background: var(--fx-muted);
  border-radius: 50%;
}

.fx-home__status--online .fx-home__dot {
  background: var(--fx-success);
}

.fx-home__status--offline .fx-home__dot {
  background: var(--fx-error);
}

.fx-home__status--checking .fx-home__dot {
  background: var(--fx-warning);
}

.fx-home__steps {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(220px, 1fr));
  gap: 16px;
  margin: 0;
  padding: 0;
  list-style: none;
}

.fx-home__step {
  display: flex;
  gap: 12px;
  padding: 14px;
  background: var(--fx-card-muted);
  border: 1px solid var(--fx-line);
  border-radius: var(--fx-radius);
}

.fx-home__step-no {
  display: grid;
  flex: none;
  width: 26px;
  height: 26px;
  color: var(--fx-primary);
  background: var(--fx-primary-soft);
  border-radius: 8px;
  place-items: center;
  font-size: 13px;
}

.fx-home__step-title {
  margin: 0;
  color: var(--fx-text);
  font-size: 14px;
  font-weight: 600;
}

.fx-home__step-text {
  margin: 6px 0 0;
  color: var(--fx-muted);
  font-size: 13px;
  line-height: 1.7;
}

@media (min-width: 900px) {
  .fx-home__hero {
    grid-template-columns: minmax(0, 1.1fr) minmax(0, 0.9fr);
    gap: 56px;
    padding-block: 72px 40px;
  }

  .fx-home__stage {
    justify-self: end;
  }
}
</style>
