<script setup lang="ts">
import { computed } from 'vue'
import dayjs from 'dayjs'
import AccountCard from './AccountCard.vue'

const { t } = useI18n()
const auth = useAuthStore()

const profile = computed(() => auth.profile)

function formatDate(value?: string | null) {
  return value ? dayjs(value).format('YYYY-MM-DD HH:mm') : ''
}
</script>

<template>
  <AccountCard
    :title="t('foxfire.account.details.title')"
    :description="t('foxfire.account.details.readOnlyHint')"
  >
    <dl class="fx-details">
      <div class="fx-details__row">
        <dt class="fx-details__label">{{ t('foxfire.account.details.username') }}</dt>
        <dd class="fx-details__value fx-mono">{{ profile?.username }}</dd>
      </div>
      <div class="fx-details__row">
        <dt class="fx-details__label">{{ t('foxfire.account.details.email') }}</dt>
        <dd class="fx-details__value">{{ profile?.email }}</dd>
      </div>
      <div class="fx-details__row">
        <dt class="fx-details__label">{{ t('foxfire.account.details.userId') }}</dt>
        <dd class="fx-details__value fx-mono">{{ profile?.user_id }}</dd>
      </div>
      <div class="fx-details__row">
        <dt class="fx-details__label">{{ t('foxfire.account.details.registeredAt') }}</dt>
        <dd class="fx-details__value fx-mono">{{ formatDate(profile?.register_at) }}</dd>
      </div>
      <div class="fx-details__row">
        <dt class="fx-details__label">{{ t('foxfire.account.details.lastSignIn') }}</dt>
        <dd class="fx-details__value fx-mono">{{ formatDate(profile?.last_sign_at) }}</dd>
      </div>
    </dl>
  </AccountCard>
</template>

<style scoped>
.fx-details {
  margin: 0;
}

.fx-details__row {
  display: flex;
  gap: 16px;
  align-items: baseline;
  justify-content: space-between;
  padding: 10px 0;
  border-bottom: 1px solid var(--fx-line);
}

.fx-details__row:first-child {
  padding-top: 0;
}

.fx-details__row:last-child {
  padding-bottom: 0;
  border-bottom: 0;
}

.fx-details__label {
  flex: none;
  color: var(--fx-muted);
  font-size: 13px;
}

.fx-details__value {
  min-width: 0;
  margin: 0;
  font-size: 14px;
  text-align: right;
  overflow-wrap: anywhere;
}
</style>
