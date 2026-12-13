<script setup lang="ts">
import { computed } from 'vue'
import { NSelect, NSwitch } from 'naive-ui'
import AccountCard from './AccountCard.vue'

const { t, locale } = useI18n()
const preferences = usePreferencesStore()

const languageOptions = computed(() => [
  { label: t('foxfire.account.preferences.languageZh'), value: 'zh-CN' },
  { label: t('foxfire.account.preferences.languageEn'), value: 'en' },
])

function changeLocale(value: string) {
  if (value !== 'zh-CN' && value !== 'en') return
  preferences.setLocale(value)
  locale.value = value
}

function changeDark(value: boolean) {
  if (value !== preferences.isDark) preferences.toggleColorMode()
}
</script>

<template>
  <AccountCard
    :title="t('foxfire.account.preferences.title')"
    :description="t('foxfire.account.preferences.description')"
  >
    <div class="fx-preference">
      <div class="fx-preference__text">
        <p class="fx-preference__label">{{ t('foxfire.account.preferences.language') }}</p>
        <p class="fx-preference__hint">{{ t('foxfire.account.preferences.languageHint') }}</p>
      </div>
      <NSelect
        class="fx-preference__control"
        :value="preferences.locale"
        :options="languageOptions"
        :aria-label="t('foxfire.account.preferences.language')"
        @update:value="changeLocale"
      />
    </div>

    <div class="fx-preference">
      <div class="fx-preference__text">
        <p class="fx-preference__label">{{ t('foxfire.account.preferences.theme') }}</p>
        <p class="fx-preference__hint">{{ t('foxfire.account.preferences.themeHint') }}</p>
      </div>
      <NSwitch
        :value="preferences.isDark"
        :aria-label="t('foxfire.account.preferences.theme')"
        @update:value="changeDark"
      />
    </div>
  </AccountCard>
</template>

<style scoped>
.fx-preference {
  display: flex;
  gap: 20px;
  align-items: center;
  justify-content: space-between;
  padding: 12px 0;
  border-bottom: 1px solid var(--fx-line);
}

.fx-preference:first-child {
  padding-top: 0;
}

.fx-preference:last-child {
  padding-bottom: 0;
  border-bottom: 0;
}

.fx-preference__text {
  min-width: 0;
}

.fx-preference__label {
  margin: 0;
  font-size: 14px;
  font-weight: 600;
}

.fx-preference__hint {
  margin: 2px 0 0;
  color: var(--fx-muted);
  font-size: 12px;
}

.fx-preference__control {
  flex: none;
  width: 160px;
}
</style>
