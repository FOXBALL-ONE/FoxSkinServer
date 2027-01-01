<script setup lang="ts">
import FoxMark from './FoxMark.vue'

withDefaults(defineProps<{ to?: string; compact?: boolean }>(), {
  to: '/',
  compact: false,
})

const { t } = useI18n()
</script>

<template>
  <NuxtLink class="brand" :to="to" :aria-label="t('foxfire.shell.brand')">
    <FoxMark :size="24" />
    <span v-if="!compact" class="brand__name">{{ t('foxfire.shell.brand') }}</span>
  </NuxtLink>
</template>

<style scoped>
.brand {
  display: inline-flex;
  gap: 9px;
  align-items: center;
  color: var(--fx-text);
  font-weight: 700;
  letter-spacing: 0.02em;
  text-decoration: none;
}

.brand:hover .brand__name {
  color: var(--fx-primary);
}

.brand__name {
  font-size: 15px;
  line-height: 1;
  transition: color 0.2s;
}
</style>
