<script setup lang="ts">
import { reactive, ref, watch } from 'vue'
import { NButton, NForm, NFormItem, NInput } from 'naive-ui'
import type { FormInst, FormRules } from 'naive-ui'
import AccountModal from './AccountModal.vue'

const props = defineProps<{
  show: boolean
}>()

const emit = defineEmits<{
  'update:show': [value: boolean]
}>()

const { t } = useI18n()
const auth = useAuthStore()
const message = useMessage()

const formRef = ref<FormInst | null>(null)
const saving = ref(false)
const form = reactive({ nickname: '' })

const rules: FormRules = {
  nickname: [
    {
      required: true,
      message: () => t('foxfire.account.nickname.required'),
      trigger: ['blur', 'input'],
    },
    {
      validator: (_rule, value: string) => value.trim().length <= 50,
      message: () => t('foxfire.account.nickname.tooLong'),
      trigger: ['blur', 'input'],
    },
  ],
}

watch(
  () => props.show,
  (open) => {
    if (!open) return
    form.nickname = auth.profile?.nickname ?? ''
  },
)

async function submit() {
  try {
    await formRef.value?.validate()
  } catch {
    return
  }
  saving.value = true
  const ok = await auth.updateProfile({ nickname: form.nickname.trim() })
  saving.value = false
  if (!ok) {
    message.error(auth.lastError ?? t('foxfire.account.nickname.failed'))
    return
  }
  message.success(t('foxfire.account.nickname.success'))
  emit('update:show', false)
}
</script>

<template>
  <AccountModal
    :show="show"
    :title="t('foxfire.account.nickname.title')"
    :description="t('foxfire.account.nickname.description')"
    @update:show="emit('update:show', $event)"
  >
    <NForm
      ref="formRef"
      :model="form"
      :rules="rules"
      label-placement="top"
      @submit.prevent="submit"
    >
      <NFormItem :label="t('foxfire.account.nickname.label')" path="nickname">
        <NInput
          v-model:value="form.nickname"
          :maxlength="50"
          show-count
          :placeholder="t('foxfire.account.nickname.placeholder')"
        />
      </NFormItem>
    </NForm>

    <template #actions>
      <NButton @click="emit('update:show', false)">{{ t('foxfire.common.cancel') }}</NButton>
      <NButton type="primary" :loading="saving" @click="submit">
        {{ t('foxfire.account.nickname.submit') }}
      </NButton>
    </template>
  </AccountModal>
</template>
