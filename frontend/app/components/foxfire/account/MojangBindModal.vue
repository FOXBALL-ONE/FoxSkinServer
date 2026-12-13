<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { NButton, NEmpty, NForm, NFormItem, NSelect, NSkeleton } from 'naive-ui'
import type { FormInst, FormRules } from 'naive-ui'
import type { PlayerCharacter, PlayerCharacterList } from '~/types/player'
import AccountModal from './AccountModal.vue'
import { errorMessage } from './utils'

const props = defineProps<{
  show: boolean
  boundPlayerIds: number[]
}>()

const emit = defineEmits<{
  'update:show': [value: boolean]
}>()

const { t } = useI18n()
const auth = useAuthStore()
const http = useHttp()
const message = useMessage()

const players = ref<PlayerCharacter[]>([])
const loading = ref(false)
const error = ref<string | null>(null)
const submitting = ref(false)
const formRef = ref<FormInst | null>(null)
const form = reactive({ playerId: null as number | null })

const options = computed(() =>
  players.value
    .filter((player) => !props.boundPlayerIds.includes(player.id))
    .map((player) => ({ label: player.name, value: player.id })),
)

const rules: FormRules = {
  playerId: [
    {
      required: true,
      type: 'number',
      message: () => t('foxfire.account.bindings.mojangModal.playerRequired'),
      trigger: ['blur', 'change'],
    },
  ],
}

async function loadPlayers() {
  loading.value = true
  error.value = null
  try {
    const result = await http.get<PlayerCharacterList>('/users/me/players')
    players.value = result.list
  } catch (errorValue: unknown) {
    players.value = []
    error.value = errorMessage(errorValue, t('foxfire.account.bindings.mojangModal.playersLoadFailed'))
  } finally {
    loading.value = false
  }
}

watch(
  () => props.show,
  (open) => {
    if (!open) return
    form.playerId = null
    void loadPlayers()
  },
)

async function submit() {
  try {
    await formRef.value?.validate()
  } catch {
    return
  }
  if (!form.playerId) return
  submitting.value = true
  try {
    await auth.startOAuth('microsoft', 'bind', undefined, form.playerId)
  } catch (errorValue: unknown) {
    message.error(errorMessage(errorValue, t('foxfire.account.bindings.mojangModal.startFailed')))
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <AccountModal
    :show="show"
    :title="t('foxfire.account.bindings.mojangModal.title')"
    :description="t('foxfire.account.bindings.mojangModal.description')"
    @update:show="emit('update:show', $event)"
  >
    <NSkeleton v-if="loading" text :repeat="2" />

    <div v-else-if="error" class="fx-state">
      <p class="fx-state__text">{{ error }}</p>
      <NButton size="small" @click="loadPlayers">{{ t('foxfire.common.retry') }}</NButton>
    </div>

    <NEmpty
      v-else-if="options.length === 0"
      :description="t('foxfire.account.bindings.mojangModal.noPlayers')"
    />

    <NForm
      v-else
      ref="formRef"
      :model="form"
      :rules="rules"
      label-placement="top"
      @submit.prevent="submit"
    >
      <NFormItem :label="t('foxfire.account.bindings.mojangModal.player')" path="playerId">
        <NSelect
          v-model:value="form.playerId"
          :options="options"
          :placeholder="t('foxfire.account.bindings.mojangModal.playerPlaceholder')"
        />
      </NFormItem>
    </NForm>

    <template #actions>
      <NButton @click="emit('update:show', false)">{{ t('foxfire.common.cancel') }}</NButton>
      <NButton
        type="primary"
        :loading="submitting"
        :disabled="!form.playerId"
        @click="submit"
      >
        {{ t('foxfire.account.bindings.mojangModal.submit') }}
      </NButton>
    </template>
  </AccountModal>
</template>

<style scoped>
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
