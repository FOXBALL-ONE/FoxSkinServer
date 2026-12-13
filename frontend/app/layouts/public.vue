<script setup lang="ts">
import { computed, onMounted } from 'vue'
import type { DropdownOption } from 'naive-ui'
import BrandLink from '~/components/foxfire/shell/BrandLink.vue'
import LanguageSwitch from '~/components/foxfire/shell/LanguageSwitch.vue'
import ThemeToggle from '~/components/foxfire/shell/ThemeToggle.vue'
import UserAvatar from '~/components/foxfire/shell/UserAvatar.vue'
import { useSignOut } from '~/components/foxfire/shell/useSignOut'

const { t } = useI18n()
const route = useRoute()
const auth = useAuthStore()
const runtimeConfig = useRuntimeConfig()
const { signOut } = useSignOut()

const icpText = computed(() => String(runtimeConfig.public.icpText ?? '').trim())
const icpUrl = computed(() => String(runtimeConfig.public.icpUrl ?? '').trim())
const displayName = computed(() => auth.user?.nickname || auth.user?.username || '')
const avatarUrl = computed(() => auth.profile?.avatar_url ?? null)

const userOptions = computed<DropdownOption[]>(() => [
  { key: 'home', label: t('foxfire.shell.nav.dashboard') },
  { key: 'account', label: t('foxfire.shell.nav.account') },
  { key: 'logout', label: t('foxfire.shell.logout') },
])

function isActive(path: string) {
  if (path === '/') return route.path === '/'
  return route.path === path || route.path.startsWith(`${path}/`)
}

async function openLogin() {
  await navigateTo({
    path: route.path,
    query: {
      ...route.query,
      auth: 'login',
      ...(route.path === '/' ? {} : { redirect: route.fullPath }),
    },
  })
}

async function onUserSelect(key: string | number) {
  if (key === 'logout') {
    signOut()
    return
  }
  await navigateTo(key === 'account' ? '/account' : '/dashboard')
}

onMounted(async () => {
  if (!auth.isAuthenticated) return
  await auth.hydrate()
  if (!auth.profile) void auth.loadProfile()
})
</script>

<template>
  <div class="public-shell">
    <header class="topbar">
      <div class="fx-page topbar__inner">
        <BrandLink />

        <nav class="topbar__nav" :aria-label="t('foxfire.shell.navLabel')">
          <NuxtLink :class="{ 'is-active': isActive('/') }" to="/">
            {{ t('foxfire.shell.nav.home') }}
          </NuxtLink>
          <NuxtLink :class="{ 'is-active': isActive('/skinlib') }" to="/skinlib">
            {{ t('foxfire.shell.nav.library') }}
          </NuxtLink>
        </nav>

        <div class="topbar__actions">
          <LanguageSwitch />
          <ThemeToggle />

          <NDropdown
            v-if="auth.isAuthenticated"
            :options="userOptions"
            trigger="click"
            @select="onUserSelect"
          >
            <button
              class="topbar__user"
              type="button"
              :aria-label="t('foxfire.shell.accountMenu')"
            >
              <UserAvatar :name="displayName" :size="30" :src="avatarUrl" />
              <span class="topbar__user-name">{{ displayName }}</span>
              <svg
                aria-hidden="true"
                fill="none"
                stroke="currentColor"
                stroke-linecap="square"
                stroke-width="1.75"
                viewBox="0 0 24 24"
              >
                <path d="m8 10 4 4 4-4" />
              </svg>
            </button>
          </NDropdown>
          <NButton v-else size="small" type="primary" @click="openLogin">
            {{ t('foxfire.shell.login') }}
          </NButton>
        </div>
      </div>
    </header>

    <main class="public-shell__main">
      <slot />
    </main>

    <footer class="footer">
      <div class="fx-page footer__inner">
        <div class="footer__brand">
          <BrandLink />
          <p class="footer__tagline">{{ t('foxfire.shell.tagline') }}</p>
        </div>
        <p v-if="icpText" class="footer__icp">
          <a
            v-if="icpUrl"
            :href="icpUrl"
            rel="noopener noreferrer"
            target="_blank"
          >{{ icpText }}</a>
          <span v-else>{{ icpText }}</span>
        </p>
      </div>
    </footer>
  </div>
</template>

<style scoped>
.public-shell {
  display: flex;
  flex-direction: column;
  min-height: 100svh;
  background: var(--fx-body);
  color: var(--fx-text);
}

.topbar {
  position: sticky;
  top: 0;
  z-index: 30;
  background: var(--fx-card);
  border-bottom: 1px solid var(--fx-line);
}

.topbar__inner {
  display: flex;
  gap: 16px;
  align-items: center;
  height: 64px;
}

.topbar__nav {
  display: flex;
  gap: 2px;
  align-items: center;
}

.topbar__nav a {
  padding: 6px 10px;
  color: var(--fx-muted);
  font-size: 14px;
  text-decoration: none;
  border-radius: 8px;
  transition: color 0.2s, background-color 0.2s;
}

.topbar__nav a:hover {
  color: var(--fx-text);
  background: var(--fx-card-muted);
}

.topbar__nav a.is-active {
  color: var(--fx-primary);
  background: var(--fx-primary-soft);
}

.topbar__actions {
  display: flex;
  gap: 4px;
  align-items: center;
  margin-left: auto;
}

.topbar__user {
  display: inline-flex;
  gap: 8px;
  align-items: center;
  padding: 4px 10px 4px 4px;
  color: var(--fx-text);
  background: transparent;
  border: 1px solid transparent;
  border-radius: 999px;
  cursor: pointer;
  font: inherit;
}

.topbar__user:hover {
  background: var(--fx-card-muted);
  border-color: var(--fx-line);
}

.topbar__user svg {
  width: 14px;
  height: 14px;
  color: var(--fx-muted);
}

.topbar__user-name {
  max-width: 120px;
  overflow: hidden;
  font-size: 13px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.public-shell__main {
  flex: 1;
}

.footer {
  padding: 28px 0;
  background: var(--fx-card);
  border-top: 1px solid var(--fx-line);
}

.footer__inner {
  display: flex;
  flex-wrap: wrap;
  gap: 12px 24px;
  align-items: center;
  justify-content: space-between;
}

.footer__brand {
  display: flex;
  flex-wrap: wrap;
  gap: 8px 16px;
  align-items: center;
}

.footer__tagline {
  margin: 0;
  color: var(--fx-muted);
  font-size: 13px;
}

.footer__icp {
  margin: 0;
  color: var(--fx-muted);
  font-size: 12px;
}

.footer__icp a {
  color: inherit;
  text-decoration: none;
}

.footer__icp a:hover {
  color: var(--fx-primary);
  text-decoration: underline;
}

@media (max-width: 640px) {
  .topbar__inner {
    gap: 8px;
    height: 58px;
  }

  .topbar__nav a {
    padding: 6px 8px;
    font-size: 13px;
  }

  .topbar__user-name {
    display: none;
  }
}

@media (max-width: 420px) {
  .topbar__inner :deep(.brand__name) {
    display: none;
  }

  .topbar__nav a {
    padding: 6px;
  }
}
</style>
