<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import type { FormInst, FormRules } from 'naive-ui'
import type { PlayerCharacter, PlayerMutationResult } from '~/types/player'
import { describeCharacterError } from './characterError'

const props = defineProps<{
  mode: 'create' | 'rename'
  player: PlayerCharacter | null
}>()

const show = defineModel<boolean>('show', { default: false })

const emit = defineEmits<{
  saved: []
}>()

/** 与后端 PlayerService.PLAYER_NAME_PATTERN 保持一致。 */
const NAME_PATTERN = /^[A-Za-z0-9_]{3,16}$/
const NAME_MAX_LENGTH = 16

const { t } = useI18n()
const http = useHttp()
const message = useMessage()

const formRef = ref<FormInst | null>(null)
const form = ref<{ name: string }>({ name: '' })
const submitting = ref(false)

const isRename = computed(() => props.mode === 'rename')
const title = computed(() =>
  t(isRename.value ? 'foxfire.characters.nameModal.renameTitle' : 'foxfire.characters.nameModal.createTitle'),
)
const submitLabel = computed(() =>
  t(isRename.value ? 'foxfire.characters.nameModal.renameSubmit' : 'foxfire.characters.nameModal.createSubmit'),
)

const rules = computed<FormRules>(() => ({
  name: [
    {
      required: true,
      message: t('foxfire.characters.nameModal.nameRequired'),
      trigger: ['blur', 'input'],
    },
    {
      pattern: NAME_PATTERN,
      message: t('foxfire.characters.nameModal.namePattern'),
      trigger: ['blur', 'input'],
    },
  ],
}))

function resetForm() {
  form.value = { name: isRename.value ? (props.player?.name ?? '') : '' }
  submitting.value = false
}

async function submit() {
  if (submitting.value) return
  try {
    await formRef.value?.validate()
  } catch {
    return
  }

  const name = form.value.name.trim()
  if (!NAME_PATTERN.test(name)) return

  submitting.value = true
  try {
    if (isRename.value) {
      if (!props.player) return
      await http.patch<PlayerMutationResult, { name: string }>(
        `/users/me/players/${props.player.id}`,
        { name },
        { businessErrorStatuses: [400] },
      )
      message.success(t('foxfire.characters.nameModal.renameSuccess', { name }))
    } else {
      await http.post<PlayerMutationResult, { name: string }>(
        '/users/me/players',
        { name },
        { businessErrorStatuses: [400] },
      )
      message.success(t('foxfire.characters.nameModal.createSuccess', { name }))
    }
    show.value = false
    emit('saved')
  } catch (error: unknown) {
    message.error(
      describeCharacterError(
        error,
        t(
          isRename.value
            ? 'foxfire.characters.nameModal.renameFailed'
            : 'foxfire.characters.nameModal.createFailed',
        ),
      ),
    )
  } finally {
    submitting.value = false
  }
}

onMounted(() => {
  if (show.value) resetForm()
})

watch(show, (value) => {
  if (value) resetForm()
})
</script>

<template>
  <NModal
    v-model:show="show"
    preset="card"
    :title="title"
    :closable="false"
    :bordered="false"
    :mask-closable="!submitting"
    :close-on-esc="!submitting"
    style="width: min(460px, calc(100vw - 32px)); border-radius: var(--fx-radius-modal)"
  >
    <template #header-extra>
      <NButton
        circle
        quaternary
        :disabled="submitting"
        :aria-label="t('foxfire.common.close')"
        @click="show = false"
      >
        <svg
          aria-hidden="true"
          fill="none"
          stroke="currentColor"
          stroke-linecap="square"
          stroke-width="1.75"
          viewBox="0 0 24 24"
        >
          <path d="M6 6l12 12M18 6L6 18" />
        </svg>
      </NButton>
    </template>

    <NForm ref="formRef" :model="form" :rules="rules" label-placement="top" @submit.prevent="submit">
      <NFormItem :label="t('foxfire.characters.nameModal.nameLabel')" path="name">
        <NInput
          v-model:value="form.name"
          :maxlength="NAME_MAX_LENGTH"
          show-count
          :placeholder="t('foxfire.characters.nameModal.namePlaceholder')"
          :disabled="submitting"
          @keyup.enter="submit"
        />
      </NFormItem>
      <p class="fx-character-name__hint fx-muted">
        {{ t('foxfire.characters.nameModal.hint') }}
      </p>
    </NForm>

    <template #footer>
      <div class="fx-character-name__actions">
        <NButton :disabled="submitting" @click="show = false">
          {{ t('foxfire.common.cancel') }}
        </NButton>
        <NButton type="primary" :loading="submitting" :disabled="submitting" @click="submit">
          {{ submitLabel }}
        </NButton>
      </div>
    </template>
  </NModal>
</template>

<style scoped>
.fx-character-name__hint {
  margin: -8px 0 0;
  font-size: 12px;
  line-height: 1.6;
}

.fx-character-name__actions {
  display: flex;
  gap: 10px;
  justify-content: flex-end;
}
</style>
