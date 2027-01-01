<script setup lang="ts">
import { computed, nextTick, onMounted, ref, watch } from 'vue'
import PageHeader from '~/components/foxfire/shell/PageHeader.vue'
import TextureCard from '~/components/foxfire/texture/TextureCard.vue'
import UploadTextureModal from '~/components/foxfire/texture/UploadTextureModal.vue'
import { describeTextureError } from '~/components/foxfire/texture/textureError'
import { useTextureLookup } from '~/components/foxfire/texture/useTextureLookup'
import type {
  ClosetTexture,
  LibraryTexture,
  LibraryTextureList,
  TexturePagination,
} from '~/types/texture'

definePageMeta({ layout: 'public' })

/** 后端单页最多 100 条，这里只提供三档。 */
const PAGE_SIZES = [24, 48, 96]
const DEFAULT_PAGE_SIZE = 24

const { t } = useI18n()
const route = useRoute()
const router = useRouter()
const http = useHttp()
const { ensureLogin } = useRequireLogin()
const { remember } = useTextureLookup()

const items = ref<LibraryTexture[]>([])
const pagination = ref<TexturePagination | null>(null)
const loading = ref(true)
const loadError = ref('')
const listRef = ref<HTMLElement | null>(null)
const uploadVisible = ref(false)

function queryText(key: string): string {
  const raw = route.query[key]
  const value = Array.isArray(raw) ? raw[0] : raw
  return typeof value === 'string' ? value : ''
}

/** 类型原样透传，非法值交给后端返回 400，再由页面显示错误状态。 */
const typeFilter = computed(() => queryText('type'))
const keyword = computed(() => queryText('keyword'))

const page = computed(() => {
  const value = Number(queryText('page'))
  return Number.isInteger(value) && value >= 1 ? value : 1
})

const pageSize = computed(() => {
  const value = Number(queryText('size'))
  return PAGE_SIZES.includes(value) ? value : DEFAULT_PAGE_SIZE
})

const pageCount = computed(() => Math.max(1, pagination.value?.total_pages ?? 1))
const currentPage = computed(() => Math.min(page.value, pageCount.value))
const total = computed(() => pagination.value?.total ?? 0)

const typeOptions = computed(() => [
  { value: '', label: t('foxfire.library.list.filterAll') },
  { value: 'skin', label: t('foxfire.library.list.filterSkin') },
  { value: 'cape', label: t('foxfire.library.list.filterCape') },
])

const pageSizeOptions = PAGE_SIZES.map((size) => ({ label: String(size), value: size }))

const draftKeyword = ref(keyword.value)

useHead(() => ({
  title: `${t('foxfire.library.list.title')} · ${t('foxfire.shell.brand')}`,
  meta: [{ name: 'description', content: t('foxfire.library.list.lead') }],
}))

/** 只把非空参数写进 URL，空类型与空关键字不占位。 */
function nextQuery(changes: Record<string, string>) {
  const query: Record<string, string> = {}
  for (const [key, value] of Object.entries({ ...route.query, ...changes })) {
    if (typeof value === 'string' && value.length > 0) query[key] = value
  }
  return query
}

async function load() {
  loading.value = true
  loadError.value = ''
  try {
    const data = await http.get<LibraryTextureList>(
      '/skinlib',
      {
        type: typeFilter.value,
        keyword: keyword.value.trim(),
        page: page.value,
        size: pageSize.value,
      },
      { businessErrorStatuses: [400] },
    )
    items.value = data.list
    pagination.value = data.pagination
  } catch (error) {
    items.value = []
    pagination.value = null
    loadError.value = describeTextureError(error, t('foxfire.library.list.loadFailed'))
  } finally {
    loading.value = false
  }
}

async function scrollTop() {
  await nextTick()
  listRef.value?.scrollIntoView({ behavior: 'smooth', block: 'start' })
}

function selectType(value: string) {
  void router.push({
    query: nextQuery({ type: value, page: '1', size: String(pageSize.value) }),
  })
}

function submitSearch() {
  void router.push({
    query: nextQuery({
      keyword: draftKeyword.value.trim(),
      page: '1',
      size: String(pageSize.value),
    }),
  })
}

async function onPageChange(next: number) {
  await router.push({
    query: nextQuery({ page: String(next), size: String(pageSize.value) }),
  })
  await scrollTop()
}

async function onPageSizeChange(size: number) {
  await router.push({
    query: nextQuery({ page: '1', size: String(size) }),
  })
  await scrollTop()
}

function openTexture(texture: LibraryTexture | ClosetTexture) {
  const id = 'texture_id' in texture ? texture.texture_id : texture.id
  remember(texture)
  void router.push({ query: { ...route.query, texture: String(id) } })
}

function openUpload() {
  if (!ensureLogin()) return
  uploadVisible.value = true
}

async function onUploaded() {
  await load()
}

let active = false

onMounted(() => {
  active = true
  void load()
})

watch([typeFilter, keyword, page, pageSize], () => {
  if (active) void load()
})

watch(keyword, (value) => {
  draftKeyword.value = value
})
</script>

