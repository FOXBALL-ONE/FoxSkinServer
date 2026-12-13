<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import type { ClosetTexture, ClosetTextureList, LibraryTexture, TextureType } from '~/types/texture'
import type { PlayerCharacter, PlayerTextureKind, PlayerTexturesResult } from '~/types/player'
import SkinViewer3D from '~/components/foxfire/viewer/SkinViewer3D.vue'
import TextureCard from '~/components/foxfire/texture/TextureCard.vue'
import TextureThumb from '~/components/foxfire/texture/TextureThumb.vue'
import { describeCharacterError } from './characterError'

const props = defineProps<{
  player: PlayerCharacter | null
}>()

const show = defineModel<boolean>('show', { default: false })

const emit = defineEmits<{
  updated: []
}>()

type ModelFilter = 'all' | 'steve' | 'alex'

/** 每页数量保持在后端 size 上限（100）以内，弹窗里一屏两行左右。 */
const PAGE_SIZE = 8

const TYPE_LABEL_KEYS: Record<TextureType, string> = {
  steve: 'foxfire.library.type.steve',
  alex: 'foxfire.library.type.alex',
  cape: 'foxfire.library.type.cape',
}

const { t } = useI18n()
const http = useHttp()
const message = useMessage()
const dialog = useDialog()

const kind = ref<PlayerTextureKind>('skin')
const model = ref<ModelFilter>('all')
const page = ref(1)
const items = ref<ClosetTexture[]>([])
const total = ref(0)
const loading = ref(false)
const errorMessage = ref('')
const selected = ref<ClosetTexture | null>(null)
const applying = ref(false)
const removing = ref(false)

let loadToken = 0

const busy = computed(() => applying.value || removing.value)
const isCape = computed(() => kind.value === 'cape')
const modalTitle = computed(() =>
  t('foxfire.characters.dress.title', { name: props.player?.name ?? '' }),
)
const visibleItems = computed(() => {
  if (model.value === 'all') return items.value
  return items.value.filter((item) => item.type === model.value)
})
const kindLabel = computed(() =>
  t(isCape.value ? 'foxfire.characters.dress.capeTab' : 'foxfire.characters.dress.skinTab'),
)
const previewSkin = computed(() => (kind.value === 'skin' ? selected.value : null))
const previewCape = computed(() => (kind.value === 'cape' ? selected.value : null))
const selectedName = computed(() => selected.value?.item_name?.trim() || selected.value?.name || '')
const selectedTypeLabel = computed(() =>
  selected.value ? t(TYPE_LABEL_KEYS[selected.value.type]) : '',
)
const currentBinding = computed(() => {
  const player = props.player
  if (!player) return ''
  const bound = isCape.value ? player.cape_texture_id > 0 : player.skin_texture_id > 0
  if (!bound) return t('foxfire.characters.card.unbound')
  const id = isCape.value ? player.cape_texture_id : player.skin_texture_id
  return `#${id}`
})
const canRemove = computed(() => {
  const player = props.player
  if (!player) return false
  return isCape.value ? player.cape_texture_id > 0 : player.skin_texture_id > 0
})

async function load() {
  if (!show.value) return
  const token = ++loadToken
  loading.value = true
  errorMessage.value = ''
  try {
    const data = await http.get<ClosetTextureList>('/users/me/closet', {
      type: isCape.value ? 'cape' : 'skin',
      page: page.value,
      size: PAGE_SIZE,
    })
    if (token !== loadToken) return
    items.value = data.list
    total.value = data.pagination.total
  } catch (error: unknown) {
    if (token !== loadToken) return
    items.value = []
    total.value = 0
    errorMessage.value = describeCharacterError(error, t('foxfire.characters.dress.loadFailed'))
  } finally {
    if (token === loadToken) loading.value = false
  }
}

function select(texture: LibraryTexture | ClosetTexture) {
  selected.value = texture as ClosetTexture
}

function resetForOpen() {
  kind.value = 'skin'
  model.value = 'all'
  page.value = 1
  selected.value = null
  void load()
}

async function apply() {
  const texture = selected.value
  const player = props.player
  if (!texture || !player || busy.value) return
  applying.value = true
  try {
    const payload = isCape.value
      ? { cape_texture_id: texture.texture_id }
      : { skin_texture_id: texture.texture_id }
    await http.put<PlayerTexturesResult>(`/users/me/players/${player.id}/textures`, payload, {
      businessErrorStatuses: [400],
    })
    message.success(
      t(
        isCape.value
          ? 'foxfire.characters.dress.capeApplied'
          : 'foxfire.characters.dress.skinApplied',
      ),
    )
    show.value = false
    emit('updated')
  } catch (error: unknown) {
    message.error(describeCharacterError(error, t('foxfire.characters.dress.applyFailed')))
  } finally {
    applying.value = false
  }
}

