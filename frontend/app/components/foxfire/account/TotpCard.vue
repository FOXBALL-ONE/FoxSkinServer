<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { NButton, NSkeleton, NTag } from 'naive-ui'
import dayjs from 'dayjs'
import type { TotpStatus } from '~/stores/auth'
import AccountCard from './AccountCard.vue'
import BackupCodesModal from './BackupCodesModal.vue'
import TotpActionModal from './TotpActionModal.vue'
import TotpSetupModal from './TotpSetupModal.vue'
import { errorMessage } from './utils'

const { t } = useI18n()
const auth = useAuthStore()
const dialog = useDialog()
const message = useMessage()

const status = ref<TotpStatus | null>(null)
const loading = ref(true)
const error = ref<string | null>(null)
const setupOpen = ref(false)
const actionOpen = ref(false)
const actionMode = ref<'disable' | 'regenerate'>('disable')
const backupOpen = ref(false)
const backupCodes = ref<string[]>([])

const enabled = computed(() => status.value?.enabled === true)

function formatDate(value?: string | null) {
  return value ? dayjs(value).format('YYYY-MM-DD HH:mm') : ''
}

async function load() {
  loading.value = true
  error.value = null
  try {
    status.value = await auth.loadTotp()
  } catch (errorValue: unknown) {
    error.value = errorMessage(errorValue, t('foxfire.account.totp.loadFailed'))
  } finally {
    loading.value = false
  }
}

function confirmDisable() {
  dialog.warning({
    title: t('foxfire.account.totp.disableConfirmTitle'),
    content: t('foxfire.account.totp.disableConfirmContent'),
    positiveText: t('foxfire.account.totp.disableConfirmOk'),
    negativeText: t('foxfire.common.cancel'),
    onPositiveClick: () => {
      actionMode.value = 'disable'
      actionOpen.value = true
    },
  })
}

function confirmRegenerate() {
  dialog.warning({
    title: t('foxfire.account.totp.regenerateConfirmTitle'),
    content: t('foxfire.account.totp.regenerateConfirmContent'),
    positiveText: t('foxfire.account.totp.regenerateConfirmOk'),
    negativeText: t('foxfire.common.cancel'),
    onPositiveClick: () => {
      actionMode.value = 'regenerate'
      actionOpen.value = true
    },
  })
}

async function onConfirmed(codes: string[]) {
  backupCodes.value = codes
  backupOpen.value = true
  await load()
}

async function onActionDone(codes: string[] | null) {
  if (codes) {
    backupCodes.value = codes
    backupOpen.value = true
    message.success(t('foxfire.account.totp.regeneratedNotice'))
  } else {
    message.success(t('foxfire.account.totp.disabledNotice'))
  }
  await load()
}

onMounted(() => {
  void load()
})
</script>

<template>
  <AccountCard
    :title="t('foxfire.account.totp.title')"
    :description="t('foxfire.account.totp.description')"
  >
    <template #actions>
      <NButton v-if="!enabled" type="primary" @click="setupOpen = true">
        {{ t('foxfire.account.totp.enable') }}
      </NButton>
      <template v-else>
        <NButton :disabled="loading" @click="confirmRegenerate">
          {{ t('foxfire.account.totp.regenerate') }}
        </NButton>
        <NButton type="error" ghost :disabled="loading" @click="confirmDisable">
          {{ t('foxfire.account.totp.disable') }}
        </NButton>
      </template>
    </template>

    <NSkeleton v-if="loading" text :repeat="3" />

    <div v-else-if="error" class="fx-state">
      <p class="fx-state__text">{{ error }}</p>
      <NButton size="small" @click="load">{{ t('foxfire.common.retry') }}</NButton>
    </div>

    <dl v-else-if="status" class="fx-details">
      <div class="fx-details__row">
        <dt class="fx-details__label">{{ t('foxfire.account.totp.status') }}</dt>
        <dd class="fx-details__value">
          <NTag :type="enabled ? 'success' : 'default'" :bordered="false" size="small">
            {{ enabled ? t('foxfire.account.totp.statusEnabled') : t('foxfire.account.totp.statusDisabled') }}
          </NTag>
        </dd>
      </div>
      <div v-if="enabled && status.confirmed_at" class="fx-details__row">
        <dt class="fx-details__label">{{ t('foxfire.account.totp.confirmedAt') }}</dt>
        <dd class="fx-details__value fx-mono">{{ formatDate(status.confirmed_at) }}</dd>
      </div>
      <div v-if="enabled" class="fx-details__row">
        <dt class="fx-details__label">{{ t('foxfire.account.totp.remainingCodes') }}</dt>
        <dd class="fx-details__value fx-mono">
          {{ t('foxfire.account.totp.remainingCodesValue', { count: status.remaining_backup_codes }) }}
        </dd>
      </div>
    </dl>

    <TotpSetupModal v-model:show="setupOpen" @confirmed="onConfirmed" />
    <TotpActionModal v-model:show="actionOpen" :mode="actionMode" @done="onActionDone" />
    <BackupCodesModal v-model:show="backupOpen" :codes="backupCodes" />
  </AccountCard>
</template>

<style scoped>
.fx-details {
  margin: 0;
}

.fx-details__row {
  display: flex;
  gap: 16px;
  align-items: baseline;
  justify-content: space-between;
  padding: 10px 0;
  border-bottom: 1px solid var(--fx-line);
}

.fx-details__row:first-child {
  padding-top: 0;
}

.fx-details__row:last-child {
  padding-bottom: 0;
  border-bottom: 0;
}

.fx-details__label {
  flex: none;
  color: var(--fx-muted);
  font-size: 13px;
}

.fx-details__value {
  min-width: 0;
  margin: 0;
  font-size: 14px;
  text-align: right;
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
