<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import {
  NButton,
  NEmpty,
  NInput,
  NPagination,
  NRadioButton,
  NRadioGroup,
  NSkeleton,
} from 'naive-ui'
import PageHeader from '~/components/foxfire/shell/PageHeader.vue'
import UploadTextureModal from '~/components/foxfire/texture/UploadTextureModal.vue'
import ClosetEntryCard from '~/components/foxfire/closet/ClosetEntryCard.vue'
import RenameClosetModal from '~/components/foxfire/closet/RenameClosetModal.vue'
import { describeTextureError } from '~/components/foxfire/texture/textureError'
import { useTextureLookup } from '~/components/foxfire/texture/useTextureLookup'
import type { ClosetTexture, ClosetTextureList } from '~/types/texture'

definePageMeta({ layout: 'console', auth: 'required' })

const PAGE_SIZE = 24
const KEYWORD_DEBOUNCE_MS = 300

const { t } = useI18n()
const route = useRoute()
const router = useRouter()
const http = useHttp()
const message = useMessage()
const dialog = useDialog()
const { remember } = useTextureLookup()

const entries = ref<ClosetTexture[]>([])
const total = ref(0)
const pageSize = ref(PAGE_SIZE)
const loading = ref(true)
const loadError = ref('')
const showUpload = ref(false)
const showRename = ref(false)
const renamingEntry = ref<ClosetTexture | null>(null)
let loadToken = 0
let keywordTimer: ReturnType<typeof setTimeout> | null = null

function readQuery(key: string): string {
  const raw = route.query[key]
  const value = Array.isArray(raw) ? raw[0] : raw
  return typeof value === 'string' ? value : ''
}

const page = computed(() => {
  const value = Number(readQuery('page'))
  return Number.isSafeInteger(value) && value > 0 ? value : 1
})

const typeFilter = computed(() => {
  const value = readQuery('type')
  return value === 'skin' || value === 'cape' ? value : ''
})

const keyword = computed(() => readQuery('keyword').trim())
const keywordDraft = ref(keyword.value)
const totalPages = computed(() => Math.max(1, Math.ceil(total.value / pageSize.value)))

useHead(() => ({
  title: `${t('foxfire.closet.title')} · ${t('foxfire.shell.brand')}`,
}))

/** 只把有值的条件写进 URL，页码为 1 时省略，链接保持干净可分享。 */
async function updateQuery(patch: Record<string, string | null>, replace = false) {
  const next: Record<string, string> = {}
  for (const [key, value] of Object.entries({ ...route.query, ...patch })) {
    const text = Array.isArray(value) ? value[0] : value
    if (typeof text !== 'string' || !text) continue
    if (key === 'page' && text === '1') continue
    next[key] = text
  }
  const target = { path: route.path, query: next }
  await (replace ? router.replace(target) : router.push(target))
}

async function load() {
  const token = ++loadToken
  loading.value = true
  loadError.value = ''
  try {
    const params: Record<string, number | string> = { page: page.value, size: PAGE_SIZE }
    if (typeFilter.value) params.type = typeFilter.value
    if (keyword.value) params.keyword = keyword.value
    const data = await http.get<ClosetTextureList>('/users/me/closet', params)
    if (token !== loadToken) return
    entries.value = data.list
    total.value = data.pagination.total
    pageSize.value = data.pagination.size
    if (total.value > 0 && page.value > totalPages.value) {
      await updateQuery({ page: String(totalPages.value) }, true)
    }
  } catch (error: unknown) {
    if (token !== loadToken) return
    loadError.value = describeTextureError(error, t('foxfire.closet.loadFailed'))
  } finally {
    if (token === loadToken) loading.value = false
  }
}

function onKeywordInput(value: string) {
  if (keywordTimer) clearTimeout(keywordTimer)
  keywordTimer = setTimeout(() => {
    const next = value.trim()
    if (next === keyword.value) return
    void updateQuery({ keyword: next || null, page: null })
  }, KEYWORD_DEBOUNCE_MS)
}

function onTypeChange(value: string | number) {
  void updateQuery({ type: value ? String(value) : null, page: null })
}

function onPageChange(value: number) {
  void updateQuery({ page: value === 1 ? null : String(value) })
}

/** 详情弹窗由全局宿主读取 ?texture=<id>，这里只需先缓存条目再写 query。 */
function openTexture(entry: ClosetTexture) {
  remember(entry)
  void router.push({ query: { ...route.query, texture: String(entry.texture_id) } })
}

function openRename(entry: ClosetTexture) {
  renamingEntry.value = entry
  showRename.value = true
}

function onRenamed() {
  showRename.value = false
  void load()
}

function confirmRemove(entry: ClosetTexture) {
  const name = entry.item_name?.trim() || entry.name
  dialog.warning({
    title: t('foxfire.closet.remove.title'),
    content: t('foxfire.closet.remove.content', { name }),
    positiveText: t('foxfire.closet.remove.confirm'),
    negativeText: t('foxfire.common.cancel'),
    onPositiveClick: async () => {
      try {
        await http.delete(`/users/me/closet/${entry.texture_id}`)
        message.success(t('foxfire.closet.remove.success'))
        await load()
      } catch (error: unknown) {
        message.error(describeTextureError(error, t('foxfire.closet.remove.failed')))
      }
    },
  })
}

