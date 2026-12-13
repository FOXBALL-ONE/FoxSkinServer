<script setup lang="ts">
const preferences = usePreferencesStore()
const { t } = useI18n()
</script>

<template>
  <NButton
    circle
    quaternary
    :aria-label="preferences.isDark
      ? t('foxfire.shell.theme.toLight')
      : t('foxfire.shell.theme.toDark')"
    @click="preferences.toggleColorMode()"
  >
    <svg
      v-if="preferences.isDark"
      aria-hidden="true"
      fill="none"
      stroke="currentColor"
      stroke-linecap="square"
      stroke-width="1.75"
      viewBox="0 0 24 24"
    >
      <path d="M12 3v2M12 19v2M4.6 4.6 6 6M18 18l1.4 1.4M3 12h2M19 12h2M4.6 19.4 6 18M18 6l1.4-1.4" />
      <circle cx="12" cy="12" r="4" />
    </svg>
    <svg
      v-else
      aria-hidden="true"
      fill="none"
      stroke="currentColor"
      stroke-linecap="square"
      stroke-width="1.75"
      viewBox="0 0 24 24"
    >
      <path d="M20 14.5A8 8 0 1 1 9.5 4a6.5 6.5 0 0 0 10.5 10.5z" />
    </svg>
  </NButton>
</template>
