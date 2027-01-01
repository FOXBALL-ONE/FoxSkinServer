<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { NButton, NEmpty, NSkeleton } from 'naive-ui'
import TextureThumb from '~/components/foxfire/texture/TextureThumb.vue'
import UploadTextureModal from '~/components/foxfire/texture/UploadTextureModal.vue'
import { describeTextureError } from '~/components/foxfire/texture/textureError'
import type { ClosetTextureList } from '~/types/texture'
import type { PlayerCharacter, PlayerCharacterList } from '~/types/player'

definePageMeta({ layout: 'console', auth: 'required' })

interface QuickEntry {
  key: string
  label: string
  hint: string
  icon: string
  to: string | null
  run?: () => void
}

type BlockState = 'loading' | 'ready' | 'error'

const { t } = useI18n()
const auth = useAuthStore()
const http = useHttp()

const showUpload = ref(false)

const displayName = computed(() => auth.user?.nickname?.trim() || auth.user?.username || '')
const greeting = computed(() =>
  displayName.value
    ? t('foxfire.dashboard.greeting', { name: displayName.value })
    : t('foxfire.dashboard.greetingAnonymous'),
)

const characters = ref<PlayerCharacter[]>([])
const characterState = ref<BlockState>('loading')
const characterError = ref('')
const closetCount = ref(0)
const closetState = ref<BlockState>('loading')
const closetError = ref('')

useHead(() => ({
  title: `${t('foxfire.dashboard.title')} · ${t('foxfire.shell.brand')}`,
}))

const quickEntries = computed<QuickEntry[]>(() => [
  {
    key: 'upload',
    label: t('foxfire.dashboard.quick.upload'),
    hint: t('foxfire.dashboard.quick.uploadHint'),
    icon: 'M12 16V4m0 0L7 9m5-5 5 5M4 20h16',
    to: null,
    run: () => {
      showUpload.value = true
    },
  },
  {
    key: 'library',
    label: t('foxfire.dashboard.quick.library'),
    hint: t('foxfire.dashboard.quick.libraryHint'),
    icon: 'M4 4h16v16H4zM4 9h16M9 9v11',
    to: '/skinlib',
  },
  {
    key: 'characters',
    label: t('foxfire.dashboard.quick.characters'),
    hint: t('foxfire.dashboard.quick.charactersHint'),
    icon: 'M4 4h7v7H4zM13 4h7v7h-7zM4 13h7v7H4zM13 13h7v7h-7z',
    to: '/characters',
  },
  {
    key: 'account',
    label: t('foxfire.dashboard.quick.account'),
    hint: t('foxfire.dashboard.quick.accountHint'),
    icon: 'M12 12a4 4 0 1 0 0-8 4 4 0 0 0 0 8zM4 21a8 8 0 0 1 16 0',
    to: '/account',
  },
])

async function loadCharacters() {
  characterState.value = 'loading'
  characterError.value = ''
  try {
    const data = await http.get<PlayerCharacterList>('/users/me/players')
    characters.value = data.list
    characterState.value = 'ready'
  } catch (error: unknown) {
    characterError.value = describeTextureError(
      error,
      t('foxfire.dashboard.characters.loadFailed'),
    )
    characterState.value = 'error'
  }
}

/** 只取分页总数：size 用后端允许的最小值 1，避免为一个数字拉整页材质。 */
async function loadClosetCount() {
  closetState.value = 'loading'
  closetError.value = ''
  try {
    const data = await http.get<ClosetTextureList>('/users/me/closet', { page: 1, size: 1 })
    closetCount.value = data.pagination.total
    closetState.value = 'ready'
  } catch (error: unknown) {
    closetError.value = describeTextureError(error, t('foxfire.dashboard.stats.closetLoadFailed'))
    closetState.value = 'error'
  }
}

function appearanceOf(player: PlayerCharacter) {
  const parts = [
    player.skin_hash ? t('foxfire.dashboard.characters.skinReady') : t('foxfire.dashboard.characters.noSkin'),
  ]
  if (player.cape_hash) parts.push(t('foxfire.dashboard.characters.capeReady'))
  return parts.join(' · ')
}

function openCharacters() {
  void navigateTo('/characters')
}

onMounted(() => {
  void auth.hydrate()
  void loadCharacters()
  void loadClosetCount()
})
</script>

