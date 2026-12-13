<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import dayjs from 'dayjs'
import { NButton, NSkeleton } from 'naive-ui'
import AccountCard from './AccountCard.vue'
import { errorMessage } from './utils'

const MICROSOFT_PROVIDER_ID = 'microsoft'

const { t } = useI18n()
const auth = useAuthStore()
const dialog = useDialog()
const message = useMessage()

const loading = ref(true)
const error = ref<string | null>(null)
const bindingProvider = ref<string | null>(null)

const providers = computed(() =>
  auth.oauthProviders.filter((item) => item.id !== MICROSOFT_PROVIDER_ID),
)

const rows = computed(() =>
  providers.value.map((provider) => ({
    provider,
    connection: auth.connections.find((item) => item.provider === provider.id) ?? null,
  })),
)

const visible = computed(() => loading.value || error.value !== null || providers.value.length > 0)

function formatDate(value?: string | null) {
  return value ? dayjs(value).format('YYYY-MM-DD HH:mm') : ''
}

async function load() {
  loading.value = true
  error.value = null
  try {
    await auth.loadOauthProviders()
    if (auth.oauthProviders.length) await auth.loadConnections()
  } catch (errorValue: unknown) {
    error.value = errorMessage(errorValue, t('foxfire.account.bindings.loadFailed'))
  } finally {
    loading.value = false
  }
}

async function bind(providerId: string) {
  bindingProvider.value = providerId
  try {
    await auth.startOAuth(providerId, 'bind')
  } catch (errorValue: unknown) {
    message.error(errorMessage(errorValue, t('foxfire.account.bindings.bindFailed')))
  } finally {
    bindingProvider.value = null
  }
}

function unbind(providerId: string) {
  const provider = providers.value.find((item) => item.id === providerId)
  const name = provider?.display_name ?? providerId
  dialog.warning({
    title: t('foxfire.account.bindings.unbindConfirmTitle', { provider: name }),
    content: t('foxfire.account.bindings.unbindConfirmContent', { provider: name }),
    positiveText: t('foxfire.account.bindings.unbindConfirmOk'),
    negativeText: t('foxfire.common.cancel'),
    onPositiveClick: async () => {
      try {
        await auth.unbind(providerId)
        message.success(t('foxfire.account.bindings.unbindOk', { provider: name }))
      } catch (errorValue: unknown) {
        message.error(errorMessage(errorValue, t('foxfire.account.bindings.unbindFailed')))
      }
    },
  })
}

onMounted(() => {
  void load()
})
</script>

<template>
  <AccountCard
    v-if="visible"
    :title="t('foxfire.account.bindings.oauthTitle')"
    :description="t('foxfire.account.bindings.oauthDescription')"
  >
    <NSkeleton v-if="loading" text :repeat="3" />

    <div v-else-if="error" class="fx-state">
      <p class="fx-state__text">{{ error }}</p>
      <NButton size="small" @click="load">{{ t('foxfire.common.retry') }}</NButton>
    </div>

    <ul v-else class="fx-bindings">
      <li v-for="row in rows" :key="row.provider.id" class="fx-bindings__row">
        <div class="fx-bindings__info">
          <p class="fx-bindings__name">{{ row.provider.display_name }}</p>
          <p v-if="row.connection" class="fx-bindings__meta">
            {{ row.connection.nickname }}
            <span class="fx-mono">{{ t('foxfire.account.bindings.boundAt', { date: formatDate(row.connection.created_at) }) }}</span>
          </p>
          <p v-else class="fx-bindings__meta">{{ t('foxfire.account.bindings.notBound') }}</p>
        </div>
        <NButton
          v-if="row.connection"
          size="small"
          :disabled="bindingProvider !== null"
          @click="unbind(row.provider.id)"
        >
          {{ t('foxfire.account.bindings.unbind') }}
        </NButton>
        <NButton
          v-else
          size="small"
          type="primary"
          :loading="bindingProvider === row.provider.id"
          :disabled="bindingProvider !== null"
          @click="bind(row.provider.id)"
        >
          {{ t('foxfire.account.bindings.bind') }}
        </NButton>
      </li>
    </ul>
  </AccountCard>
</template>

<style scoped>
.fx-bindings {
  display: grid;
  gap: 10px;
  margin: 0;
  padding: 0;
  list-style: none;
}

.fx-bindings__row {
  display: flex;
  gap: 16px;
  align-items: center;
  justify-content: space-between;
  padding: 12px 14px;
  background: var(--fx-card-muted);
  border: 1px solid var(--fx-line);
  border-radius: var(--fx-radius);
}

.fx-bindings__info {
  min-width: 0;
}

.fx-bindings__name {
  margin: 0;
  font-size: 14px;
  font-weight: 600;
}

.fx-bindings__meta {
  margin: 2px 0 0;
  color: var(--fx-muted);
  font-size: 12px;
  overflow-wrap: anywhere;
}

.fx-state {
  display: flex;
  gap: 12px;
  align-items: center;
  justify-content: space-between;
}

.fx-state__text {
  margin: 0;
  color: var(--fx-error);
  font-size: 13px;
}
</style>
