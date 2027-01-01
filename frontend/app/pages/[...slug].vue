<script setup lang="ts">
definePageMeta({ layout: 'public' })

const { t } = useI18n()

if (import.meta.server) {
  setResponseStatus(404)
}

useHead(() => ({
  title: `${t('foxfire.shell.notFound.title')} · ${t('foxfire.shell.brand')}`,
}))
</script>

<template>
  <main class="fx-page notfound">
    <p class="notfound__code" aria-hidden="true">404</p>
    <h1 class="notfound__title">{{ t('foxfire.shell.notFound.title') }}</h1>
    <p class="notfound__description">{{ t('foxfire.shell.notFound.description') }}</p>

    <div class="fx-pixel-rule notfound__rule" />

    <div class="notfound__actions">
      <NButton size="large" type="primary" @click="navigateTo('/')">
        {{ t('foxfire.shell.notFound.backHome') }}
      </NButton>
      <NButton size="large" @click="navigateTo('/skinlib')">
        {{ t('foxfire.shell.notFound.goLibrary') }}
      </NButton>
    </div>
  </main>
</template>

<style scoped>
.notfound {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  justify-content: center;
  min-height: 60svh;
  padding-block: 72px;
}

.notfound__code {
  margin: 0;
  color: var(--fx-primary);
  font-family: var(--fx-mono);
  font-size: clamp(72px, 16vw, 148px);
  font-weight: 700;
  letter-spacing: -0.04em;
  line-height: 0.9;
}

.notfound__title {
  margin: 24px 0 0;
  color: var(--fx-text);
  font-size: 24px;
  font-weight: 700;
}

.notfound__description {
  max-width: 46ch;
  margin: 10px 0 0;
  color: var(--fx-muted);
  font-size: 15px;
}

.notfound__rule {
  width: min(320px, 70%);
  margin: 28px 0;
}

.notfound__actions {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
}
</style>
