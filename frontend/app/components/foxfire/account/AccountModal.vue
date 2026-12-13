<script setup lang="ts">
import { NButton, NModal } from 'naive-ui'

withDefaults(
  defineProps<{
    show: boolean
    title: string
    description?: string
    closable?: boolean
    maskClosable?: boolean
    closeOnEsc?: boolean
  }>(),
  { description: undefined, closable: true, maskClosable: false, closeOnEsc: true },
)

const emit = defineEmits<{
  'update:show': [value: boolean]
}>()

const { t } = useI18n()
</script>

<template>
  <NModal
    :show="show"
    preset="card"
    :title="title"
    :closable="false"
    :mask-closable="maskClosable"
    :close-on-esc="closeOnEsc"
    :style="{
      width: 'min(520px, calc(100vw - 32px))',
      borderRadius: 'var(--fx-radius-modal)',
    }"
    @update:show="emit('update:show', $event)"
  >
    <!-- naive-ui 自带的关闭按钮把 aria-label 写死为英文 close，这里换成带本地化标签的按钮。 -->
    <template v-if="closable" #header-extra>
      <NButton circle quaternary :aria-label="t('foxfire.common.close')" @click="emit('update:show', false)">
        <svg
          aria-hidden="true"
          fill="none"
          stroke="currentColor"
          stroke-linecap="square"
          stroke-width="1.75"
          viewBox="0 0 24 24"
        >
          <path d="M6 6l12 12M18 6L6 18" />
        </svg>
      </NButton>
    </template>
    <p v-if="description" class="fx-account-modal__description">{{ description }}</p>
    <slot />
    <div v-if="$slots.actions" class="fx-account-modal__actions">
      <slot name="actions" />
    </div>
  </NModal>
</template>

<style scoped>
.fx-account-modal__description {
  margin: 0 0 16px;
  color: var(--fx-muted);
  font-size: 13px;
}

.fx-account-modal__actions {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  justify-content: flex-end;
  margin-top: 20px;
}
</style>
