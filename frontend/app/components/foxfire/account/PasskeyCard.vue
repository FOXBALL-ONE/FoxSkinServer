<script setup lang="ts">
import { onMounted, ref } from 'vue'
import dayjs from 'dayjs'
import { NButton, NEmpty, NSkeleton, NTag } from 'naive-ui'
import type { PasskeyRecord } from '~/types/webauthn'
import { isWebAuthnSupported } from '~/composables/useWebAuthn'
import AccountCard from './AccountCard.vue'
import PasskeyAddModal from './PasskeyAddModal.vue'
import { errorMessage } from './utils'

const { t } = useI18n()
const auth = useAuthStore()
const dialog = useDialog()
const message = useMessage()

const passkeys = ref<PasskeyRecord[]>([])
const loading = ref(true)
const error = ref<string | null>(null)
const removing = ref<number | null>(null)
const addOpen = ref(false)
/** 当前浏览器是否支持通行密钥；不支持时隐藏添加按钮并给出说明。 */
const supported = ref(false)

function formatDate(value?: string | null) {
  return value ? dayjs(value).format('YYYY-MM-DD HH:mm') : ''
}

async function load() {
  loading.value = true
  error.value = null
  try {
    passkeys.value = await auth.loadPasskeys()
  } catch (errorValue: unknown) {
    error.value = errorMessage(errorValue, t('foxfire.passkey.card.loadFailed'))
  } finally {
    loading.value = false
  }
}

function remove(passkey: PasskeyRecord) {
  dialog.warning({
    title: t('foxfire.passkey.card.removeConfirmTitle'),
    content: t('foxfire.passkey.card.removeConfirmContent', { name: passkey.name }),
    positiveText: t('foxfire.passkey.card.removeConfirmOk'),
    negativeText: t('foxfire.common.cancel'),
    onPositiveClick: async () => {
      removing.value = passkey.id
      try {
        await auth.removePasskey(passkey.id)
        message.success(t('foxfire.passkey.card.removed'))
      } catch (errorValue: unknown) {
        message.error(errorMessage(errorValue, t('foxfire.passkey.card.removeFailed')))
      } finally {
        removing.value = null
      }
      // 删除失败时也重新读取，列表以服务端为准。
      await load()
    },
  })
}

onMounted(() => {
  supported.value = isWebAuthnSupported()
  void load()
})
</script>

<template>
  <AccountCard
    :title="t('foxfire.passkey.card.title')"
    :description="t('foxfire.passkey.card.description')"
  >
    <template #actions>
      <NButton v-if="supported" type="primary" @click="addOpen = true">
        {{ t('foxfire.passkey.card.add') }}
      </NButton>
    </template>

    <NSkeleton v-if="loading" text :repeat="3" />

    <div v-else-if="error" class="fx-state">
      <p class="fx-state__text">{{ error }}</p>
      <NButton size="small" @click="load">{{ t('foxfire.common.retry') }}</NButton>
    </div>

    <NEmpty v-else-if="passkeys.length === 0" :description="t('foxfire.passkey.card.empty')" />

    <ul v-else class="fx-passkeys">
      <li v-for="passkey in passkeys" :key="passkey.id" class="fx-passkeys__row">
        <div class="fx-passkeys__info">
          <p class="fx-passkeys__name">
            <span>{{ passkey.name }}</span>
            <NTag
              v-if="passkey.backup_state"
              :bordered="false"
              size="small"
              :title="t('foxfire.passkey.card.syncedHint')"
            >
              {{ t('foxfire.passkey.card.synced') }}
            </NTag>
          </p>
          <p class="fx-passkeys__meta">
            <span class="fx-mono">
              {{ t('foxfire.passkey.card.createdAt', { date: formatDate(passkey.created_at) }) }}
            </span>
            <span class="fx-mono">
              {{
                passkey.last_used_at
                  ? t('foxfire.passkey.card.lastUsedAt', { date: formatDate(passkey.last_used_at) })
                  : t('foxfire.passkey.card.neverUsed')
              }}
            </span>
          </p>
        </div>
        <NButton
          size="small"
          :loading="removing === passkey.id"
          :disabled="removing !== null"
          @click="remove(passkey)"
        >
          {{ t('foxfire.passkey.card.remove') }}
        </NButton>
      </li>
    </ul>

    <p v-if="!supported" class="fx-passkeys__hint">
      {{ t('foxfire.passkey.card.unsupportedHint') }}
    </p>

    <PasskeyAddModal v-model:show="addOpen" @added="load" />
  </AccountCard>
</template>

<style scoped>
.fx-passkeys {
  display: grid;
  gap: 10px;
  margin: 0;
  padding: 0;
  list-style: none;
}

.fx-passkeys__row {
  display: flex;
  gap: 16px;
  align-items: center;
  justify-content: space-between;
  padding: 12px 14px;
  background: var(--fx-card-muted);
  border: 1px solid var(--fx-line);
  border-radius: var(--fx-radius);
}

.fx-passkeys__info {
  min-width: 0;
}

.fx-passkeys__name {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  align-items: center;
  margin: 0;
  font-size: 14px;
  font-weight: 600;
  overflow-wrap: anywhere;
}

.fx-passkeys__meta {
  display: flex;
  flex-wrap: wrap;
  gap: 2px 14px;
  margin: 2px 0 0;
  color: var(--fx-muted);
  font-size: 12px;
}

.fx-passkeys__hint {
  margin: 12px 0 0;
  color: var(--fx-muted);
  font-size: 13px;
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
