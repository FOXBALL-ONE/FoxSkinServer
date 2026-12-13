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
const form = reactive({
  current: '',
  next: '',
  confirm: '',
})

const rules: FormRules = {
  current: [
    {
      required: true,
      message: () => t('foxfire.account.password.currentRequired'),
      trigger: ['blur', 'input'],
    },
  ],
  next: [
    {
      required: true,
      message: () => t('foxfire.account.password.newRequired'),
      trigger: ['blur', 'input'],
    },
    {
      validator: (_rule, value: string) => value.length >= 8 && value.length <= 64,
      message: () => t('foxfire.account.password.newLength'),
      trigger: ['blur', 'input'],
    },
    {
      validator: (_rule, value: string) => new TextEncoder().encode(value).length <= 72,
      message: () => t('foxfire.account.password.newTooLong'),
      trigger: ['blur', 'input'],
    },
    {
      validator: (_rule, value: string) => value !== form.current,
      message: () => t('foxfire.account.password.newSame'),
      trigger: ['blur', 'input'],
    },
  ],
  confirm: [
    {
      required: true,
      message: () => t('foxfire.account.password.confirmRequired'),
      trigger: ['blur', 'input'],
    },
    {
      validator: (_rule, value: string) => value === form.next,
      message: () => t('foxfire.account.password.confirmMismatch'),
      trigger: ['blur', 'input'],
    },
  ],
}

watch(
  () => props.show,
  (open) => {
    if (!open) return
    form.current = ''
    form.next = ''
    form.confirm = ''
  },
)

async function submit() {
  try {
    await formRef.value?.validate()
  } catch {
    return
  }
  saving.value = true
  const ok = await auth.changePassword(form.current, form.next)
  saving.value = false
  if (!ok) {
    message.error(auth.lastError ?? t('foxfire.account.password.failed'))
    return
  }
  message.success(t('foxfire.account.security.passwordChanged'))
  emit('update:show', false)
  await auth.logout()
  await navigateTo({ path: '/', query: { auth: 'login', redirect: '/account' } })
}
</script>

<template>
  <AccountModal
    :show="show"
    :title="t('foxfire.account.password.title')"
    :description="t('foxfire.account.password.description')"
    @update:show="emit('update:show', $event)"
  >
    <NForm
      ref="formRef"
      :model="form"
      :rules="rules"
      label-placement="top"
      @submit.prevent="submit"
    >
      <NFormItem :label="t('foxfire.account.password.current')" path="current">
        <NInput
          v-model:value="form.current"
          type="password"
          show-password-on="click"
          :input-props="{ autocomplete: 'current-password' }"
          :placeholder="t('foxfire.account.password.currentPlaceholder')"
        />
      </NFormItem>
      <NFormItem :label="t('foxfire.account.password.new')" path="next">
        <NInput
          v-model:value="form.next"
          type="password"
          show-password-on="click"
          :maxlength="64"
          :input-props="{ autocomplete: 'new-password' }"
          :placeholder="t('foxfire.account.password.newPlaceholder')"
        />
      </NFormItem>
      <NFormItem :label="t('foxfire.account.password.confirm')" path="confirm">
        <NInput
          v-model:value="form.confirm"
          type="password"
          show-password-on="click"
          :maxlength="64"
          :input-props="{ autocomplete: 'new-password' }"
          :placeholder="t('foxfire.account.password.confirmPlaceholder')"
        />
      </NFormItem>
    </NForm>

    <template #actions>
      <NButton @click="emit('update:show', false)">{{ t('foxfire.common.cancel') }}</NButton>
      <NButton type="primary" :loading="saving" @click="submit">
        {{ t('foxfire.account.password.submit') }}
      </NButton>
    </template>
  </AccountModal>
</template>
