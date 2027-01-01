<script setup lang="ts">
import { computed } from 'vue'
import type { DropdownOption } from 'naive-ui'

const preferences = usePreferencesStore()
const { t, locale } = useI18n()

const options = computed<DropdownOption[]>(() => [
  { key: 'zh-CN', label: t('foxfire.shell.language.zh') },
  { key: 'en', label: t('foxfire.shell.language.en') },
])

const currentLabel = computed(() =>
  preferences.locale === 'zh-CN'
    ? t('foxfire.shell.language.zh')
    : t('foxfire.shell.language.en'),
)

function select(key: string | number) {
  const code = String(key) as 'zh-CN' | 'en'
  preferences.setLocale(code)
  locale.value = code
}
</script>

<template>
  <NDropdown :options="options" trigger="click" @select="select">
    <NButton class="language-switch" quaternary size="small" :aria-label="t('foxfire.shell.language.label')">
      <svg
        aria-hidden="true"
        fill="none"
        stroke="currentColor"
        stroke-linecap="square"
        stroke-width="1.75"
        viewBox="0 0 24 24"
      >
        <circle cx="12" cy="12" r="8" />
        <path d="M4 12h16M12 4a14 14 0 0 1 0 16M12 4a14 14 0 0 0 0 16" />
      </svg>
      <span class="language-switch__label">{{ currentLabel }}</span>
    </NButton>
  </NDropdown>
</template>

<style scoped>
.language-switch {
  gap: 6px;
}

.language-switch__label {
  font-size: 13px;
}

@media (max-width: 640px) {
  .language-switch__label {
    display: none;
  }
}
</style>
