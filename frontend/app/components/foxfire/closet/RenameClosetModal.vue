<script setup lang="ts">
import { computed, nextTick, ref, watch } from 'vue'
import type { FormInst, FormRules } from 'naive-ui'
import { NButton, NForm, NFormItem, NInput, NModal } from 'naive-ui'
import { describeTextureError } from '~/components/foxfire/texture/textureError'
import type { ClosetTexture } from '~/types/texture'

/**
 * 后端没有限制衣柜名称长度（user_closet.item_name 是 TEXT 列，控制器也没有 @Size），
 * 这里按材质名的上限 50 收口，避免表单无界输入。
 */
const NAME_MAX_LENGTH = 50

const props = defineProps<{
  entry: ClosetTexture | null
}>()

const show = defineModel<boolean>('show', { default: false })

const emit = defineEmits<{
  renamed: []
}>()

const { t } = useI18n()
const http = useHttp()
const message = useMessage()

const formRef = ref<FormInst | null>(null)
const form = ref({ name: '' })
const submitting = ref(false)

const rules = computed<FormRules>(() => ({
  name: [
    {
      max: NAME_MAX_LENGTH,
      message: t('foxfire.closet.rename.tooLong', { max: NAME_MAX_LENGTH }),
      trigger: ['blur', 'input'],
    },
  ],
}))

const originalName = computed(() => props.entry?.name ?? '')

watch(show, async (value) => {
  if (!value) return
  form.value.name = props.entry?.item_name ?? ''
  submitting.value = false
  await nextTick()
  formRef.value?.restoreValidation()
})

async function submit() {
  if (submitting.value || !props.entry) return
  try {
    await formRef.value?.validate()
  } catch {
    return
  }
  submitting.value = true
  try {
    const itemName = form.value.name.trim()
    await http.patch(`/users/me/closet/${props.entry.texture_id}`, { item_name: itemName })
    message.success(t('foxfire.closet.rename.success'))
    emit('renamed')
  } catch (error: unknown) {
    message.error(describeTextureError(error, t('foxfire.closet.rename.failed')))
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <NModal
    v-model:show="show"
    preset="card"
    :title="t('foxfire.closet.rename.title')"
    :closable="false"
    :bordered="false"
    :mask-closable="!submitting"
    :close-on-esc="!submitting"
    style="width: min(480px, calc(100vw - 32px)); border-radius: var(--fx-radius-modal)"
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

    <NForm
      ref="formRef"
      :model="form"
      :rules="rules"
      label-placement="top"
      @submit.prevent="submit"
    >
      <NFormItem :label="t('foxfire.closet.rename.label')" path="name">
        <NInput
          v-model:value="form.name"
          :maxlength="NAME_MAX_LENGTH"
          show-count
          clearable
          :placeholder="originalName"
          :disabled="submitting"
        />
      </NFormItem>
      <p class="fx-rename__hint fx-muted">
        {{ t('foxfire.closet.rename.hint', { max: NAME_MAX_LENGTH }) }}
      </p>
    </NForm>

    <template #footer>
      <div class="fx-rename__actions">
        <NButton :disabled="submitting" @click="show = false">
          {{ t('foxfire.common.cancel') }}
        </NButton>
        <NButton type="primary" :loading="submitting" :disabled="submitting" @click="submit">
          {{ t('foxfire.common.save') }}
        </NButton>
      </div>
    </template>
  </NModal>
</template>

<style scoped>
.fx-rename__hint {
  margin: -8px 0 0;
  font-size: 12px;
  line-height: 1.6;
}

.fx-rename__actions {
  display: flex;
  gap: 10px;
  justify-content: flex-end;
}
</style>
