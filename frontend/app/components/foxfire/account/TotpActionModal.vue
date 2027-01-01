<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { NButton, NForm, NFormItem, NInput } from 'naive-ui'
import type { FormInst, FormRules } from 'naive-ui'
import AccountModal from './AccountModal.vue'
import { errorMessage } from './utils'

const props = defineProps<{
  show: boolean
  mode: 'disable' | 'regenerate'
}>()

const emit = defineEmits<{
  'update:show': [value: boolean]
  done: [codes: string[] | null]
}>()

const { t } = useI18n()
const auth = useAuthStore()
const message = useMessage()

const formRef = ref<FormInst | null>(null)
const submitting = ref(false)
const form = reactive({
  password: '',
  code: '',
})

const title = computed(() =>
  props.mode === 'disable'
    ? t('foxfire.account.totp.action.disableTitle')
    : t('foxfire.account.totp.action.regenerateTitle'),
)

const submitLabel = computed(() =>
  props.mode === 'disable'
    ? t('foxfire.account.totp.action.disableSubmit')
    : t('foxfire.account.totp.action.regenerateSubmit'),
)

const rules: FormRules = {
  password: [
    {
      required: true,
      message: () => t('foxfire.account.totp.action.passwordRequired'),
      trigger: ['blur', 'input'],
    },
  ],
  code: [
    {
      required: true,
      message: () => t('foxfire.account.totp.action.codeRequired'),
      trigger: ['blur', 'input'],
    },
    {
      validator: (_rule, value: string) => /^\d{6,10}$/.test(value.trim()),
      message: () => t('foxfire.account.totp.action.codeInvalid'),
      trigger: ['blur', 'input'],
    },
  ],
}

watch(
  () => props.show,
  (open) => {
    if (!open) return
    form.password = ''
    form.code = ''
  },
)

async function submit() {
  try {
    await formRef.value?.validate()
  } catch {
    return
  }
  submitting.value = true
  try {
    if (props.mode === 'disable') {
      await auth.disableTotp(form.password, form.code.trim())
      emit('done', null)
    } else {
      const result = await auth.regenerateTotpBackupCodes(form.password, form.code.trim())
      emit('done', result.backup_codes)
    }
    emit('update:show', false)
  } catch (error: unknown) {
    message.error(
      errorMessage(
        error,
        props.mode === 'disable'
          ? t('foxfire.account.totp.action.disableFailed')
          : t('foxfire.account.totp.action.regenerateFailed'),
      ),
    )
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <AccountModal :show="show" :title="title" @update:show="emit('update:show', $event)">
    <NForm
      ref="formRef"
      :model="form"
      :rules="rules"
      label-placement="top"
      @submit.prevent="submit"
    >
      <NFormItem :label="t('foxfire.account.totp.action.password')" path="password">
        <NInput
          v-model:value="form.password"
          type="password"
          show-password-on="click"
          :input-props="{ autocomplete: 'current-password' }"
          :placeholder="t('foxfire.account.totp.setup.passwordPlaceholder')"
        />
      </NFormItem>
      <NFormItem :label="t('foxfire.account.totp.action.code')" path="code">
        <NInput
          v-model:value="form.code"
          :maxlength="10"
          :input-props="{ inputmode: 'numeric', autocomplete: 'one-time-code' }"
          :placeholder="t('foxfire.account.totp.action.codePlaceholder')"
        />
      </NFormItem>
      <p class="fx-totp-action__hint">{{ t('foxfire.account.totp.action.codeHint') }}</p>
    </NForm>

    <template #actions>
      <NButton @click="emit('update:show', false)">{{ t('foxfire.common.cancel') }}</NButton>
      <NButton type="primary" :loading="submitting" @click="submit">{{ submitLabel }}</NButton>
    </template>
  </AccountModal>
</template>

<style scoped>
.fx-totp-action__hint {
  margin: 0;
  color: var(--fx-muted);
  font-size: 12px;
}
</style>
