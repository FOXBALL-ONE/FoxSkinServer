<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import type { FormInst, FormRules } from 'naive-ui'

const emit = defineEmits<{
  close: []
  switch: []
}>()

const { t } = useI18n()
const message = useMessage()
const auth = useAuthStore()

const formRef = ref<FormInst | null>(null)
const form = reactive({
  email: '',
  username: '',
  nickname: '',
  password: '',
  confirm: '',
})

const rules = computed<FormRules>(() => ({
  email: [
    {
      validator: (_rule, value: string) => Boolean(value.trim()),
      message: t('foxfire.auth.register.emailRequired'),
      trigger: ['blur', 'input'],
    },
    {
      validator: (_rule, value: string) => !value.trim() || /^[^@\s]+@[^@\s]+\.[^@\s]+$/.test(value.trim()),
      message: t('foxfire.auth.register.emailInvalid'),
      trigger: ['blur', 'input'],
    },
  ],
  username: [
    {
      validator: (_rule, value: string) => Boolean(value.trim()),
      message: t('foxfire.auth.register.usernameRequired'),
      trigger: ['blur', 'input'],
    },
    {
      validator: (_rule, value: string) => !value.trim() || /^[A-Za-z0-9_]{2,50}$/.test(value.trim()),
      message: t('foxfire.auth.register.usernameInvalid'),
      trigger: ['blur', 'input'],
    },
  ],
  nickname: [
    {
      validator: (_rule, value: string) => value.trim().length <= 50,
      message: t('foxfire.auth.register.nicknameTooLong'),
      trigger: ['blur', 'input'],
    },
  ],
  password: [
    {
      validator: (_rule, value: string) => Boolean(value),
      message: t('foxfire.auth.register.passwordRequired'),
      trigger: ['blur', 'input'],
    },
    {
      validator: (_rule, value: string) => !value || (value.length >= 8 && value.length <= 64),
      message: t('foxfire.auth.register.passwordInvalid'),
      trigger: ['blur', 'input'],
    },
    {
      validator: (_rule, value: string) => !value || new TextEncoder().encode(value).length <= 72,
      message: t('foxfire.auth.register.passwordTooLong'),
      trigger: ['blur', 'input'],
    },
  ],
  confirm: [
    {
      validator: (_rule, value: string) => Boolean(value),
      message: t('foxfire.auth.register.confirmRequired'),
      trigger: ['blur', 'input'],
    },
    {
      validator: (_rule, value: string) => !value || value === form.password,
      message: t('foxfire.auth.register.confirmMismatch'),
      trigger: ['blur', 'input'],
    },
  ],
}))

function onUpdateShow(show: boolean) {
  if (!show) emit('close')
}

async function submit() {
  try {
    await formRef.value?.validate()
  } catch {
    return
  }
  const success = await auth.register({
    email: form.email.trim(),
    username: form.username.trim(),
    password: form.password,
    nickname: form.nickname.trim() || undefined,
  })
  if (success) {
    message.success(t('foxfire.auth.register.success'))
    return
  }
  message.error(auth.lastError ?? t('foxfire.auth.register.failed'))
}
</script>

<template>
  <NModal
    :show="true"
    preset="card"
    :title="t('foxfire.auth.register.title')"
    :closable="false"
    style="width: min(92vw, 420px); border-radius: var(--fx-radius-modal)"
    @update:show="onUpdateShow"
  >
    <template #header-extra>
      <NButton circle quaternary :aria-label="t('foxfire.common.close')" @click="emit('close')">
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
      <p class="fx-auth__subtitle">{{ t('foxfire.auth.register.subtitle') }}</p>

      <NForm
        ref="formRef"
        :model="form"
        :rules="rules"
        label-placement="top"
        @submit.prevent="submit"
      >
        <NFormItem :label="t('foxfire.auth.register.email')" path="email">
          <NInput
            v-model:value="form.email"
            :placeholder="t('foxfire.auth.register.emailPlaceholder')"
            :input-props="{ autocomplete: 'email' }"
            clearable
          />
        </NFormItem>
        <NFormItem :label="t('foxfire.auth.register.username')" path="username">
          <NInput
            v-model:value="form.username"
            :placeholder="t('foxfire.auth.register.usernamePlaceholder')"
            :input-props="{ autocomplete: 'username' }"
            clearable
          />
        </NFormItem>
        <NFormItem :label="t('foxfire.auth.register.nickname')" path="nickname">
          <NInput
            v-model:value="form.nickname"
            :placeholder="t('foxfire.auth.register.nicknamePlaceholder')"
            :input-props="{ autocomplete: 'nickname' }"
            maxlength="50"
            clearable
          />
        </NFormItem>
        <NFormItem :label="t('foxfire.auth.register.password')" path="password">
          <NInput
            v-model:value="form.password"
            :placeholder="t('foxfire.auth.register.passwordPlaceholder')"
            :input-props="{ autocomplete: 'new-password' }"
            show-password-on="click"
            type="password"
          />
        </NFormItem>
        <NFormItem :label="t('foxfire.auth.register.confirm')" path="confirm">
          <NInput
            v-model:value="form.confirm"
            :placeholder="t('foxfire.auth.register.confirmPlaceholder')"
            :input-props="{ autocomplete: 'new-password' }"
            show-password-on="click"
            type="password"
          />
        </NFormItem>
        <NButton attr-type="submit" block :loading="auth.loading" type="primary">
          {{ auth.loading ? t('foxfire.auth.register.submitting') : t('foxfire.auth.register.submit') }}
        </NButton>
      </NForm>

      <p class="fx-auth__switch">
        {{ t('foxfire.auth.register.haveAccount') }}
        <NButton text type="primary" @click="emit('switch')">
          {{ t('foxfire.auth.register.goLogin') }}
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

.fx-auth__switch {
  margin: 18px 0 0;
  color: var(--fx-muted);
  font-size: 13px;
  text-align: center;
}
</style>
