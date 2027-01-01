<script setup lang="ts">
import { computed } from 'vue'
import dayjs from 'dayjs'
import type { ClosetTexture, LibraryTexture } from '~/types/texture'
import TextureThumb from './TextureThumb.vue'
import { useTextureLookup } from './useTextureLookup'

const props = withDefaults(
  defineProps<{
    texture: LibraryTexture | ClosetTexture
    itemName?: string | null
  }>(),
  { itemName: null },
)

const emit = defineEmits<{
  select: [texture: LibraryTexture | ClosetTexture]
}>()

const { t } = useI18n()
const { remember } = useTextureLookup()

const TYPE_LABEL_KEYS = {
  steve: 'foxfire.library.type.steve',
  alex: 'foxfire.library.type.alex',
  cape: 'foxfire.library.type.cape',
} as const

const displayName = computed(() => props.itemName?.trim() || props.texture.name)
const typeLabel = computed(() => t(TYPE_LABEL_KEYS[props.texture.type]))
const uploadDate = computed(() => dayjs(props.texture.upload_at).format('YYYY-MM-DD'))
const openLabel = computed(() => t('foxfire.library.card.open', { name: displayName.value }))

function onSelect() {
  remember(props.texture)
  emit('select', props.texture)
}
</script>

<template>
  <button
    class="fx-texture-card fx-card"
    type="button"
    :aria-label="openLabel"
    @click="onSelect"
  >
    <span class="fx-texture-card__stage">
      <ClientOnly>
        <TextureThumb class="fx-texture-card__thumb" :hash="texture.hash" :type="texture.type" />
        <template #fallback>
          <span class="fx-texture-card__fallback">
            <NSkeleton height="100%" :sharp="true" />
          </span>
        </template>
      </ClientOnly>
    </span>
    <span class="fx-texture-card__body">
      <span class="fx-texture-card__name">{{ displayName }}</span>
      <span class="fx-texture-card__meta fx-muted">
        <span>{{ typeLabel }}</span>
        <span aria-hidden="true">·</span>
        <time class="fx-mono" :datetime="texture.upload_at">{{ uploadDate }}</time>
      </span>
    </span>
  </button>
</template>

<style scoped>
.fx-texture-card {
  display: flex;
  flex-direction: column;
  width: 100%;
  padding: 0;
  overflow: hidden;
  color: inherit;
  font: inherit;
  text-align: left;
  cursor: pointer;
  transition: border-color 0.2s, box-shadow 0.2s, transform 0.2s;
}

.fx-texture-card:hover {
  border-color: var(--fx-primary);
  box-shadow: var(--fx-shadow-float);
  transform: translateY(-2px);
}

.fx-texture-card:focus-visible {
  outline: 2px solid var(--fx-primary);
  outline-offset: 2px;
}

.fx-texture-card__stage {
  display: flex;
  align-items: center;
  justify-content: center;
  height: 216px;
  padding: 12px;
  box-sizing: border-box;
}

.fx-texture-card .fx-texture-card__thumb {
  flex: none;
  width: 96px;
  height: 192px;
}

.fx-texture-card__fallback {
  position: relative;
  display: block;
  width: 96px;
  height: 192px;
  aspect-ratio: 1 / 2;
  overflow: hidden;
  background: var(--fx-card-muted);
  border-radius: var(--fx-radius);
}

.fx-texture-card__body {
  display: flex;
  flex-direction: column;
  gap: 4px;
  min-width: 0;
  padding: 12px 14px 14px;
}

.fx-texture-card__name {
  overflow: hidden;
  color: var(--fx-text);
  font-size: 14px;
  font-weight: 600;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.fx-texture-card__meta {
  display: flex;
  gap: 6px;
  align-items: center;
  overflow: hidden;
  font-size: 12px;
  white-space: nowrap;
}
</style>