<template>
  <div class="fx-dashboard">
    <header class="fx-dashboard__hero">
      <div class="fx-dashboard__hero-text">
        <h1 class="fx-dashboard__greeting">{{ greeting }}</h1>
        <p class="fx-dashboard__lead">{{ t('foxfire.dashboard.lead') }}</p>
      </div>
      <NButton type="primary" @click="showUpload = true">
        {{ t('foxfire.dashboard.upload') }}
      </NButton>
    </header>

    <section class="fx-dashboard__stats" :aria-label="t('foxfire.dashboard.stats.label')">
      <div class="fx-stat fx-card">
        <span class="fx-stat__label">{{ t('foxfire.dashboard.stats.characters') }}</span>
        <NuxtLink class="fx-stat__value fx-mono" to="/characters">
          <NSkeleton v-if="characterState === 'loading'" text :sharp="true" style="width: 56px" />
          <template v-else-if="characterState === 'error'">—</template>
          <template v-else>{{ characters.length }}</template>
        </NuxtLink>
        <span class="fx-stat__hint">{{ t('foxfire.dashboard.stats.charactersHint') }}</span>
        <div v-if="characterState === 'error'" class="fx-stat__error">
          <span>{{ characterError }}</span>
          <NButton text size="tiny" @click="loadCharacters">
            {{ t('foxfire.common.retry') }}
          </NButton>
        </div>
      </div>

      <div class="fx-stat fx-card">
        <span class="fx-stat__label">{{ t('foxfire.dashboard.stats.closet') }}</span>
        <NuxtLink class="fx-stat__value fx-mono" to="/closet">
          <NSkeleton v-if="closetState === 'loading'" text :sharp="true" style="width: 56px" />
          <template v-else-if="closetState === 'error'">—</template>
          <template v-else>{{ closetCount }}</template>
        </NuxtLink>
        <span class="fx-stat__hint">{{ t('foxfire.dashboard.stats.closetHint') }}</span>
        <div v-if="closetState === 'error'" class="fx-stat__error">
          <span>{{ closetError }}</span>
          <NButton text size="tiny" @click="loadClosetCount">
            {{ t('foxfire.common.retry') }}
          </NButton>
        </div>
      </div>
    </section>

    <div class="fx-dashboard__columns">
      <section class="fx-card fx-dashboard__characters">
        <header class="fx-dashboard__section-head">
          <div>
            <h2 class="fx-dashboard__section-title">
              {{ t('foxfire.dashboard.characters.title') }}
            </h2>
            <p class="fx-dashboard__section-text">
              {{ t('foxfire.dashboard.characters.description') }}
            </p>
          </div>
        </header>

        <div v-if="characterState === 'loading'" class="fx-dashboard__stack">
          <NSkeleton v-for="index in 2" :key="index" height="84px" :sharp="false" />
        </div>

        <NEmpty
          v-else-if="characterState === 'error'"
          :description="characterError"
          class="fx-dashboard__state"
        >
          <template #extra>
            <NButton @click="loadCharacters">{{ t('foxfire.common.retry') }}</NButton>
          </template>
        </NEmpty>

        <NEmpty
          v-else-if="characters.length === 0"
          :description="t('foxfire.dashboard.characters.empty')"
          class="fx-dashboard__state"
        >
          <template #extra>
            <NButton type="primary" @click="openCharacters">
              {{ t('foxfire.dashboard.characters.create') }}
            </NButton>
          </template>
        </NEmpty>

        <ul v-else class="fx-character-list">
          <li v-for="player in characters" :key="player.id" class="fx-character">
            <span class="fx-character__preview">
              <TextureThumb
                v-if="player.skin_hash"
                :hash="player.skin_hash"
                type="steve"
                :scale="2"
              />
              <span v-else class="fx-character__placeholder" aria-hidden="true">
                {{ player.name.slice(0, 1).toUpperCase() }}
              </span>
            </span>
            <span class="fx-character__body">
              <span class="fx-character__name">{{ player.name }}</span>
              <span class="fx-character__meta fx-muted">{{ appearanceOf(player) }}</span>
            </span>
            <NButton
              size="small"
              secondary
              :aria-label="t('foxfire.dashboard.characters.dressNamed', { name: player.name })"
              @click="openCharacters"
            >
              {{ t('foxfire.dashboard.characters.dress') }}
            </NButton>
          </li>
        </ul>
      </section>

      <section class="fx-card fx-dashboard__quick">
        <header class="fx-dashboard__section-head">
          <h2 class="fx-dashboard__section-title">
            {{ t('foxfire.dashboard.quick.title') }}
          </h2>
        </header>
        <div class="fx-quick-grid">
          <template v-for="entry in quickEntries" :key="entry.key">
            <NuxtLink v-if="entry.to" class="fx-quick" :to="entry.to">
              <svg
                aria-hidden="true"
                fill="none"
                stroke="currentColor"
                stroke-linecap="square"
                stroke-width="1.75"
                viewBox="0 0 24 24"
              >
                <path :d="entry.icon" />
              </svg>
              <span class="fx-quick__text">
                <span class="fx-quick__label">{{ entry.label }}</span>
                <span class="fx-quick__hint">{{ entry.hint }}</span>
              </span>
            </NuxtLink>
            <button
              v-else
              class="fx-quick"
              type="button"
              @click="entry.run?.()"
            >
              <svg
                aria-hidden="true"
                fill="none"
                stroke="currentColor"
                stroke-linecap="square"
                stroke-width="1.75"
                viewBox="0 0 24 24"
              >
                <path :d="entry.icon" />
              </svg>
              <span class="fx-quick__text">
                <span class="fx-quick__label">{{ entry.label }}</span>
                <span class="fx-quick__hint">{{ entry.hint }}</span>
              </span>
            </button>
          </template>
        </div>
      </section>
    </div>

    <UploadTextureModal v-model:show="showUpload" @uploaded="loadClosetCount" />
  </div>
