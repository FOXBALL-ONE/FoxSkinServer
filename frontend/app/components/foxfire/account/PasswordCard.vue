<script setup lang="ts">
import { ref } from 'vue'
import { NButton } from 'naive-ui'
import AccountCard from './AccountCard.vue'
import PasswordModal from './PasswordModal.vue'

const { t } = useI18n()
const open = ref(false)
</script>

<template>
  <AccountCard
    :title="t('foxfire.account.security.passwordTitle')"
    :description="t('foxfire.account.security.passwordDescription')"
  >
    <template #actions>
      <NButton @click="open = true">{{ t('foxfire.account.security.changePassword') }}</NButton>
    </template>

    <p class="fx-password__rule">{{ t('foxfire.account.security.passwordRule') }}</p>

    <PasswordModal v-model:show="open" />
  </AccountCard>
</template>

<style scoped>
.fx-password__rule {
  margin: 0;
  color: var(--fx-muted);
  font-size: 13px;
}
</style>