<template>
  <main class="fx-page fx-library">
    <PageHeader
      :title="t('foxfire.library.list.title')"
      :description="t('foxfire.library.list.lead')"
    >
      <template #actions>
        <NButton type="primary" @click="openUpload">
          {{ t('foxfire.library.list.upload') }}
        </NButton>
      </template>
    </PageHeader>

    <div ref="listRef" class="fx-library__toolbar">
      <div
        class="fx-library__filters"
        role="group"
        :aria-label="t('foxfire.library.list.filterLabel')"
      >
        <NButton
          v-for="option in typeOptions"
          :key="option.value"
          size="small"
          :type="typeFilter === option.value ? 'primary' : 'default'"
          :secondary="typeFilter === option.value"
          @click="selectType(option.value)"
        >
          {{ option.label }}
        </NButton>
      </div>

      <div class="fx-library__search">
        <NInput
          v-model:value="draftKeyword"
          clearable
          :placeholder="t('foxfire.library.list.searchPlaceholder')"
          :input-props="{ 'aria-label': t('foxfire.library.list.searchLabel') }"
          @keyup.enter="submitSearch"
          @clear="submitSearch"
        />
        <NButton type="primary" @click="submitSearch">{{ t('foxfire.common.search') }}</NButton>
      </div>
    </div>

    <p v-if="!loading && !loadError" class="fx-library__count fx-muted">
      {{ t('foxfire.library.list.resultCount', { total }) }}
    </p>

    <div v-if="loading" class="fx-grid fx-library__grid">
      <NSkeleton
        v-for="index in 8"
        :key="index"
        class="fx-library__skeleton"
        height="300px"
        :sharp="false"
      />
    </div>

    <div v-else-if="loadError" class="fx-library__state" role="alert">
      <p class="fx-library__state-text">{{ loadError }}</p>
      <NButton @click="load">{{ t('foxfire.common.retry') }}</NButton>
    </div>

    <NEmpty
      v-else-if="items.length === 0"
      class="fx-library__state"
      :description="t('foxfire.library.list.empty')"
    >
      <template #extra>
        <p class="fx-muted fx-library__empty-hint">{{ t('foxfire.library.list.emptyHint') }}</p>
      </template>
    </NEmpty>

    <template v-else>
      <div class="fx-grid fx-library__grid">
        <div v-for="item in items" :key="item.id" class="fx-library__item">
          <TextureCard :texture="item" @select="openTexture" />
          <p class="fx-library__item-meta">
            <span class="fx-muted fx-library__uploader">
              {{ t('foxfire.library.list.uploader') }}
              <span class="fx-mono">#{{ item.uploader_id }}</span>
            </span>
            <span class="fx-library__likes">
              <svg
                aria-hidden="true"
                fill="none"
                stroke="currentColor"
                stroke-linecap="square"
                stroke-width="1.75"
                viewBox="0 0 24 24"
              >
                <path d="M12 20s-7-4.35-7-9a4 4 0 0 1 7-2.65A4 4 0 0 1 19 11c0 4.65-7 9-7 9z" />
              </svg>
              <span
                class="fx-mono"
                :aria-label="t('foxfire.library.list.likes', { count: item.likes })"
              >{{ item.likes }}</span>
            </span>
          </p>
        </div>
      </div>

      <div class="fx-library__pager">
        <div class="fx-library__pager-nav" role="group" :aria-label="t('foxfire.library.list.pagerLabel')">
          <NPagination
            :page="currentPage"
            :page-count="pageCount"
            :page-slot="5"
            @update:page="onPageChange"
          />
        </div>
        <div class="fx-library__size" role="group" :aria-label="t('foxfire.library.list.perPage')">
          <span class="fx-muted">{{ t('foxfire.library.list.perPage') }}</span>
          <NSelect
            class="fx-library__size-select"
            :value="pageSize"
            :options="pageSizeOptions"
            @update:value="onPageSizeChange"
          />
        </div>
      </div>
    </template>

    <UploadTextureModal v-model:show="uploadVisible" @uploaded="onUploaded" />
  </main>
</template>

<style scoped>
.fx-library {
  padding-block: 40px 64px;
}

.fx-library__toolbar {
  display: flex;
  flex-wrap: wrap;
  gap: 12px 16px;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 8px;
  scroll-margin-top: 84px;
}

.fx-library__filters {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.fx-library__search {
  display: flex;
  flex: 1 1 320px;
  gap: 8px;
  max-width: 460px;
}

.fx-library__count {
  margin: 0 0 16px;
  font-size: 13px;
}

.fx-library__grid {
  gap: 20px 16px;
}

.fx-library__skeleton {
  border-radius: var(--fx-radius-card);
}

.fx-library__item {
  display: flex;
  flex-direction: column;
  min-width: 0;
}

.fx-library__item-meta {
  display: flex;
  gap: 10px;
  align-items: center;
  justify-content: space-between;
  margin: 8px 2px 0;
  font-size: 12px;
}

.fx-library__uploader {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.fx-library__likes {
  display: inline-flex;
  flex: none;
  gap: 4px;
  align-items: center;
  color: var(--fx-muted);
}

.fx-library__likes svg {
  width: 14px;
  height: 14px;
}

.fx-library__state {
  display: flex;
  flex-direction: column;
  gap: 12px;
  align-items: center;
  padding: 48px 24px;
  text-align: center;
  background: var(--fx-card);
  border: 1px solid var(--fx-line);
  border-radius: var(--fx-radius-card);
}

.fx-library__state-text {
  margin: 0;
  color: var(--fx-error);
  font-size: 14px;
}

.fx-library__empty-hint {
  margin: 0;
  font-size: 13px;
}

.fx-library__pager {
  display: flex;
  flex-wrap: wrap;
  gap: 16px;
  align-items: center;
  justify-content: space-between;
  margin-top: 28px;
}

.fx-library__size {
  display: flex;
  gap: 8px;
  align-items: center;
  font-size: 13px;
}

.fx-library__size-select {
  width: 88px;
}
</style>
