<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { NSkeleton } from 'naive-ui'

const props = defineProps<{
  uri: string
}>()

const { t } = useI18n()
const dataUrl = ref('')
const failed = ref(false)

onMounted(async () => {
  try {
    const { toDataURL } = await import('qrcode')
    dataUrl.value = await toDataURL(props.uri, { width: 220, margin: 2 })
  } catch {
    failed.value = true
  }
})
</script>

<template>
  <div class="fx-totp-qr">
    <NSkeleton v-if="!dataUrl && !failed" :width="220" :height="220" />
    <img
      v-else-if="dataUrl"
      class="fx-totp-qr__image"
      :src="dataUrl"
      width="220"
      height="220"
      :alt="t('foxfire.account.totp.setup.qrAlt')"
    >
    <p v-else class="fx-totp-qr__error">{{ t('foxfire.account.totp.setup.qrFailed') }}</p>
  </div>
</template>

<style scoped>
.fx-totp-qr {
  display: grid;
  place-items: center;
}

.fx-totp-qr__image {
  display: block;
  padding: 8px;
  background: var(--fx-card);
  border: 1px solid var(--fx-line);
  border-radius: var(--fx-radius);
}

.fx-totp-qr__error {
  margin: 0;
  color: var(--fx-error);
  font-size: 13px;
}
</style>
