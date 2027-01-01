<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import dayjs from 'dayjs'
import type { ClosetAddResult, ResolvedTexture, TextureType } from '~/types/texture'
import { useModalQuery } from '~/composables/useModalQuery'
import SkinViewer3D from '~/components/foxfire/viewer/SkinViewer3D.vue'
import TextureThumb from './TextureThumb.vue'
import { describeTextureError } from './textureError'
import { TextureNotFoundError, useTextureLookup } from './useTextureLookup'

type DetailStatus = 'idle' | 'loading' | 'ready' | 'not-found' | 'error'

const TYPE_LABEL_KEYS: Record<TextureType, string> = {
  steve: 'foxfire.library.type.steve',
  alex: 'foxfire.library.type.alex',
  cape: 'foxfire.library.type.cape',
}

const { t } = useI18n()
const http = useHttp()
const message = useMessage()
const { ensureLogin } = useRequireLogin()
const lookup = useTextureLookup()
const { value: textureQuery, close: closeTextureQuery } = useModalQuery('texture')

const status = ref<DetailStatus>('idle')
const resolved = ref<ResolvedTexture | null>(null)
const errorMessage = ref('')
const collecting = ref(false)
let loadToken = 0

const textureId = computed(() => {
  const raw = textureQuery.value
  if (raw === null) return null
  const id = Number(raw)
  return Number.isSafeInteger(id) && id > 0 ? id : null
})
const isOpen = computed(() => textureId.value !== null)

const displayName = computed(() => resolved.value?.item_name?.trim() || resolved.value?.name || '')
const typeLabel = computed(() =>
  resolved.value ? t(TYPE_LABEL_KEYS[resolved.value.type]) : '',
)
const uploadedAt = computed(() =>
  resolved.value ? dayjs(resolved.value.upload_at).format('YYYY-MM-DD HH:mm') : '',
)
const fileSize = computed(() => (resolved.value ? formatBytes(resolved.value.size) : ''))

function formatBytes(size: number): string {
  if (!Number.isFinite(size) || size < 0) return '—'
  if (size < 1024) return `${size} B`
  return `${(size / 1024).toFixed(1)} KB`
}

async function load() {
  const id = textureId.value
  if (id === null) return
  const token = ++loadToken
  status.value = 'loading'
  resolved.value = null
  errorMessage.value = ''
  try {
    const texture = await lookup.resolve(id)
    if (token !== loadToken) return
    resolved.value = texture
    status.value = 'ready'
  } catch (error) {
    if (token !== loadToken) return
    if (error instanceof TextureNotFoundError) {
      status.value = 'not-found'
      return
    }
    status.value = 'error'
    errorMessage.value = describeTextureError(error, t('foxfire.library.detail.loadFailed'))
  }
}

/** 关闭时只取消进行中的加载，保留内容让弹窗带着原样淡出。 */
function cancelLoad() {
  loadToken += 1
}

function close() {
  cancelLoad()
  void closeTextureQuery()
}

function onUpdateShow(value: boolean) {
  if (!value) close()
}

async function collect() {
  const texture = resolved.value
  if (!texture || collecting.value) return
  if (!ensureLogin()) return
  collecting.value = true
  try {
    const entry = await http.post<ClosetAddResult, { texture_id: number }>(
      '/users/me/closet',
      { texture_id: texture.id },
    )
    message.success(t('foxfire.library.detail.collectSuccess'))
    lookup.rememberCloset(texture, entry.item_name)
    resolved.value = { ...texture, item_name: entry.item_name, source: 'closet' }
  } catch (error: unknown) {
    message.error(describeTextureError(error, t('foxfire.library.detail.collectFailed')))
  } finally {
    collecting.value = false
  }
}

onMounted(() => {
  if (textureId.value !== null) void load()
})

watch(textureId, (id) => {
  if (id !== null) void load()
})
</script>

