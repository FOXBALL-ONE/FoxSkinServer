<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { NButton, NSkeleton, NTabPane, NTabs } from 'naive-ui'
import PageHeader from '~/components/foxfire/shell/PageHeader.vue'
import AccountDetailsCard from '~/components/foxfire/account/AccountDetailsCard.vue'
import AccountIdentityCard from '~/components/foxfire/account/AccountIdentityCard.vue'
import AccountPreferencesCard from '~/components/foxfire/account/AccountPreferencesCard.vue'
import ConnectionsCard from '~/components/foxfire/account/ConnectionsCard.vue'
import MojangBindingsCard from '~/components/foxfire/account/MojangBindingsCard.vue'
import PasskeyCard from '~/components/foxfire/account/PasskeyCard.vue'
import PasswordCard from '~/components/foxfire/account/PasswordCard.vue'
import SkinStationBindingsCard from '~/components/foxfire/account/SkinStationBindingsCard.vue'
import TotpCard from '~/components/foxfire/account/TotpCard.vue'

definePageMeta({ layout: 'console', auth: 'required' })

type TabName = 'profile' | 'security' | 'bindings'

const { t } = useI18n()
const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const message = useMessage()

const activeTab = ref<TabName>('profile')
const loading = ref(true)
const loadError = ref<string | null>(null)

useHead(() => ({
  title: `${t('foxfire.account.title')} · ${t('foxfire.shell.brand')}`,
}))

async function loadProfile() {
  loading.value = true
  loadError.value = null
  if (!auth.profile) {
    const profile = await auth.loadProfile()
    if (!profile) {
      loadError.value = auth.lastError ?? t('foxfire.account.loadFailed')
    }
  }
  loading.value = false
}

function providerName(providerId: string) {
  return auth.oauthProviders.find((item) => item.id === providerId)?.display_name ?? providerId
}

async function consumeBoundQuery() {
  const raw = route.query.bound
  const bound = Array.isArray(raw) ? raw[0] : raw
  if (typeof bound !== 'string' || !bound) return
  activeTab.value = 'bindings'
  try {
    await auth.loadOauthProviders()
    await auth.loadConnections()
  } catch {
    // 绑定列表的失败由账号绑定卡片自己展示，这里不重复提示。
  }
  message.success(
    t('foxfire.account.bindings.boundOk', { provider: providerName(bound) }),
  )
  const query = { ...route.query }
  delete query.bound
  await router.replace({ path: '/account', query })
}

onMounted(async () => {
  await loadProfile()
  await consumeBoundQuery()
})
</script>

<template>
  <div class="fx-account">
    <PageHeader
      :title="t('foxfire.account.title')"
      :description="t('foxfire.account.description')"
    />

    <NSkeleton v-if="loading" text :repeat="6" />

    <div v-else-if="loadError" class="fx-account__state">
      <p class="fx-account__state-text">{{ loadError }}</p>
      <NButton @click="loadProfile">{{ t('foxfire.common.retry') }}</NButton>
    </div>

    <NTabs v-else v-model:value="activeTab" class="fx-account__tabs" type="line" animated>
      <NTabPane name="profile" :tab="t('foxfire.account.tabs.profile')">
        <div class="fx-account__grid">
          <AccountIdentityCard class="fx-account__wide" />
          <AccountDetailsCard />
          <AccountPreferencesCard />
        </div>
      </NTabPane>

      <NTabPane name="security" :tab="t('foxfire.account.tabs.security')">
        <div class="fx-account__stack">
          <PasswordCard />
          <TotpCard />
          <PasskeyCard />
        </div>
      </NTabPane>

      <NTabPane name="bindings" :tab="t('foxfire.account.tabs.bindings')">
        <div class="fx-account__stack">
          <ConnectionsCard />
          <MojangBindingsCard />
          <SkinStationBindingsCard />
        </div>
      </NTabPane>
    </NTabs>
  </div>
</template>

<style scoped>
.fx-account__state {
  display: flex;
  gap: 16px;
  align-items: center;
  justify-content: space-between;
  padding: 20px;
  background: var(--fx-card);
  border: 1px solid var(--fx-line);
  border-radius: var(--fx-radius-card);
}

.fx-account__state-text {
  margin: 0;
  color: var(--fx-error);
  font-size: 14px;
}

.fx-account__tabs {
  margin-top: 4px;
}

.fx-account__grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 16px;
  align-items: start;
  margin-top: 16px;
}

.fx-account__wide {
  grid-column: 1 / -1;
}

.fx-account__stack {
  display: grid;
  gap: 16px;
  margin-top: 16px;
}

@media (max-width: 860px) {
  .fx-account__grid {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>
