<script setup lang="ts">
import { ref } from 'vue'
import { NButton } from 'naive-ui'
import AccountModal from './AccountModal.vue'
import { copyText } from './utils'

const props = defineProps<{
  show: boolean
  codes: string[]
}>()

const emit = defineEmits<{
  'update:show': [value: boolean]
}>()

const { t } = useI18n()
const message = useMessage()
const copying = ref(false)

async function copyAll() {
  copying.value = true
  const ok = await copyText(props.codes.join('\n'))
  copying.value = false
  if (ok) message.success(t('foxfire.common.copied'))
  else message.error(t('foxfire.common.copyFailed'))
}
</script>

<template>
  <AccountModal
    :show="show"
    :title="t('foxfire.account.totp.backupCodes.title')"
    :closable="false"
    :mask-closable="false"
    :close-on-esc="false"
    @update:show="emit('update:show', $event)"
  >
    <p class="fx-backup__warning">{{ t('foxfire.account.totp.backupCodes.warning') }}</p>

    <ul class="fx-backup__list">
      <li v-for="code in codes" :key="code" class="fx-backup__code fx-mono">{{ code }}</li>
    </ul>

    <template #actions>
      <NButton :loading="copying" @click="copyAll">
        {{ t('foxfire.account.totp.backupCodes.copyAll') }}
      </NButton>
      <NButton type="primary" @click="emit('update:show', false)">
        {{ t('foxfire.account.totp.backupCodes.done') }}
      </NButton>
    </template>
  </AccountModal>
</template>

<style scoped>
.fx-backup__warning {
  margin: 0 0 14px;
  padding: 10px 12px;
  color: var(--fx-text-soft);
  background: var(--fx-card-muted);
  border-left: 3px solid var(--fx-warning);
  border-radius: var(--fx-radius);
  font-size: 13px;
}

.fx-backup__list {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 8px;
  margin: 0;
  padding: 0;
  list-style: none;
}

.fx-backup__code {
  padding: 8px;
  font-size: 14px;
  text-align: center;
  background: var(--fx-card-muted);
  border: 1px solid var(--fx-line);
  border-radius: var(--fx-radius);
  user-select: all;
}
</style>
