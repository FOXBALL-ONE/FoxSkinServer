<script setup lang="ts">
import { reactive, ref, watch } from 'vue'
import { NButton, NForm, NFormItem, NInput } from 'naive-ui'
import type { FormInst, FormRules } from 'naive-ui'
import type { TotpSetup } from '~/stores/auth'
import AccountModal from './AccountModal.vue'
import TotpQrCode from './TotpQrCode.vue'
import { copyText, errorMessage } from './utils'

const props = defineProps<{
  show: boolean
}>()

const emit = defineEmits<{
  'update:show': [value: boolean]
  confirmed: [codes: string[]]
}>()

const { t } = useI18n()
const auth = useAuthStore()
const message = useMessage()

const step = ref<'password' | 'verify'>('password')
const setup = ref<TotpSetup | null>(null)
const starting = ref(false)
const confirming = ref(false)
const copying = ref(false)
const passwordFormRef = ref<FormInst | null>(null)
const codeFormRef = ref<FormInst | null>(null)
const form = reactive({ password: '' })
const codeForm = reactive({ code: '' })

const passwordRules: FormRules = {
  password: [
    {
      required: true,
      message: () => t('foxfire.account.totp.setup.passwordRequired'),
      trigger: ['blur', 'input'],
    },
  ],
}

const codeRules: FormRules = {
  code: [
    {
      required: true,
      message: () => t('foxfire.account.totp.setup.codeRequired'),
      trigger: ['blur', 'input'],
    },
    {
      validator: (_rule, value: string) => /^\d{6,8}$/.test(value.trim()),
      message: () => t('foxfire.account.totp.setup.codeInvalid'),
      trigger: ['blur', 'input'],
    },
  ],
}

watch(
  () => props.show,
  (open) => {
    if (!open) return
    step.value = 'password'
    setup.value = null
    form.password = ''
    codeForm.code = ''
  },
)

async function start() {
  try {
    await passwordFormRef.value?.validate()
  } catch {
    return
  }
  starting.value = true
  try {
    setup.value = await auth.setupTotp(form.password)
    step.value = 'verify'
  } catch (error: unknown) {
    message.error(errorMessage(error, t('foxfire.account.totp.setup.startFailed')))
  } finally {
    starting.value = false
  }
}

async function confirm() {
  try {
    await codeFormRef.value?.validate()
  } catch {
    return
  }
  confirming.value = true
  try {
    const result = await auth.confirmTotp(form.password, codeForm.code.trim())
    message.success(t('foxfire.account.totp.enabledNotice'))
    emit('confirmed', result.backup_codes)
    emit('update:show', false)
  } catch (error: unknown) {
    message.error(errorMessage(error, t('foxfire.account.totp.setup.confirmFailed')))
  } finally {
    confirming.value = false
  }
}

async function copySecret() {
  if (!setup.value) return
  copying.value = true
  const ok = await copyText(setup.value.secret)
  copying.value = false
  if (ok) message.success(t('foxfire.common.copied'))
  else message.error(t('foxfire.common.copyFailed'))
}
</script>

<template>
  <AccountModal
    :show="show"
    :title="t('foxfire.account.totp.setup.title')"
    :description="step === 'password' ? t('foxfire.account.totp.setup.passwordStep') : undefined"
    @update:show="emit('update:show', $event)"
  >
    <NForm
      v-if="step === 'password'"
      ref="passwordFormRef"
      :model="form"
      :rules="passwordRules"
      label-placement="top"
      @submit.prevent="start"
    >
      <NFormItem :label="t('foxfire.account.totp.setup.password')" path="password">
        <NInput
          v-model:value="form.password"
          type="password"
          show-password-on="click"
          :input-props="{ autocomplete: 'current-password' }"
          :placeholder="t('foxfire.account.totp.setup.passwordPlaceholder')"
        />
      </NFormItem>
    </NForm>

    <div v-else class="fx-totp-setup">
      <p class="fx-totp-setup__hint">{{ t('foxfire.account.totp.setup.qrHint') }}</p>
      <TotpQrCode v-if="setup" :uri="setup.otpauth_uri" />

      <div class="fx-totp-secret">
        <div class="fx-totp-secret__text">
          <span class="fx-totp-secret__label">{{ t('foxfire.account.totp.setup.secret') }}</span>
          <code class="fx-totp-secret__value fx-mono">{{ setup?.secret }}</code>
        </div>
        <NButton size="small" :loading="copying" @click="copySecret">
          {{ t('foxfire.account.totp.setup.copySecret') }}
        </NButton>
      </div>
      <p class="fx-totp-setup__hint">{{ t('foxfire.account.totp.setup.secretHint') }}</p>

      <NForm
        ref="codeFormRef"
        :model="codeForm"
        :rules="codeRules"
        label-placement="top"
        @submit.prevent="confirm"
      >
        <NFormItem :label="t('foxfire.account.totp.setup.code')" path="code">
          <NInput
            v-model:value="codeForm.code"
            :maxlength="8"
            :input-props="{ inputmode: 'numeric', autocomplete: 'one-time-code' }"
            :placeholder="t('foxfire.account.totp.setup.codePlaceholder')"
          />
        </NFormItem>
      </NForm>
    </div>

    <template #actions>
      <NButton @click="emit('update:show', false)">{{ t('foxfire.common.cancel') }}</NButton>
      <NButton v-if="step === 'password'" type="primary" :loading="starting" @click="start">
        {{ t('foxfire.account.totp.setup.start') }}
      </NButton>
      <NButton v-else type="primary" :loading="confirming" :disabled="!setup" @click="confirm">
        {{ t('foxfire.account.totp.setup.confirm') }}
      </NButton>
    </template>
  </AccountModal>
</template>

<style scoped>
.fx-totp-setup {
  display: grid;
  gap: 14px;
}

.fx-totp-setup__hint {
  margin: 0;
  color: var(--fx-muted);
  font-size: 13px;
}

.fx-totp-secret {
  display: flex;
  gap: 12px;
  align-items: flex-start;
  justify-content: space-between;
  padding: 12px;
  background: var(--fx-card-muted);
  border: 1px solid var(--fx-line);
  border-radius: var(--fx-radius);
}

.fx-totp-secret__text {
  display: grid;
  gap: 4px;
  min-width: 0;
}

.fx-totp-secret__label {
  color: var(--fx-muted);
  font-size: 12px;
}

.fx-totp-secret__value {
  font-size: 14px;
  overflow-wrap: anywhere;
  user-select: all;
}
</style>