</template>

<style scoped>
.fx-dashboard {
  display: flex;
  flex-direction: column;
  gap: 24px;
}

.fx-dashboard__hero {
  display: flex;
  flex-wrap: wrap;
  gap: 16px 24px;
  align-items: flex-end;
  justify-content: space-between;
}

.fx-dashboard__hero-text {
  min-width: 0;
}

.fx-dashboard__greeting {
  margin: 0;
  color: var(--fx-text);
  font-size: 26px;
  font-weight: 700;
  letter-spacing: -0.01em;
  line-height: 1.25;
  overflow-wrap: anywhere;
}

.fx-dashboard__lead {
  max-width: 60ch;
  margin: 8px 0 0;
  color: var(--fx-muted);
  font-size: 14px;
}

.fx-dashboard__stats {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 16px;
}

.fx-stat {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.fx-stat__label {
  color: var(--fx-muted);
  font-size: 13px;
}

.fx-stat__value {
  display: inline-block;
  color: var(--fx-text);
  font-size: 32px;
  font-weight: 700;
  line-height: 1.15;
  text-decoration: none;
}

.fx-stat__value:hover {
  color: var(--fx-primary);
}

.fx-stat__value:focus-visible {
  outline: 2px solid var(--fx-primary);
  outline-offset: 4px;
  border-radius: 4px;
}

.fx-stat__hint {
  color: var(--fx-muted);
  font-size: 12px;
}

.fx-stat__error {
  display: flex;
  flex-wrap: wrap;
  gap: 4px 8px;
  align-items: center;
  color: var(--fx-error);
  font-size: 12px;
}

.fx-dashboard__columns {
  display: grid;
  grid-template-columns: minmax(0, 1.4fr) minmax(0, 1fr);
  gap: 16px;
  align-items: start;
}

.fx-dashboard__section-head {
  display: flex;
  gap: 16px;
  align-items: flex-start;
  justify-content: space-between;
  margin-bottom: 16px;
}

.fx-dashboard__section-title {
  margin: 0;
  color: var(--fx-text);
  font-size: 17px;
  font-weight: 700;
  line-height: 1.35;
}

.fx-dashboard__section-text {
  margin: 4px 0 0;
  color: var(--fx-muted);
  font-size: 13px;
}

.fx-dashboard__stack {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.fx-dashboard__state {
  display: grid;
  min-height: 180px;
  place-items: center;
}

.fx-character-list {
  display: flex;
  flex-direction: column;
  gap: 12px;
  margin: 0;
  padding: 0;
  list-style: none;
}

.fx-character {
  display: flex;
  gap: 12px;
  align-items: center;
  padding: 10px;
  background: var(--fx-card-muted);
  border: 1px solid var(--fx-line);
  border-radius: var(--fx-radius);
}

.fx-character__preview {
  display: block;
  flex: none;
  width: 32px;
  height: 64px;
  overflow: hidden;
  background: var(--fx-card);
  border-radius: 6px;
}

.fx-character__placeholder {
  display: grid;
  width: 100%;
  height: 100%;
  color: var(--fx-muted);
  font-size: 15px;
  font-weight: 700;
  place-items: center;
}

.fx-character__body {
  display: flex;
  flex: 1;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
}

.fx-character__name {
  overflow: hidden;
  color: var(--fx-text);
  font-size: 14px;
  font-weight: 600;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.fx-character__meta {
  overflow: hidden;
  font-size: 12px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.fx-quick-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 10px;
}

.fx-quick {
  display: flex;
  gap: 10px;
  align-items: flex-start;
  padding: 12px;
  color: var(--fx-text);
  font: inherit;
  text-align: left;
  text-decoration: none;
  cursor: pointer;
  background: var(--fx-card-muted);
  border: 1px solid var(--fx-line);
  border-radius: var(--fx-radius);
  transition: border-color 0.2s, background-color 0.2s;
}

.fx-quick:hover {
  background: var(--fx-card);
  border-color: var(--fx-primary);
}

.fx-quick:focus-visible {
  outline: 2px solid var(--fx-primary);
  outline-offset: 2px;
}

.fx-quick svg {
  flex: none;
  width: 18px;
  height: 18px;
  margin-top: 1px;
  color: var(--fx-primary);
}

.fx-quick__text {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
}

.fx-quick__label {
  font-size: 14px;
  font-weight: 600;
}

.fx-quick__hint {
  color: var(--fx-muted);
  font-size: 12px;
  line-height: 1.5;
}

@media (max-width: 900px) {
  .fx-dashboard__columns {
    grid-template-columns: minmax(0, 1fr);
  }
}

@media (max-width: 640px) {
  .fx-dashboard__greeting {
    font-size: 22px;
  }

  .fx-stat__value {
    font-size: 28px;
  }
}

@media (max-width: 520px) {
  .fx-quick-grid {
    grid-template-columns: minmax(0, 1fr);
  }

  .fx-character {
    flex-wrap: wrap;
  }
}
</style>
