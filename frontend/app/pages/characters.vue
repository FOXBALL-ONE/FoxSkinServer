<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import type { PlayerCharacter, PlayerCharacterList } from '~/types/player'
import type { SkinStationAccount, SkinStationBinding } from '~/types/skinStation'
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

const skinBindings = ref<SkinStationBinding[]>([])
const skinStationShow = ref(false)
const skinStationPlayer = ref<PlayerCharacter | null>(null)
const skinStationBindingId = ref<number | null>(null)
const skinStationProfileUuid = ref<string | null>(null)
const savingSkinStation = ref(false)
const bindingOptions = computed(() => skinBindings.value.map(binding => ({
  label: `${binding.station.name} · ${binding.external_username}`,
  value: binding.id,
  disabled: !binding.station.enabled,
})))
const profileOptions = computed(() => {
  const binding = skinBindings.value.find(item => item.id === skinStationBindingId.value)
  return binding?.station.enabled
    ? binding.profiles.map(profile => ({ label: `${profile.name} · ${profile.uuid}`, value: profile.uuid }))
    : []
})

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

function openSkinStation(player: PlayerCharacter) {
  skinStationPlayer.value = player
  skinStationBindingId.value = player.skin_station_binding_id ?? null
  skinStationProfileUuid.value = player.skin_station_profile_uuid ?? null
  skinStationShow.value = true
}

async function saveSkinStation(clear: boolean) {
  if (!skinStationPlayer.value || savingSkinStation.value) return
  const path = `/users/me/players/${skinStationPlayer.value.id}/skin-station`
  savingSkinStation.value = true
  try {
    if (clear) {
      await http.delete(path)
    } else {
      await http.put(path, {
        binding_id: skinStationBindingId.value,
        profile_uuid: skinStationProfileUuid.value,
      })
    }
    skinStationShow.value = false
    await load()
  } catch (error) {
    const key = clear ? 'skinStationClearFailed' : 'skinStationSelectFailed'
    message.error(describeCharacterError(error, t(`foxfire.characters.skinStations.${key}`)))
  } finally {
    savingSkinStation.value = false
  }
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

onMounted(async () => {
  void load()
  try {
    skinBindings.value = (await http.get<SkinStationAccount>('/account/skin-stations')).bindings
  } catch {
    skinBindings.value = []
  }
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
        :can-choose-skin-station="skinBindings.length > 0"
        @rename="openRename(player)"
        @dress-up="openDressUp(player)"
        @choose-skin-station="openSkinStation(player)"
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

    <NModal
      v-model:show="skinStationShow"
      preset="card"
      :title="t('foxfire.characters.skinStations.chooseSkinStation')"
      :closable="!savingSkinStation"
      :mask-closable="!savingSkinStation"
      :close-on-esc="!savingSkinStation"
      style="width: min(460px, calc(100vw - 32px)); border-radius: var(--fx-radius-modal)"
    >
      <NFormItem :label="t('foxfire.characters.skinStations.skinStation')">
        <NSelect
          v-model:value="skinStationBindingId"
          :options="bindingOptions"
          :placeholder="t('foxfire.characters.skinStations.skinStationChoosePlaceholder')"
          :disabled="savingSkinStation"
          @update:value="skinStationProfileUuid = null"
        />
      </NFormItem>
      <NFormItem :label="t('foxfire.characters.skinStations.skinStationProfile')">
        <NSelect
          v-model:value="skinStationProfileUuid"
          :options="profileOptions"
          :placeholder="t('foxfire.characters.skinStations.skinStationProfilePlaceholder')"
          :disabled="savingSkinStation || !profileOptions.length"
        />
      </NFormItem>
      <template #footer>
        <NSpace justify="end">
          <NButton
            v-if="skinStationPlayer?.skin_station_binding_id"
            :disabled="savingSkinStation"
            @click="saveSkinStation(true)"
          >
            {{ t('foxfire.characters.skinStations.clearSkinStation') }}
          </NButton>
          <NButton
            type="primary"
            :disabled="savingSkinStation || !profileOptions.some(option => option.value === skinStationProfileUuid)"
            @click="saveSkinStation(false)"
          >
            {{ t('foxfire.characters.skinStations.useSkinStation') }}
          </NButton>
        </NSpace>
      </template>
    </NModal>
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
