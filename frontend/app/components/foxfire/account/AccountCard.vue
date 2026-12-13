<script setup lang="ts">
defineProps<{
  title: string
  description?: string
}>()
</script>

<template>
  <section class="fx-card fx-account-card">
    <header class="fx-account-card__head">
      <div class="fx-account-card__heading">
        <h2 class="fx-account-card__title">{{ title }}</h2>
        <p v-if="description" class="fx-account-card__description">{{ description }}</p>
      </div>
      <div v-if="$slots.actions" class="fx-account-card__actions">
        <slot name="actions" />
      </div>
    </header>
    <div class="fx-account-card__body">
      <slot />
    </div>
  </section>
</template>

<style scoped>
.fx-account-card__head {
  display: flex;
  flex-wrap: wrap;
  gap: 12px 20px;
  align-items: flex-start;
  justify-content: space-between;
}

.fx-account-card__heading {
  min-width: 0;
}

.fx-account-card__title {
  margin: 0;
  font-size: 17px;
  font-weight: 700;
  line-height: 1.4;
}

.fx-account-card__description {
  max-width: 60ch;
  margin: 4px 0 0;
  color: var(--fx-muted);
  font-size: 13px;
}

.fx-account-card__actions {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  align-items: center;
}

.fx-account-card__body {
  margin-top: 16px;
}
</style>