<template>
  <NModal
    :show="isOpen"
    preset="card"
    :title="t('foxfire.library.detail.title')"
    :closable="false"
    :bordered="false"
    style="width: min(880px, calc(100vw - 32px)); border-radius: var(--fx-radius-modal)"
    @update:show="onUpdateShow"
  >
    <template #header-extra>
      <NButton circle quaternary :aria-label="t('foxfire.common.close')" @click="close">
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

    <div class="fx-texture-detail">
      <div v-if="status === 'loading'" class="fx-texture-detail__layout">
        <NSkeleton class="fx-texture-detail__stage-skeleton" height="320px" :sharp="false" />
        <div class="fx-texture-detail__side">
          <NSkeleton text :repeat="2" />
          <NSkeleton text :repeat="4" />
        </div>
      </div>

      <div v-else-if="status === 'not-found'" class="fx-texture-detail__state">
        <NEmpty :description="t('foxfire.library.detail.notFound')">
          <template #extra>
            <NButton @click="close">{{ t('foxfire.common.close') }}</NButton>
          </template>
        </NEmpty>
      </div>

      <div v-else-if="status === 'error'" class="fx-texture-detail__state">
        <NEmpty :description="errorMessage">
          <template #extra>
            <NButton type="primary" @click="load">{{ t('foxfire.common.retry') }}</NButton>
          </template>
        </NEmpty>
      </div>

      <div v-else-if="resolved" class="fx-texture-detail__layout">
        <div class="fx-texture-detail__stage">
          <SkinViewer3D
            v-if="resolved.type !== 'cape'"
            :skin-hash="resolved.hash"
            :model="resolved.type"
          />
          <TextureThumb
            v-else
            class="fx-texture-detail__cape"
            :hash="resolved.hash"
            type="cape"
            :padded="false"
            :scale="8"
          />
        </div>

        <div class="fx-texture-detail__side">
          <div class="fx-texture-detail__heading">
            <h2 class="fx-texture-detail__name">{{ displayName }}</h2>
            <span class="fx-texture-detail__type">{{ typeLabel }}</span>
          </div>

          <dl class="fx-texture-detail__meta">
            <div>
              <dt>{{ t('foxfire.library.detail.metaType') }}</dt>
              <dd>{{ typeLabel }}</dd>
            </div>
            <div>
              <dt>{{ t('foxfire.library.detail.metaSize') }}</dt>
              <dd class="fx-mono">{{ fileSize }}</dd>
            </div>
            <div>
              <dt>{{ t('foxfire.library.detail.metaUploader') }}</dt>
              <dd class="fx-mono">#{{ resolved.uploader_id }}</dd>
            </div>
            <div>
              <dt>{{ t('foxfire.library.detail.metaUploadAt') }}</dt>
              <dd class="fx-mono">{{ uploadedAt }}</dd>
            </div>
            <div>
              <dt>{{ t('foxfire.library.detail.metaLikes') }}</dt>
              <dd class="fx-mono">{{ resolved.likes }}</dd>
            </div>
          </dl>

          <NButton
            v-if="resolved.source === 'library'"
            type="primary"
            :loading="collecting"
            @click="collect"
          >
            {{ t('foxfire.library.detail.collect') }}
          </NButton>
          <p v-else class="fx-texture-detail__closet fx-muted">
            {{ t('foxfire.library.detail.inCloset') }}
          </p>
        </div>
      </div>
    </div>
  </NModal>
</template>

<style scoped>
.fx-texture-detail__layout {
  display: grid;
  grid-template-columns: minmax(0, 1.1fr) minmax(0, 0.9fr);
  gap: 24px;
  align-items: start;
}

.fx-texture-detail__stage {
  min-width: 0;
}

.fx-texture-detail__stage-skeleton {
  width: 100%;
}

.fx-texture-detail .fx-texture-detail__cape {
  width: min(100%, 280px);
  margin-inline: auto;
}

.fx-texture-detail__side {
  display: flex;
  flex-direction: column;
  gap: 16px;
  min-width: 0;
}

.fx-texture-detail__heading {
  display: flex;
  flex-wrap: wrap;
  gap: 8px 12px;
  align-items: center;
}

.fx-texture-detail__name {
  margin: 0;
  overflow-wrap: anywhere;
  color: var(--fx-text);
  font-size: 22px;
  font-weight: 700;
  line-height: 1.3;
}

.fx-texture-detail__type {
  padding: 2px 8px;
  color: var(--fx-primary);
  background: var(--fx-primary-soft);
  border-radius: 999px;
  font-size: 12px;
}

.fx-texture-detail__meta {
  display: flex;
  flex-direction: column;
  margin: 0;
  border-top: 1px solid var(--fx-line);
}

.fx-texture-detail__meta > div {
  display: flex;
  gap: 16px;
  justify-content: space-between;
  padding: 9px 0;
  border-bottom: 1px solid var(--fx-line);
}

.fx-texture-detail__meta dt {
  color: var(--fx-muted);
  font-size: 13px;
}

.fx-texture-detail__meta dd {
  margin: 0;
  color: var(--fx-text);
  font-size: 13px;
  text-align: right;
}

.fx-texture-detail__closet {
  margin: 0;
  font-size: 13px;
}

.fx-texture-detail__state {
  display: grid;
  min-height: 260px;
  place-items: center;
}

@media (max-width: 720px) {
  .fx-texture-detail__layout {
    grid-template-columns: minmax(0, 1fr);
  }

  .fx-texture-detail__stage-skeleton {
    height: 280px !important;
  }

  .fx-texture-detail__name {
    font-size: 19px;
  }
}
</style>