function confirmRemove() {
  const player = props.player
  if (!player) return
  dialog.warning({
    title: t(
      isCape.value
        ? 'foxfire.characters.dress.removeCapeTitle'
        : 'foxfire.characters.dress.removeSkinTitle',
    ),
    content: t(
      isCape.value
        ? 'foxfire.characters.dress.removeCapeContent'
        : 'foxfire.characters.dress.removeSkinContent',
      { name: player.name },
    ),
    positiveText: t('foxfire.characters.dress.removeConfirm'),
    negativeText: t('foxfire.common.cancel'),
    onPositiveClick: () => removeBinding(),
  })
}

async function removeBinding() {
  const player = props.player
  if (!player || removing.value) return
  removing.value = true
  try {
    const payload = isCape.value ? { cape_texture_id: 0 } : { skin_texture_id: -1 }
    await http.put<PlayerTexturesResult>(`/users/me/players/${player.id}/textures`, payload, {
      businessErrorStatuses: [400],
    })
    message.success(
      t(
        isCape.value
          ? 'foxfire.characters.dress.capeRemoved'
          : 'foxfire.characters.dress.skinRemoved',
      ),
    )
    show.value = false
    emit('updated')
  } catch (error: unknown) {
    message.error(describeCharacterError(error, t('foxfire.characters.dress.removeFailed')))
  } finally {
    removing.value = false
  }
}

async function goToCloset() {
  show.value = false
  await navigateTo('/closet')
}

watch(show, (value) => {
  if (value) resetForOpen()
  else {
    loadToken += 1
    loading.value = false
    selected.value = null
  }
})

watch(kind, () => {
  page.value = 1
  model.value = 'all'
  selected.value = null
  if (show.value) void load()
})

watch(model, (value) => {
  const current = selected.value
  if (current && value !== 'all' && current.type !== value) selected.value = null
})

watch(page, () => {
  if (show.value) void load()
})
</script>

<template>
  <NModal
    v-model:show="show"
    preset="card"
    :title="modalTitle"
    :closable="false"
    :bordered="false"
    :mask-closable="!busy"
    :close-on-esc="!busy"
    style="width: min(980px, calc(100vw - 32px)); border-radius: var(--fx-radius-modal)"
  >
    <template #header-extra>
      <NButton
        circle
        quaternary
        :disabled="busy"
        :aria-label="t('foxfire.common.close')"
        @click="show = false"
      >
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

    <div class="fx-dress">
      <div class="fx-dress__toolbar">
        <NRadioGroup v-model:value="kind" size="small" :disabled="busy">
          <NRadioButton value="skin">{{ t('foxfire.characters.dress.skinTab') }}</NRadioButton>
          <NRadioButton value="cape">{{ t('foxfire.characters.dress.capeTab') }}</NRadioButton>
        </NRadioGroup>
        <NRadioGroup v-if="!isCape" v-model:value="model" size="small" :disabled="busy">
          <NRadioButton value="all">{{ t('foxfire.characters.dress.filterAll') }}</NRadioButton>
          <NRadioButton value="steve">{{ t('foxfire.characters.dress.filterSteve') }}</NRadioButton>
          <NRadioButton value="alex">{{ t('foxfire.characters.dress.filterAlex') }}</NRadioButton>
        </NRadioGroup>
      </div>

      <div class="fx-dress__layout">
        <div class="fx-dress__picker">
          <div v-if="loading" class="fx-dress__grid">
            <NSkeleton v-for="index in 4" :key="index" height="180px" :sharp="false" />
          </div>

          <NEmpty v-else-if="errorMessage" :description="errorMessage">
            <template #extra>
              <NButton @click="load">{{ t('foxfire.common.retry') }}</NButton>
            </template>
          </NEmpty>

          <NEmpty
            v-else-if="items.length === 0"
            :description="t('foxfire.characters.dress.empty', { kind: kindLabel })"
          >
            <template #extra>
              <NButton @click="goToCloset">{{ t('foxfire.characters.dress.goToCloset') }}</NButton>
            </template>
          </NEmpty>

          <template v-else>
            <div class="fx-dress__grid">
              <TextureCard
                v-for="item in visibleItems"
                :key="item.texture_id"
                class="fx-dress__item"
                :class="{ 'is-selected': selected?.texture_id === item.texture_id }"
                :texture="item"
                :item-name="item.item_name"
                :aria-pressed="selected?.texture_id === item.texture_id"
                @select="select"
              />
            </div>

            <p v-if="visibleItems.length === 0" class="fx-dress__no-match fx-muted">
              {{ t('foxfire.characters.dress.noMatch') }}
            </p>

            <NPagination
              v-if="total > PAGE_SIZE"
              v-model:page="page"
              class="fx-dress__pagination"
              :page-size="PAGE_SIZE"
              :item-count="total"
            />
          </template>
        </div>

        <aside class="fx-dress__preview">
          <h3 class="fx-dress__preview-title">{{ t('foxfire.characters.dress.previewTitle') }}</h3>

          <div class="fx-dress__stage">
            <SkinViewer3D
              v-if="previewSkin"
              :skin-hash="previewSkin.hash"
              :model="previewSkin.type"
            />
            <div v-else-if="previewCape" class="fx-dress__cape-wrap">
              <TextureThumb :hash="previewCape.hash" type="cape" :padded="false" :scale="6" />
            </div>
            <div v-else class="fx-dress__preview-empty">
              {{ t('foxfire.characters.dress.previewEmpty') }}
            </div>
          </div>

          <div v-if="selected" class="fx-dress__selected">
            <p class="fx-dress__selected-name">{{ selectedName }}</p>
            <p class="fx-muted">
              <span class="fx-mono">#{{ selected.texture_id }}</span>
              <span aria-hidden="true"> · </span>
              <span>{{ selectedTypeLabel }}</span>
            </p>
          </div>

          <p class="fx-dress__current fx-muted">
            {{ t('foxfire.characters.dress.currentBinding', { value: currentBinding }) }}
          </p>

          <NButton
            size="small"
            type="error"
            ghost
            :loading="removing"
            :disabled="busy || !canRemove"
            @click="confirmRemove"
          >
            {{ t(isCape ? 'foxfire.characters.dress.removeCape' : 'foxfire.characters.dress.removeSkin') }}
          </NButton>
        </aside>
      </div>
    </div>

    <template #footer>
      <div class="fx-dress__actions">
        <NButton :disabled="busy" @click="show = false">{{ t('foxfire.common.cancel') }}</NButton>
        <NButton
          type="primary"
          :loading="applying"
          :disabled="busy || !selected"
          @click="apply"
        >
          {{ t('foxfire.characters.dress.apply') }}
        </NButton>
      </div>
    </template>
  </NModal>
