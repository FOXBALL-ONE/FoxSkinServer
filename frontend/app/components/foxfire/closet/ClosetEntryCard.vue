<script setup lang="ts">
import { NButton } from 'naive-ui'
import TextureCard from '~/components/foxfire/texture/TextureCard.vue'
import type { ClosetTexture } from '~/types/texture'

defineProps<{
  entry: ClosetTexture
}>()

const emit = defineEmits<{
  select: [entry: ClosetTexture]
  rename: [entry: ClosetTexture]
  remove: [entry: ClosetTexture]
}>()

const { t } = useI18n()
</script>

<template>
  <div class="fx-closet-item">
    <TextureCard
      :texture="entry"
      :item-name="entry.item_name"
      @select="emit('select', entry)"
    />
    <div class="fx-closet-item__foot">
      <span class="fx-closet-item__origin fx-muted">
        <template v-if="entry.item_name">
          {{ t('foxfire.closet.originalName', { name: entry.name }) }}
        </template>
      </span>
      <span class="fx-closet-item__actions">
        <NButton text size="small" @click="emit('rename', entry)">
          {{ t('foxfire.closet.rename.action') }}
        </NButton>
        <NButton text size="small" type="error" @click="emit('remove', entry)">
          {{ t('foxfire.closet.remove.action') }}
        </NButton>
      </span>
    </div>
  </div>
</template>

<style scoped>
.fx-closet-item {
  display: flex;
  flex-direction: column;
  min-width: 0;
}

.fx-closet-item__foot {
  display: flex;
  gap: 8px;
  align-items: center;
  justify-content: space-between;
  min-height: 30px;
  padding: 2px 2px 0;
}

.fx-closet-item__origin {
  overflow: hidden;
  font-size: 12px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.fx-closet-item__actions {
  display: flex;
  flex: none;
  gap: 2px;
  align-items: center;
  margin-left: auto;
}
</style>
