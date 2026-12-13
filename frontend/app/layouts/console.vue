<script setup lang="ts">
import { computed, h, onMounted } from 'vue'
import type { DropdownOption, MenuOption } from 'naive-ui'
import BrandLink from '~/components/foxfire/shell/BrandLink.vue'
import LanguageSwitch from '~/components/foxfire/shell/LanguageSwitch.vue'
import ThemeToggle from '~/components/foxfire/shell/ThemeToggle.vue'
import UserAvatar from '~/components/foxfire/shell/UserAvatar.vue'
import { useSignOut } from '~/components/foxfire/shell/useSignOut'

const { t } = useI18n()
const route = useRoute()
const auth = useAuthStore()
const { signOut } = useSignOut()

const collapsed = useCookie<boolean | null>('foxfire_sider_collapsed', {
  maxAge: 60 * 60 * 24 * 365,
  sameSite: 'lax',
  path: '/',
})
const isCollapsed = computed(() => collapsed.value === true)

const displayName = computed(() => auth.user?.nickname || auth.user?.username || '')
const username = computed(() => auth.user?.username ?? '')
const avatarUrl = computed(() => auth.profile?.avatar_url ?? null)

const navItems = [
  { key: '/dashboard', label: 'foxfire.shell.nav.dashboard', icon: 'M3 10.5 12 3l9 7.5V21H3zM9 21v-6h6v6' },
  { key: '/closet', label: 'foxfire.shell.nav.closet', icon: 'M8 4 4 7l2 3 2-1v11h8V9l2 1 2-3-4-3-2 2h-4z' },
  { key: '/characters', label: 'foxfire.shell.nav.characters', icon: 'M12 4a4 4 0 1 0 0 8 4 4 0 0 0 0-8zM4 21a8 8 0 0 1 16 0' },
  { key: '/skinlib', label: 'foxfire.shell.nav.library', icon: 'M4 4h7v7H4zM13 4h7v7h-7zM4 13h7v7H4zM13 13h7v7h-7z' },
  { key: '/account', label: 'foxfire.shell.nav.account', icon: 'M4 7h9M17 7h3M4 17h3M11 17h9M4 12h16M15 5v4M7 15v4' },
]

const menuOptions = computed<MenuOption[]>(() =>
  navItems.map((item) => ({
    key: item.key,
    label: t(item.label),
    icon: () =>
      h(
        'svg',
        {
          viewBox: '0 0 24 24',
          fill: 'none',
          stroke: 'currentColor',
          'stroke-width': 1.75,
          'stroke-linecap': 'square',
          'aria-hidden': 'true',
        },
        [h('path', { d: item.icon })],
      ),
  })),
)

const activeKey = computed(() => {
  const match = navItems.find(
    (item) => route.path === item.key || route.path.startsWith(`${item.key}/`),
  )
  return match?.key ?? route.path
})

const userOptions = computed<DropdownOption[]>(() => [
  { key: 'account', label: t('foxfire.shell.nav.account') },
  { key: 'logout', label: t('foxfire.shell.logout') },
])

function setCollapsed(value: boolean) {
  collapsed.value = value
}

async function onMenuSelect(key: string | number) {
  await navigateTo(String(key))
}

async function onUserSelect(key: string | number) {
  if (key === 'logout') {
    signOut()
    return
  }
  await navigateTo('/account')
}

onMounted(async () => {
  if (!auth.isAuthenticated) return
  await auth.hydrate()
  if (!auth.profile) void auth.loadProfile()
})
</script>

<template>
  <div class="console">
    <aside class="console__sider" :class="{ 'is-collapsed': isCollapsed }">
      <div class="console__sider-inner" :class="{ 'is-collapsed': isCollapsed }">
        <BrandLink :compact="isCollapsed" />

        <NMenu
          class="console__menu"
          :collapsed="isCollapsed"
          :collapsed-icon-size="20"
          :collapsed-width="64"
          :options="menuOptions"
          :root-indent="18"
          :value="activeKey"
          @update:value="onMenuSelect"
        />

        <NDropdown
          :options="userOptions"
          placement="top-start"
          trigger="click"
          @select="onUserSelect"
        >
          <button
            class="console__user"
            type="button"
            :aria-label="t('foxfire.shell.accountMenu')"
          >
            <UserAvatar :name="displayName" :size="30" :src="avatarUrl" />
            <span v-if="!isCollapsed" class="console__user-text">
              <span class="console__user-name">{{ displayName }}</span>
              <span class="console__user-handle fx-mono">@{{ username }}</span>
            </span>
          </button>
        </NDropdown>
      </div>

      <button
        class="console__sider-trigger"
        type="button"
        :aria-label="t('foxfire.shell.menuToggle')"
        @click="setCollapsed(!isCollapsed)"
      >
        <svg
          aria-hidden="true"
          fill="none"
          stroke="currentColor"
          stroke-linecap="square"
          stroke-width="1.75"
          viewBox="0 0 24 24"
        >
          <path :d="isCollapsed ? 'm9 6 6 6-6 6' : 'm15 6-6 6 6 6'" />
        </svg>
      </button>
    </aside>

    <div class="console__main">
      <header class="console__topbar">
        <NButton
          class="console__menu-toggle"
          circle
          quaternary
          :aria-label="t('foxfire.shell.menuToggle')"
          @click="setCollapsed(!isCollapsed)"
        >
          <svg
            aria-hidden="true"
            fill="none"
            stroke="currentColor"
            stroke-linecap="square"
            stroke-width="1.75"
            viewBox="0 0 24 24"
          >
            <path d="M4 7h16M4 12h16M4 17h16" />
          </svg>
        </NButton>
        <div class="console__topbar-actions">
          <LanguageSwitch />
          <ThemeToggle />
        </div>
      </header>

      <main class="console__content fx-page">
        <slot />
      </main>
    </div>

    <nav class="console__tabbar" :aria-label="t('foxfire.shell.navLabel')">
      <NuxtLink
        v-for="item in navItems"
        :key="item.key"
        class="console__tab"
        :class="{ 'is-active': activeKey === item.key }"
        :to="item.key"
      >
        <svg
          aria-hidden="true"
          fill="none"
          stroke="currentColor"
          stroke-linecap="square"
          stroke-width="1.75"
          viewBox="0 0 24 24"
        >
          <path :d="item.icon" />
        </svg>
        <span>{{ t(item.label) }}</span>
      </NuxtLink>
    </nav>
  </div>
