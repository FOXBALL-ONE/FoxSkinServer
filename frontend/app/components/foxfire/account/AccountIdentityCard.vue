<script setup lang="ts">
import { computed, ref } from 'vue'
import { NButton } from 'naive-ui'
import UserAvatar from '~/components/foxfire/shell/UserAvatar.vue'
import AccountCard from './AccountCard.vue'
import NicknameModal from './NicknameModal.vue'
import { errorMessage } from './utils'

const { t } = useI18n()
const auth = useAuthStore()
const dialog = useDialog()
const message = useMessage()

const fileInput = ref<HTMLInputElement | null>(null)
const uploading = ref(false)
const removing = ref(false)
const nicknameOpen = ref(false)

const profile = computed(() => auth.profile)
const displayName = computed(() => profile.value?.nickname || profile.value?.username || '')
const avatarSrc = computed(() => auth.avatarUrl)
const busy = computed(() => uploading.value || removing.value)

function pickAvatar(event: Event) {
  const input = event.target as HTMLInputElement
  const file = input.files?.[0]
  input.value = ''
  if (file) void uploadAvatar(file)
}

async function uploadAvatar(file: File) {
  if (file.size > 2 * 1024 * 1024) {
    message.error(t('foxfire.account.identity.avatarTooLarge'))
    return
  }
  uploading.value = true
  try {
    await auth.uploadAvatar(file)
    message.success(t('foxfire.account.identity.avatarUploaded'))
  } catch (error: unknown) {
    message.error(errorMessage(error, t('foxfire.account.identity.avatarUploadFailed')))
  } finally {
    uploading.value = false
  }
}

function confirmRemoveAvatar() {
  dialog.warning({
    title: t('foxfire.account.identity.removeAvatarConfirmTitle'),
    content: t('foxfire.account.identity.removeAvatarConfirmContent'),
    positiveText: t('foxfire.account.identity.removeAvatarConfirmOk'),
    negativeText: t('foxfire.common.cancel'),
    onPositiveClick: async () => {
      removing.value = true
      try {
        await auth.removeAvatar()
        message.success(t('foxfire.account.identity.avatarRemoved'))
      } catch (error: unknown) {
        message.error(errorMessage(error, t('foxfire.account.identity.avatarRemoveFailed')))
      } finally {
        removing.value = false
      }
    },
  })
}
</script>

<template>
  <AccountCard
    :title="t('foxfire.account.identity.title')"
    :description="t('foxfire.account.identity.description')"
  >
    <template #actions>
      <NButton :disabled="busy" @click="nicknameOpen = true">
        {{ t('foxfire.account.identity.changeNickname') }}
      </NButton>
    </template>

    <div class="fx-identity">
      <UserAvatar :name="displayName" :size="76" :src="avatarSrc" />
      <div class="fx-identity__body">
        <p class="fx-identity__name">{{ profile?.nickname }}</p>
        <p class="fx-identity__handle fx-mono">@{{ profile?.username }}</p>
        <div class="fx-identity__actions">
          <NButton size="small" :loading="uploading" :disabled="removing" @click="fileInput?.click()">
            {{ t('foxfire.account.identity.uploadAvatar') }}
          </NButton>
          <NButton
            v-if="profile?.avatar_url"
            size="small"
            :loading="removing"
            :disabled="uploading"
            @click="confirmRemoveAvatar"
          >
            {{ t('foxfire.account.identity.removeAvatar') }}
          </NButton>
          <input
            ref="fileInput"
            class="fx-identity__file"
            type="file"
            accept="image/png,image/jpeg,image/gif"
            aria-hidden="true"
            tabindex="-1"
            @change="pickAvatar"
          >
        </div>
        <p class="fx-identity__hint">{{ t('foxfire.account.identity.avatarHint') }}</p>
      </div>
    </div>

    <NicknameModal v-model:show="nicknameOpen" />
  </AccountCard>
</template>

<style scoped>
.fx-identity {
  display: flex;
  gap: 20px;
  align-items: flex-start;
}

.fx-identity__body {
  min-width: 0;
}

.fx-identity__name {
  margin: 0;
  font-size: 19px;
  font-weight: 700;
  line-height: 1.3;
  overflow-wrap: anywhere;
}

.fx-identity__handle {
  margin: 4px 0 0;
  color: var(--fx-muted);
  font-size: 13px;
}

.fx-identity__actions {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-top: 14px;
}

.fx-identity__hint {
  margin: 10px 0 0;
  color: var(--fx-muted);
  font-size: 12px;
}

.fx-identity__file {
  position: absolute;
  width: 1px;
  height: 1px;
  padding: 0;
  margin: -1px;
  overflow: hidden;
  white-space: nowrap;
  border: 0;
  clip: rect(0 0 0 0);
}

@media (max-width: 560px) {
  .fx-identity {
    flex-direction: column;
    align-items: center;
    text-align: center;
  }

  .fx-identity__actions {
    justify-content: center;
  }
}
</style>
