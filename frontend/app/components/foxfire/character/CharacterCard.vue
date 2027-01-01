<script setup lang="ts">
import { computed } from 'vue'
import dayjs from 'dayjs'
import type { PlayerCharacter } from '~/types/player'
import TextureThumb from '~/components/foxfire/texture/TextureThumb.vue'

const props = withDefaults(
  defineProps<{
    player: PlayerCharacter
    deleting?: boolean
    canChooseSkinStation?: boolean
  }>(),
  { deleting: false },
)

const emit = defineEmits<{
  rename: []
  dressUp: []
  delete: []
  chooseSkinStation: []
}>()

const { t } = useI18n()

const skinBound = computed(() => props.player.skin_texture_id > 0)
const capeBound = computed(() => props.player.cape_texture_id > 0)
const updatedAt = computed(() => dayjs(props.player.last_modified).format('YYYY-MM-DD HH:mm'))
</script>

<template>
  <article class="fx-character-card fx-card">
    <div class="fx-character-card__stage">
      <ClientOnly>
        <div class="fx-character-card__figures">
          <TextureThumb
            v-if="player.skin_hash"
            class="fx-character-card__skin"
            :hash="player.skin_hash"
            type="steve"
            :scale="3"
          />
          <div v-else class="fx-character-card__placeholder">
            <svg
              aria-hidden="true"
              fill="none"
              stroke="currentColor"
              stroke-linecap="square"
              stroke-width="1.75"
              viewBox="0 0 24 24"
            >
              <path d="M12 3a4 4 0 1 0 0 8 4 4 0 0 0 0-8zM5 21a7 7 0 0 1 14 0" />
            </svg>
            <span>
              {{
                skinBound
                  ? t('foxfire.characters.card.skinUnavailable')
                  : t('foxfire.characters.card.noSkin')
              }}
            </span>
          </div>
          <TextureThumb
            v-if="player.cape_hash"
            class="fx-character-card__cape"
            :hash="player.cape_hash"
            type="cape"
            :padded="false"
            :scale="3"
          />
        </div>
        <template #fallback>
          <NSkeleton class="fx-character-card__skeleton" height="132px" :sharp="true" />
        </template>
      </ClientOnly>
    </div>

    <div class="fx-character-card__body">
      <div class="fx-character-card__heading">
        <h2 class="fx-character-card__name">{{ player.name }}</h2>
        <span class="fx-character-card__uuid fx-mono" :title="player.uuid">{{ player.uuid }}</span>
      </div>

      <dl class="fx-character-card__bindings">
        <div class="fx-character-card__binding">
          <dt>{{ t('foxfire.characters.card.skin') }}</dt>
          <dd>
            <NTag size="small" :type="skinBound ? 'success' : 'default'" :bordered="false">
              {{
                skinBound
                  ? t('foxfire.characters.card.bound')
                  : t('foxfire.characters.card.unbound')
              }}
            </NTag>
            <span v-if="skinBound" class="fx-mono fx-muted">#{{ player.skin_texture_id }}</span>
          </dd>
        </div>
        <div class="fx-character-card__binding">
          <dt>{{ t('foxfire.characters.card.cape') }}</dt>
          <dd>
            <NTag size="small" :type="capeBound ? 'success' : 'default'" :bordered="false">
              {{
                capeBound
                  ? t('foxfire.characters.card.bound')
                  : t('foxfire.characters.card.unbound')
              }}
            </NTag>
            <span v-if="capeBound" class="fx-mono fx-muted">#{{ player.cape_texture_id }}</span>
          </dd>
        </div>
      </dl>

      <p v-if="player.skin_station_profile_name" class="fx-character-card__updated">
        {{ t('foxfire.characters.skinStations.skinStation') }} · {{ player.skin_station_profile_name }}
      </p>

      <p class="fx-character-card__updated fx-muted">
        {{ t('foxfire.characters.card.updatedAt', { time: updatedAt }) }}
      </p>
    </div>

    <footer class="fx-character-card__actions">
      <NButton size="small" @click="emit('rename')">
        {{ t('foxfire.characters.card.rename') }}
      </NButton>
      <NButton size="small" type="primary" @click="emit('dressUp')">
        {{ t('foxfire.characters.card.dressUp') }}
      </NButton>
      <NButton
        v-if="canChooseSkinStation"
        size="small"
        @click="emit('chooseSkinStation')"
      >
        {{ t('foxfire.characters.skinStations.skinStation') }}
      </NButton>
      <NButton
        size="small"
        type="error"
        ghost
        :loading="deleting"
        :disabled="deleting"
        @click="emit('delete')"
      >
        {{ t('foxfire.characters.card.delete') }}
      </NButton>
    </footer>
  </article>
</template>

<style scoped>
.fx-character-card {
  display: flex;
  flex-direction: column;
  padding: 0;
  overflow: hidden;
}

.fx-character-card__stage {
  display: flex;
  align-items: center;
  justify-content: center;
  min-height: 164px;
  padding: 16px;
  background:
    linear-gradient(var(--fx-line) 1px, transparent 1px),
    linear-gradient(90deg, var(--fx-line) 1px, transparent 1px),
    var(--fx-card-muted);
  background-size: 16px 16px;
  border-bottom: 1px solid var(--fx-line);
}

.fx-character-card__figures {
  display: flex;
  gap: 12px;
  align-items: center;
}

.fx-character-card__figures .fx-character-card__skin {
  flex: none;
  width: 64px;
}

.fx-character-card__figures .fx-character-card__cape {
  flex: none;
  width: 34px;
  align-self: flex-end;
}

.fx-character-card__placeholder {
  display: flex;
  flex-direction: column;
  gap: 6px;
  align-items: center;
  color: var(--fx-muted);
  font-size: 12px;
  text-align: center;
}

.fx-character-card__placeholder svg {
  width: 40px;
  height: 40px;
}

.fx-character-card__skeleton {
  width: 180px;
}

.fx-character-card__body {
  display: flex;
  flex: 1;
  flex-direction: column;
  gap: 10px;
  padding: 14px 16px 12px;
}

.fx-character-card__heading {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
}

.fx-character-card__name {
  margin: 0;
  overflow-wrap: anywhere;
  color: var(--fx-text);
  font-size: 17px;
  font-weight: 700;
  line-height: 1.35;
}

.fx-character-card__uuid {
  overflow: hidden;
  color: var(--fx-muted);
  font-size: 10px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.fx-character-card__bindings {
  display: grid;
  gap: 8px;
  margin: 0;
  padding: 10px 0 0;
  border-top: 1px solid var(--fx-line);
}

.fx-character-card__binding {
  display: flex;
  gap: 8px;
  align-items: center;
  justify-content: space-between;
}

.fx-character-card__binding dt {
  color: var(--fx-muted);
  font-size: 12px;
}

.fx-character-card__binding dd {
  display: flex;
  gap: 6px;
  align-items: center;
  margin: 0;
  font-size: 12px;
}

.fx-character-card__updated {
  margin: 0;
  font-size: 11px;
}

.fx-character-card__actions {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  padding: 12px 16px 16px;
  border-top: 1px solid var(--fx-line);
}

.fx-character-card__actions :deep(.n-button) {
  flex: 1;
}

@media (max-width: 420px) {
  .fx-character-card__actions {
    flex-wrap: wrap;
  }
}
</style>