</template>

<style scoped>
.console {
  display: flex;
  min-height: 100svh;
  background: var(--fx-body);
  color: var(--fx-text);
}

.console__sider {
  position: sticky;
  top: 0;
  z-index: 10;
  display: flex;
  flex: none;
  flex-direction: column;
  align-self: flex-start;
  width: 236px;
  height: 100svh;
  background: var(--fx-card);
  border-right: 1px solid var(--fx-line);
  transition: width 0.2s;
}

.console__sider.is-collapsed {
  width: 64px;
}

.console__sider-inner {
  display: flex;
  flex-direction: column;
  box-sizing: border-box;
  height: 100%;
  padding: 18px 14px 14px;
}

.console__sider-inner.is-collapsed {
  padding-inline: 10px;
}

.console__sider-inner > :deep(.brand) {
  padding-left: 4px;
}

.console__sider-inner.is-collapsed > :deep(.brand) {
  justify-content: center;
  width: 100%;
  padding-left: 0;
}

.console__sider-trigger {
  position: absolute;
  top: 16px;
  right: -9px;
  z-index: 2;
  display: grid;
  width: 18px;
  height: 18px;
  padding: 0;
  place-items: center;
  color: var(--fx-muted);
  background: var(--fx-card);
  border: 1px solid var(--fx-line);
  border-radius: 50%;
  cursor: pointer;
}

.console__sider-trigger:hover {
  color: var(--fx-primary);
  border-color: var(--fx-primary);
}

.console__sider-trigger svg {
  width: 10px;
  height: 10px;
}

.console__menu {
  flex: 1;
  margin-top: 24px;
}

.console__user {
  display: flex;
  gap: 10px;
  align-items: center;
  width: 100%;
  padding: 8px;
  color: var(--fx-text);
  background: transparent;
  border: 1px solid transparent;
  border-radius: var(--fx-radius);
  cursor: pointer;
  font: inherit;
  text-align: left;
}

.console__user:hover {
  background: var(--fx-card-muted);
  border-color: var(--fx-line);
}

.console__user-text {
  display: flex;
  flex-direction: column;
  min-width: 0;
}

.console__user-name {
  overflow: hidden;
  font-size: 13px;
  font-weight: 600;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.console__user-handle {
  overflow: hidden;
  color: var(--fx-muted);
  font-size: 11px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.console__main {
  display: flex;
  flex: 1;
  flex-direction: column;
  min-width: 0;
}

.console__topbar {
  position: sticky;
  top: 0;
  z-index: 20;
  display: flex;
  align-items: center;
  justify-content: space-between;
  height: 56px;
  padding: 0 20px;
  background: var(--fx-card);
  border-bottom: 1px solid var(--fx-line);
}

.console__topbar-actions {
  display: flex;
  gap: 4px;
  align-items: center;
}

.console__content {
  flex: 1;
  padding-top: 28px;
  padding-bottom: 56px;
}

.console__tabbar {
  display: none;
}

@media (max-width: 767px) {
  .console__sider,
  .console__menu-toggle {
    display: none;
  }

  .console__topbar {
    padding: 0 12px;
  }

  .console__content {
    padding-bottom: 96px;
  }

  .console__tabbar {
    position: fixed;
    right: 0;
    bottom: 0;
    left: 0;
    z-index: 30;
    display: grid;
    grid-template-columns: repeat(5, 1fr);
    padding: 6px 6px calc(6px + env(safe-area-inset-bottom));
    background: var(--fx-card);
    border-top: 1px solid var(--fx-line);
  }

  .console__tab {
    display: flex;
    flex-direction: column;
    gap: 3px;
    align-items: center;
    padding: 6px 0;
    color: var(--fx-muted);
    font-size: 11px;
    text-decoration: none;
    border-radius: 8px;
  }

  .console__tab svg {
    width: 20px;
    height: 20px;
  }

  .console__tab.is-active {
    color: var(--fx-primary);
  }
}
</style>
