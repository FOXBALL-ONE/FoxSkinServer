<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import dayjs from 'dayjs'
import { NButton, NEmpty, NSkeleton } from 'naive-ui'
import type { MojangBinding } from '~/types/account'
import AccountCard from './AccountCard.vue'
import MojangBindModal from './MojangBindModal.vue'
import { errorMessage } from './utils'

const { t } = useI18n()
const http = useHttp()
const dialog = useDialog()
const message = useMessage()

const bindings = ref<MojangBinding[]>([])
const loading = ref(true)
const error = ref<string | null>(null)
const unbinding = ref<number | null>(null)
const bindOpen = ref(false)

const boundPlayerIds = computed(() => bindings.value.map((item) => item.player_id))

function formatDate(value?: string | null) {
  return value ? dayjs(value).format('YYYY-MM-DD HH:mm') : ''
}

async function load() {
  loading.value = true
  error.value = null
  try {
    bindings.value = await http.get<MojangBinding[]>('/account/mojang-bindings')
  } catch (errorValue: unknown) {
    error.value = errorMessage(errorValue, t('foxfire.account.bindings.mojangLoadFailed'))
  } finally {
    loading.value = false
  }
}

function unbind(binding: MojangBinding) {
  dialog.warning({
    title: t('foxfire.account.bindings.mojangUnbindConfirmTitle'),
    content: t('foxfire.account.bindings.mojangUnbindConfirmContent', {
      name: binding.mojang_name,
    }),
    positiveText: t('foxfire.account.bindings.mojangUnbindConfirmOk'),
    negativeText: t('foxfire.common.cancel'),
    onPositiveClick: async () => {
      unbinding.value = binding.id
      try {
        await http.delete(`/account/mojang-bindings/${binding.id}`)
        message.success(
          t('foxfire.account.bindings.mojangUnbindOk', { name: binding.mojang_name }),
        )
        await load()
      } catch (errorValue: unknown) {
        message.error(
          errorMessage(errorValue, t('foxfire.account.bindings.mojangUnbindFailed')),
        )
      } finally {
        unbinding.value = null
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
    :title="t('foxfire.account.bindings.mojangTitle')"
    :description="t('foxfire.account.bindings.mojangDescription')"
  >
    <template #actions>
      <NButton type="primary" @click="bindOpen = true">
        {{ t('foxfire.account.bindings.mojangBind') }}
      </NButton>
    </template>

    <NSkeleton v-if="loading" text :repeat="3" />

    <div v-else-if="error" class="fx-state">
      <p class="fx-state__text">{{ error }}</p>
      <NButton size="small" @click="load">{{ t('foxfire.common.retry') }}</NButton>
    </div>

    <NEmpty v-else-if="bindings.length === 0" :description="t('foxfire.account.bindings.mojangEmpty')" />

    <ul v-else class="fx-bindings">
      <li v-for="binding in bindings" :key="binding.id" class="fx-bindings__row">
        <div class="fx-bindings__info">
          <p class="fx-bindings__name">{{ binding.mojang_name }}</p>
          <p class="fx-bindings__meta fx-mono">{{ binding.mojang_uuid }}</p>
          <p class="fx-bindings__meta">
            {{ t('foxfire.account.bindings.mojangVerifiedAt', { date: formatDate(binding.verified_at) }) }}
          </p>
        </div>
        <NButton
          size="small"
          :loading="unbinding === binding.id"
          :disabled="unbinding !== null"
          @click="unbind(binding)"
        >
          {{ t('foxfire.account.bindings.unbind') }}
        </NButton>
      </li>
    </ul>

    <MojangBindModal v-model:show="bindOpen" :bound-player-ids="boundPlayerIds" />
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
