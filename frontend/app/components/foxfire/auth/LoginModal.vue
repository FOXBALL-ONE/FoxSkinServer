<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import type { FormInst, FormRules } from 'naive-ui'
import { isWebAuthnSupported } from '~/composables/useWebAuthn'

const props = defineProps<{
  redirect: string
}>()

const emit = defineEmits<{
  close: []
  switch: []
}>()

const { t } = useI18n()
const message = useMessage()
const auth = useAuthStore()

const formRef = ref<FormInst | null>(null)
const totpFormRef = ref<FormInst | null>(null)
const oauthLoading = ref<string | null>(null)
/** 浏览器是否支持通行密钥；只在客户端挂载后判断，不支持时不显示入口。 */
const passkeySupported = ref(false)
const passkeyPending = ref(false)
const form = reactive({
  identifier: '',
  password: '',
  totpCode: '',
})

const requiresTotp = computed(() => Boolean(auth.totpChallenge))
const providers = computed(() => auth.oauthProviders.filter((item) => item.id !== 'microsoft'))

const rules = computed<FormRules>(() => ({
  identifier: [
    {
      validator: (_rule, value: string) => Boolean(value.trim()),
      message: t('foxfire.auth.login.identifierRequired'),
      trigger: ['blur', 'input'],
    },
  ],
  password: [
    {
      required: true,
      message: t('foxfire.auth.login.passwordRequired'),
      trigger: ['blur', 'input'],
    },
  ],
}))

const totpRules = computed<FormRules>(() => ({
  totpCode: [
    {
      validator: (_rule, value: string) => /^(\d{6,8}|\d{10})$/.test(normalizeCode(value)),
      message: t('foxfire.auth.login.totp.codeInvalid'),
      trigger: ['blur', 'input'],
    },
  ],
}))

function normalizeCode(value: string) {
  return value.replace(/[\s-]/g, '')
}

function onlyCodeCharacters(value: string) {
  return /^[\d\s-]*$/.test(value)
}

function onUpdateShow(show: boolean) {
  if (!show) emit('close')
}

async function signInWithPasskey() {
  passkeyPending.value = true
  try {
    const success = await auth.loginWithPasskey()
    if (success) return
    if (auth.totpChallenge) {
      form.totpCode = ''
      return
    }
    // 后端拒绝时展示后端消息；浏览器环节的失败（取消、超时等）由文案键翻译得到。
    message.error(
      auth.lastError ?? (auth.lastErrorKey ? t(auth.lastErrorKey) : t('foxfire.passkey.errors.failed')),
    )
  } finally {
    passkeyPending.value = false
  }
}

async function submit() {
  auth.cancelTotp()
  try {
    await formRef.value?.validate()
  } catch {
    return
  }
  const success = await auth.loginWithIdentifier(form.identifier.trim(), form.password)
  if (success) return
  if (auth.totpChallenge) {
    form.totpCode = ''
    return
  }
  message.error(auth.lastError ?? t('foxfire.auth.login.failed'))
}

async function submitTotp() {
  try {
    await totpFormRef.value?.validate()
  } catch {
    return
  }
  const success = await auth.verifyTotp(normalizeCode(form.totpCode))
  if (success) return
  message.error(auth.lastError ?? t('foxfire.auth.login.totp.failed'))
}

function backToPassword() {
  auth.cancelTotp()
  form.totpCode = ''
  totpFormRef.value?.restoreValidation()
}

function oauthError(error: unknown) {
  const value = error as { statusMessage?: string; data?: { message?: string } }
  return value.data?.message || value.statusMessage || t('foxfire.auth.login.oauth.failed')
}

async function startOAuth(providerId: string) {
  oauthLoading.value = providerId
  try {
    await auth.startOAuth(providerId, 'login', props.redirect)
  } catch (error: unknown) {
    message.error(oauthError(error))
  } finally {
    oauthLoading.value = null
  }
}

onMounted(() => {
  void auth.loadOauthProviders()
  passkeySupported.value = isWebAuthnSupported()
})
</script>

