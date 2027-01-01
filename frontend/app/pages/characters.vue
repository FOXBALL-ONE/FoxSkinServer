<script setup lang="ts">
import { onMounted, ref } from 'vue'
import type { PlayerCharacter, PlayerCharacterList } from '~/types/player'
import PageHeader from '~/components/foxfire/shell/PageHeader.vue'
import CharacterCard from '~/components/foxfire/character/CharacterCard.vue'
import CharacterNameModal from '~/components/foxfire/character/CharacterNameModal.vue'
import DressUpModal from '~/components/foxfire/character/DressUpModal.vue'
import { describeCharacterError } from '~/components/foxfire/character/characterError'

definePageMeta({ layout: 'console', auth: 'required' })

const { t } = useI18n()
const http = useHttp()
const message = useMessage()
const dialog = useDialog()

const players = ref<PlayerCharacter[]>([])
const loading = ref(true)
const loadError = ref('')
const deletingId = ref<number | null>(null)

const nameModalShow = ref(false)
const nameModalMode = ref<'create' | 'rename'>('create')
const renamingPlayer = ref<PlayerCharacter | null>(null)

const dressUpShow = ref(false)
const dressUpPlayer = ref<PlayerCharacter | null>(null)

useHead(() => ({
  title: `${t('foxfire.characters.title')} · ${t('foxfire.shell.brand')}`,
}))

async function load() {
  loading.value = true
  loadError.value = ''
  try {
    const data = await http.get<PlayerCharacterList>('/users/me/players')
    players.value = data.list
  } catch (error: unknown) {
    loadError.value = describeCharacterError(error, t('foxfire.characters.loadFailed'))
  } finally {
    loading.value = false
  }
}

function openCreate() {
  nameModalMode.value = 'create'
  renamingPlayer.value = null
  nameModalShow.value = true
}

function openRename(player: PlayerCharacter) {
  nameModalMode.value = 'rename'
  renamingPlayer.value = player
  nameModalShow.value = true
}

function openDressUp(player: PlayerCharacter) {
  dressUpPlayer.value = player
  dressUpShow.value = true
}

function confirmDelete(player: PlayerCharacter) {
  dialog.warning({
    title: t('foxfire.characters.delete.confirmTitle'),
    content: t('foxfire.characters.delete.confirmContent', { name: player.name }),
    positiveText: t('foxfire.characters.delete.confirmOk'),
    negativeText: t('foxfire.common.cancel'),
    onPositiveClick: () => deletePlayer(player),
  })
}

async function deletePlayer(player: PlayerCharacter) {
  if (deletingId.value !== null) return
  deletingId.value = player.id
  try {
    await http.delete(`/users/me/players/${player.id}`)
    message.success(t('foxfire.characters.delete.success', { name: player.name }))
    await load()
  } catch (error: unknown) {
    message.error(describeCharacterError(error, t('foxfire.characters.delete.failed')))
  } finally {
    deletingId.value = null
  }
}

onMounted(() => {
  void load()
})
</script>

<template>
  <div class="fx-characters">
    <PageHeader
      :title="t('foxfire.characters.title')"
      :description="t('foxfire.characters.description')"
    >
      <template #actions>
        <NButton type="primary" @click="openCreate">
          <svg
            aria-hidden="true"
            fill="none"
            stroke="currentColor"
            stroke-linecap="square"
            stroke-width="1.75"
            viewBox="0 0 24 24"
          >
            <path d="M12 5v14M5 12h14" />
          </svg>
          {{ t('foxfire.characters.create') }}
        </NButton>
      </template>
    </PageHeader>

    <div v-if="loading" class="fx-characters__grid">
      <div v-for="index in 3" :key="index" class="fx-card fx-characters__skeleton">
        <NSkeleton height="150px" :sharp="false" />
        <NSkeleton text :repeat="2" />
      </div>
    </div>

    <NEmpty v-else-if="loadError" class="fx-characters__state" :description="loadError">
      <template #extra>
        <NButton @click="load">{{ t('foxfire.common.retry') }}</NButton>
      </template>
    </NEmpty>

    <NEmpty
      v-else-if="players.length === 0"
      class="fx-characters__state"
      :description="t('foxfire.characters.emptyDescription')"
    >
      <template #extra>
        <NButton type="primary" @click="openCreate">{{ t('foxfire.characters.create') }}</NButton>
      </template>
    </NEmpty>

    <div v-else class="fx-characters__grid">
      <CharacterCard
        v-for="player in players"
        :key="player.id"
        :player="player"
        :deleting="deletingId === player.id"
        @rename="openRename(player)"
        @dress-up="openDressUp(player)"
        @delete="confirmDelete(player)"
      />
    </div>

    <CharacterNameModal
      v-model:show="nameModalShow"
      :mode="nameModalMode"
      :player="renamingPlayer"
      @saved="load"
    />

    <DressUpModal v-model:show="dressUpShow" :player="dressUpPlayer" @updated="load" />
  </div>
</template>

<style scoped>
.fx-characters__grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(280px, 1fr));
  gap: 16px;
}

.fx-characters__skeleton {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.fx-characters__state {
  padding: 56px 16px;
}
</style>
