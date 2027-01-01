<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { NButton, NForm, NFormItem, NInput, NSpin } from 'naive-ui'
import type { FormInst, FormRules } from 'naive-ui'
import { createPasskey, webAuthnErrorKey } from '~/composables/useWebAuthn'
import AccountModal from './AccountModal.vue'
import { errorMessage } from './utils'

const props = defineProps<{
  show: boolean
}>()

const emit = defineEmits<{
  'update:show': [value: boolean]
  added: []
}>()

const { t } = useI18n()
const auth = useAuthStore()
const message = useMessage()

type TotpState = 'loading' | 'enabled' | 'disabled' | 'failed'

/** 账号是否启用两步验证决定是否必须填写验证码。 */
const totp = ref<TotpState>('loading')
const formRef = ref<FormInst | null>(null)
const submitting = ref(false)
/** 正在等待用户完成系统的验证窗口。 */
const verifying = ref(false)
const form = reactive({
  password: '',
  code: '',
  name: '',
})

const totpEnabled = computed(() => totp.value === 'enabled')
const ready = computed(() => totp.value === 'enabled' || totp.value === 'disabled')

const rules = computed<FormRules>(() => ({
  password: [
    {
      required: true,
      message: () => t('foxfire.passkey.add.passwordRequired'),
      trigger: ['blur', 'input'],
    },
  ],
  code: totpEnabled.value
    ? [
        {
          required: true,
          message: () => t('foxfire.passkey.add.codeRequired'),
          trigger: ['blur', 'input'],
        },
        {
          validator: (_rule, value: string) => /^\d{6,10}$/.test(value.trim()),
          message: () => t('foxfire.passkey.add.codeInvalid'),
          trigger: ['blur', 'input'],
        },
      ]
    : [],
  name: [
    {
      validator: (_rule, value: string) => value.trim().length <= 50,
      message: () => t('foxfire.passkey.add.nameTooLong'),
      trigger: ['blur', 'input'],
    },
  ],
}))

async function loadTotpState() {
  totp.value = 'loading'
  try {
    totp.value = (await auth.loadTotp()).enabled ? 'enabled' : 'disabled'
  } catch {
    totp.value = 'failed'
  }
}

watch(
  () => props.show,
  (open) => {
    if (!open) return
    form.password = ''
    form.code = ''
    form.name = ''
    void loadTotpState()
  },
)

async function submit() {
  try {
    await formRef.value?.validate()
  } catch {
    return
  }
  const name = form.name.trim() || undefined
  submitting.value = true
  try {
    const options = await auth.requestPasskeyRegistration({
      current_password: form.password,
      ...(totpEnabled.value ? { code: form.code.trim() } : {}),
      ...(name ? { name } : {}),
    })
    verifying.value = true
    const fields = await createPasskey(options.challenge_id, options.public_key)
    verifying.value = false
    await auth.verifyPasskeyRegistration({ ...fields, ...(name ? { name } : {}) })
    message.success(t('foxfire.passkey.add.success'))
    emit('added')
    emit('update:show', false)
  } catch (error: unknown) {
    // 浏览器环节的失败（取消、超时等）没有后端消息，按文案键翻译。
    const key = webAuthnErrorKey(error)
    message.error(key ? t(key) : errorMessage(error, t('foxfire.passkey.add.failed')))
  } finally {
    verifying.value = false
    submitting.value = false
  }
}
</script>

<template>
  <AccountModal
    :show="show"
    :title="t('foxfire.passkey.add.title')"
    :description="t('foxfire.passkey.add.description')"
    :closable="!verifying"
    :close-on-esc="!verifying"
    @update:show="emit('update:show', $event)"
  >
    <div v-if="!ready" class="fx-passkey-add__state">
      <NSpin v-if="totp === 'loading'" size="small" />
      <div v-else class="fx-state">
        <p class="fx-state__text">{{ t('foxfire.passkey.add.statusFailed') }}</p>
        <NButton size="small" @click="loadTotpState">{{ t('foxfire.common.retry') }}</NButton>
      </div>
    </div>

    <NForm
      v-else
      ref="formRef"
      :model="form"
      :rules="rules"
      label-placement="top"
      @submit.prevent="submit"
    >
      <NFormItem :label="t('foxfire.passkey.add.password')" path="password">
        <NInput
          v-model:value="form.password"
          type="password"
          show-password-on="click"
          :input-props="{ autocomplete: 'current-password' }"
          :placeholder="t('foxfire.passkey.add.passwordPlaceholder')"
        />
      </NFormItem>
      <NFormItem v-if="totpEnabled" :label="t('foxfire.passkey.add.code')" path="code">
        <NInput
          v-model:value="form.code"
          :maxlength="10"
          :input-props="{ inputmode: 'numeric', autocomplete: 'one-time-code' }"
          :placeholder="t('foxfire.passkey.add.codePlaceholder')"
        />
      </NFormItem>
      <NFormItem :label="t('foxfire.passkey.add.name')" path="name">
        <NInput
          v-model:value="form.name"
          :maxlength="50"
          :placeholder="t('foxfire.passkey.add.namePlaceholder')"
        />
      </NFormItem>
    </NForm>

    <template #actions>
      <NButton :disabled="verifying" @click="emit('update:show', false)">
        {{ t('foxfire.common.cancel') }}
      </NButton>
      <NButton type="primary" :loading="submitting" :disabled="!ready" @click="submit">
        {{ verifying ? t('foxfire.passkey.add.submitting') : t('foxfire.passkey.add.submit') }}
      </NButton>
    </template>
  </AccountModal>
</template>

<style scoped>
.fx-passkey-add__state {
  display: flex;
  justify-content: center;
  padding: 24px 0;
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