<template>
  <NModal
    :show="true"
    preset="card"
    :title="requiresTotp ? t('foxfire.auth.login.totp.title') : t('foxfire.auth.login.title')"
    :closable="false"
    style="width: min(92vw, 420px); border-radius: var(--fx-radius-modal)"
    :mask-closable="!passkeyPending"
    :close-on-esc="!passkeyPending"
    @update:show="onUpdateShow"
  >
    <template #header-extra>
      <NButton circle quaternary :aria-label="t('foxfire.common.close')" :disabled="passkeyPending" @click="emit('close')">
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

    <div class="fx-auth">
      <p class="fx-auth__subtitle">
        {{ requiresTotp ? t('foxfire.auth.login.totp.notice') : t('foxfire.auth.login.subtitle') }}
      </p>

      <NForm
        v-if="!requiresTotp"
        ref="formRef"
        :model="form"
        :rules="rules"
        label-placement="top"
        @submit.prevent="submit"
      >
        <NFormItem :label="t('foxfire.auth.login.identifier')" path="identifier">
          <NInput
            v-model:value="form.identifier"
            :placeholder="t('foxfire.auth.login.identifierPlaceholder')"
            :input-props="{ autocomplete: 'username' }"
            :disabled="passkeyPending"
            clearable
          />
        </NFormItem>
        <NFormItem :label="t('foxfire.auth.login.password')" path="password">
          <NInput
            v-model:value="form.password"
            :placeholder="t('foxfire.auth.login.passwordPlaceholder')"
            :input-props="{ autocomplete: 'current-password' }"
            show-password-on="click"
            type="password"
            :disabled="passkeyPending"
          />
        </NFormItem>
        <NButton
          attr-type="submit"
          block
          :loading="auth.loading && !passkeyPending"
          :disabled="passkeyPending"
          type="primary"
        >
          {{ auth.loading && !passkeyPending ? t('foxfire.auth.login.submitting') : t('foxfire.auth.login.submit') }}
        </NButton>
      </NForm>

      <NForm
        v-else
        ref="totpFormRef"
        :model="form"
        :rules="totpRules"
        label-placement="top"
        @submit.prevent="submitTotp"
      >
        <NFormItem :label="t('foxfire.auth.login.totp.code')" path="totpCode">
          <NInput
            v-model:value="form.totpCode"
            :placeholder="t('foxfire.auth.login.totp.codePlaceholder')"
            :input-props="{ autocomplete: 'one-time-code', inputmode: 'numeric' }"
            :allow-input="onlyCodeCharacters"
            maxlength="11"
            clearable
          />
        </NFormItem>
        <NButton attr-type="submit" block :loading="auth.loading" type="primary">
          {{ auth.loading ? t('foxfire.auth.login.totp.submitting') : t('foxfire.auth.login.totp.submit') }}
        </NButton>
        <NButton block class="fx-auth__secondary" :disabled="auth.loading" @click="backToPassword">
          {{ t('foxfire.auth.login.totp.back') }}
        </NButton>
      </NForm>

      <div v-if="!requiresTotp && passkeySupported" class="fx-auth__passkey">
        <p class="fx-auth__divider">
          <span>{{ t('foxfire.passkey.divider') }}</span>
        </p>
        <NButton
          block
          :loading="passkeyPending"
          :disabled="passkeyPending || oauthLoading !== null || auth.loading"
          @click="signInWithPasskey"
        >
          <template #icon>
            <svg
              aria-hidden="true"
              fill="none"
              stroke="currentColor"
              stroke-linecap="square"
              stroke-width="1.75"
              viewBox="0 0 24 24"
            >
              <circle cx="7.5" cy="16.5" r="3.5" />
              <path d="M10 14 20 4" />
              <path d="M16 8l2 2" />
              <path d="M19 5l2 2" />
            </svg>
          </template>
          {{ passkeyPending ? t('foxfire.passkey.signingIn') : t('foxfire.passkey.signIn') }}
        </NButton>
      </div>

      <div v-if="!requiresTotp && providers.length" class="fx-auth__oauth">
        <p class="fx-auth__divider">
          <span>{{ t('foxfire.auth.login.oauth.title') }}</span>
        </p>
        <div class="fx-auth__oauth-list">
          <NButton
            v-for="item in providers"
            :key="item.id"
            block
            :disabled="oauthLoading !== null || auth.loading"
            :loading="oauthLoading === item.id"
            @click="startOAuth(item.id)"
          >
            {{ t('foxfire.auth.login.oauth.button', { provider: item.display_name }) }}
          </NButton>
        </div>
      </div>

      <p v-if="!requiresTotp" class="fx-auth__switch">
        {{ t('foxfire.auth.login.noAccount') }}
        <NButton text type="primary" @click="emit('switch')">
          {{ t('foxfire.auth.login.goRegister') }}
        </NButton>
      </p>
    </div>
  </NModal>
</template>

<style scoped>
.fx-auth__subtitle {
  margin: 0 0 18px;
  color: var(--fx-muted);
  font-size: 13px;
}

.fx-auth__secondary {
  margin-top: 10px;
}

.fx-auth__divider {
  display: flex;
  gap: 12px;
  align-items: center;
  margin: 20px 0 12px;
  color: var(--fx-muted);
  font-size: 12px;
  white-space: nowrap;
}

.fx-auth__divider::before,
.fx-auth__divider::after {
  content: '';
  flex: 1;
  height: 1px;
  background: var(--fx-line);
}

.fx-auth__oauth-list {
  display: grid;
  gap: 8px;
}

.fx-auth__switch {
  margin: 18px 0 0;
  color: var(--fx-muted);
  font-size: 13px;
  text-align: center;
}
</style>