</template>

<style scoped>
.fx-dress {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.fx-dress__toolbar {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  align-items: center;
  justify-content: space-between;
}

.fx-dress__layout {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 250px;
  gap: 16px;
  align-items: start;
}

.fx-dress__picker {
  display: flex;
  flex-direction: column;
  gap: 12px;
  min-width: 0;
}

.fx-dress__grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(132px, 1fr));
  gap: 10px;
}

.fx-dress__item.is-selected {
  border-color: var(--fx-primary);
  box-shadow: 0 0 0 2px var(--fx-primary-soft);
}

.fx-dress__no-match {
  margin: 0;
  padding: 16px;
  font-size: 12px;
  text-align: center;
  background: var(--fx-card-muted);
  border: 1px dashed var(--fx-line);
  border-radius: var(--fx-radius);
}

.fx-dress__pagination {
  justify-self: center;
}

.fx-dress__preview {
  display: flex;
  flex-direction: column;
  gap: 10px;
  padding: 12px;
  background: var(--fx-card-muted);
  border: 1px solid var(--fx-line);
  border-radius: var(--fx-radius-card);
}

.fx-dress__preview-title {
  margin: 0;
  font-size: 13px;
  font-weight: 600;
}

.fx-dress__stage {
  overflow: hidden;
  border-radius: var(--fx-radius);
}

.fx-dress__cape-wrap {
  width: 120px;
  margin: 0 auto;
}

.fx-dress__preview-empty {
  display: grid;
  min-height: 220px;
  padding: 16px;
  color: var(--fx-muted);
  font-size: 12px;
  text-align: center;
  background: var(--fx-card);
  place-items: center;
}

.fx-dress__selected {
  padding-top: 8px;
  border-top: 1px solid var(--fx-line);
}

.fx-dress__selected-name {
  margin: 0 0 2px;
  overflow-wrap: anywhere;
  font-size: 13px;
  font-weight: 600;
}

.fx-dress__selected p {
  margin: 0;
  font-size: 12px;
}

.fx-dress__current {
  margin: 0;
  font-size: 12px;
}

.fx-dress__actions {
  display: flex;
  gap: 10px;
  justify-content: flex-end;
}

@media (max-width: 760px) {
  .fx-dress__layout {
    grid-template-columns: minmax(0, 1fr);
  }

  .fx-dress__preview {
    order: -1;
  }
}
</style>