function onUploaded() {
  void load()
}

watch(keyword, (value) => {
  keywordDraft.value = value
})

watch([page, typeFilter, keyword], () => {
  void load()
})

onMounted(() => {
  void load()
})

onBeforeUnmount(() => {
  if (keywordTimer) clearTimeout(keywordTimer)
})
</script>

<template>
  <div class="fx-closet">
    <PageHeader :title="t('foxfire.closet.title')" :description="t('foxfire.closet.description')">
      <template #actions>
        <NButton type="primary" @click="showUpload = true">
          {{ t('foxfire.closet.upload') }}
        </NButton>
      </template>
    </PageHeader>

    <div class="fx-closet__toolbar">
      <NRadioGroup
        :value="typeFilter"
        :aria-label="t('foxfire.closet.filter.label')"
        @update:value="onTypeChange"
      >
        <NRadioButton value="">{{ t('foxfire.closet.filter.all') }}</NRadioButton>
        <NRadioButton value="skin">{{ t('foxfire.closet.filter.skin') }}</NRadioButton>
        <NRadioButton value="cape">{{ t('foxfire.closet.filter.cape') }}</NRadioButton>
      </NRadioGroup>

      <NInput
        v-model:value="keywordDraft"
        class="fx-closet__search"
        clearable
        :placeholder="t('foxfire.closet.search.placeholder')"
        :input-props="{ 'aria-label': t('foxfire.closet.search.label') }"
        @update:value="onKeywordInput"
      >
        <template #prefix>
          <svg
            aria-hidden="true"
            fill="none"
            stroke="currentColor"
            stroke-linecap="square"
            stroke-width="1.75"
            viewBox="0 0 24 24"
          >
            <path d="M10 4a6 6 0 1 0 0 12 6 6 0 0 0 0-12zM14.5 14.5 20 20" />
          </svg>
        </template>
      </NInput>
    </div>

    <p v-if="!loading && !loadError && total > 0" class="fx-closet__summary">
      {{ t('foxfire.closet.summary', { total }) }}
    </p>

    <div v-if="loading" class="fx-grid fx-closet__skeletons">
      <NSkeleton v-for="index in 6" :key="index" height="288px" :sharp="false" />
    </div>

    <div v-else-if="loadError" class="fx-closet__state">
      <NEmpty :description="loadError">
        <template #extra>
          <NButton @click="load">{{ t('foxfire.common.retry') }}</NButton>
        </template>
      </NEmpty>
    </div>

    <div v-else-if="entries.length === 0" class="fx-closet__state">
      <NEmpty :description="t('foxfire.closet.empty')">
        <template #extra>
          <div class="fx-closet__empty-actions">
            <NButton type="primary" @click="showUpload = true">
              {{ t('foxfire.closet.upload') }}
            </NButton>
            <NuxtLink class="fx-closet__library-link" to="/skinlib">
              {{ t('foxfire.closet.goLibrary') }}
            </NuxtLink>
          </div>
        </template>
      </NEmpty>
      <p class="fx-closet__empty-hint fx-muted">{{ t('foxfire.closet.emptyHint') }}</p>
    </div>

    <div v-else class="fx-grid">
      <ClosetEntryCard
        v-for="entry in entries"
        :key="entry.texture_id"
        :entry="entry"
        @select="openTexture"
        @rename="openRename"
        @remove="confirmRemove"
      />
    </div>

    <div v-if="total > 0" class="fx-closet__pagination">
      <NPagination
        :page="page"
        :page-size="pageSize"
        :item-count="total"
        :aria-label="t('foxfire.closet.pageLabel')"
        @update:page="onPageChange"
      />
    </div>

    <UploadTextureModal v-model:show="showUpload" @uploaded="onUploaded" />
    <RenameClosetModal
      v-model:show="showRename"
      :entry="renamingEntry"
      @renamed="onRenamed"
    />
  </div>
</template>

<style scoped>
.fx-closet {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.fx-closet__toolbar {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  align-items: center;
  justify-content: space-between;
}

.fx-closet__search {
  width: min(320px, 100%);
}

.fx-closet__summary {
  margin: 0;
  color: var(--fx-muted);
  font-size: 13px;
}

.fx-closet__skeletons {
  align-items: start;
}

.fx-closet__state {
  display: grid;
  gap: 8px;
  min-height: 320px;
  padding: 32px 16px;
  place-items: center;
  background: var(--fx-card);
  border: 1px solid var(--fx-line);
  border-radius: var(--fx-radius-card);
}

.fx-closet__empty-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  align-items: center;
  justify-content: center;
}

.fx-closet__library-link {
  padding: 0 4px;
  color: var(--fx-primary);
  font-size: 14px;
  text-decoration: none;
}

.fx-closet__library-link:hover {
  text-decoration: underline;
}

.fx-closet__empty-hint {
  margin: 0;
  font-size: 13px;
}

.fx-closet__pagination {
  display: flex;
  justify-content: center;
  padding-top: 8px;
}
</style>
