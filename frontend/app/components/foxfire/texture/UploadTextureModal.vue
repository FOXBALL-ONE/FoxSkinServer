<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import type { FormInst, FormRules, UploadFileInfo } from 'naive-ui'
import type {
  ClosetAddResult,
  LibraryTexture,
  TextureType,
  UploadedTexture,
} from '~/types/texture'
import { describeTextureError } from './textureError'

const show = defineModel<boolean>('show', { default: false })

const emit = defineEmits<{
  uploaded: [texture: LibraryTexture]
}>()

/** textures.name 列的长度上限，与后端 TextureService 保持一致。 */
const NAME_MAX_LENGTH = 50

const { t } = useI18n()
const http = useHttp()
const message = useMessage()
const { ensureLogin } = useRequireLogin()

const formRef = ref<FormInst | null>(null)
const fileList = ref<UploadFileInfo[]>([])
const form = ref<{ name: string; type: TextureType; isPublic: boolean }>({
  name: '',
  type: 'steve',
  isPublic: false,
})
const submitting = ref(false)

const rules = computed<FormRules>(() => ({
  name: [
    {
      required: true,
      message: t('foxfire.library.upload.nameRequired'),
      trigger: ['blur', 'input'],
    },
    {
      max: NAME_MAX_LENGTH,
      message: t('foxfire.library.upload.nameTooLong', { max: NAME_MAX_LENGTH }),
      trigger: ['blur', 'input'],
    },
  ],
}))

const typeOptions = computed(() => [
  { label: t('foxfire.library.type.steve'), value: 'steve' },
  { label: t('foxfire.library.type.alex'), value: 'alex' },
  { label: t('foxfire.library.type.cape'), value: 'cape' },
])

const selectedFile = computed(() => fileList.value[0]?.file ?? null)

function onUpdateFileList(files: UploadFileInfo[]) {
  fileList.value = files.slice(-1)
}

function resetForm() {
  fileList.value = []
  form.value = { name: '', type: 'steve', isPublic: false }
  submitting.value = false
}

function onShow() {
  resetForm()
  if (!ensureLogin()) show.value = false
}

/** 只读取 PNG 签名和 IHDR 宽高，和后端校验保持一致。 */
function readPngHeader(file: File): Promise<{ width: number; height: number } | null> {
  return new Promise((resolve) => {
    const reader = new FileReader()
    reader.addEventListener('load', () => {
      const buffer = reader.result
      if (!(buffer instanceof ArrayBuffer) || buffer.byteLength < 24) {
        resolve(null)
        return
      }
      const signature = [0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]
      const bytes = new Uint8Array(buffer)
      if (!signature.every((byte, index) => bytes[index] === byte)) {
        resolve(null)
        return
      }
      const view = new DataView(buffer)
      resolve({ width: view.getUint32(16), height: view.getUint32(20) })
    })
    reader.addEventListener('error', () => resolve(null))
    reader.readAsArrayBuffer(file.slice(0, 24))
  })
}

async function submit() {
  if (submitting.value) return
  try {
    await formRef.value?.validate()
  } catch {
    return
  }

  const file = selectedFile.value
  if (!file) {
    message.warning(t('foxfire.library.upload.fileRequired'))
    return
  }
  const header = await readPngHeader(file)
  if (!header) {
    message.warning(t('foxfire.library.upload.invalidPng'))
    return
  }
  const size = `${header.width}x${header.height}`
  const isCape = form.value.type === 'cape'
  const validSize = isCape
    ? header.width === 64 && header.height === 32
    : (header.width === 64 && header.height === 64) || (header.width === 64 && header.height === 32)
  if (!validSize) {
    message.warning(
      isCape
        ? t('foxfire.library.upload.invalidCapeSize', { size })
        : t('foxfire.library.upload.invalidSize', { size }),
    )
    return
  }

  submitting.value = true
  try {
    const body = new FormData()
    body.append('file', file)
    body.append('name', form.value.name.trim())
    body.append('type', form.value.type)
    body.append('public', String(form.value.isPublic))
    const uploaded = await http.post<UploadedTexture, FormData>('/skinlib', body, {
      businessErrorStatuses: [400],
    })

    let closetFailed = false
    try {
      await http.post<ClosetAddResult, { texture_id: number }>('/users/me/closet', {
        texture_id: uploaded.id,
      })
    } catch {
      closetFailed = true
    }

    if (closetFailed) message.warning(t('foxfire.library.upload.closetAddFailed'))
    else message.success(t('foxfire.library.upload.success'))
    emit('uploaded', { ...uploaded, likes: 0 })
    show.value = false
  } catch (error: unknown) {
    message.error(describeTextureError(error, t('foxfire.library.upload.uploadFailed')))
  } finally {
    submitting.value = false
  }
}

onMounted(() => {
  if (show.value) onShow()
})

watch(show, (value) => {
  if (value) onShow()
})
</script>

<template>
  <NModal
    v-model:show="show"
    preset="card"
    :title="t('foxfire.library.upload.title')"
    :closable="false"
    :bordered="false"
    :mask-closable="!submitting"
    :close-on-esc="!submitting"
    style="width: min(520px, calc(100vw - 32px)); border-radius: var(--fx-radius-modal)"
  >
    <template #header-extra>
      <NButton
        circle
        quaternary
        :disabled="submitting"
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

    <NForm ref="formRef" :model="form" :rules="rules" label-placement="top">
      <NFormItem :label="t('foxfire.library.upload.file')" :show-feedback="false">
        <NUpload
          :file-list="fileList"
          accept="image/png"
          :default-upload="false"
          @update:file-list="onUpdateFileList"
        >
          <NButton :disabled="submitting">{{ t('foxfire.library.upload.chooseFile') }}</NButton>
        </NUpload>
      </NFormItem>
      <p class="fx-upload__hint fx-muted">{{ t('foxfire.library.upload.fileHint') }}</p>

      <NFormItem :label="t('foxfire.library.upload.name')" path="name">
        <NInput
          v-model:value="form.name"
          :maxlength="NAME_MAX_LENGTH"
          show-count
          :placeholder="t('foxfire.library.upload.namePlaceholder')"
          :disabled="submitting"
        />
      </NFormItem>

      <NFormItem :label="t('foxfire.library.upload.type')" path="type">
        <NSelect
          v-model:value="form.type"
          :options="typeOptions"
          :disabled="submitting"
        />
      </NFormItem>

      <NFormItem :show-feedback="false">
        <div class="fx-upload__public">
          <NSwitch v-model:value="form.isPublic" :disabled="submitting" />
          <span>{{ t('foxfire.library.upload.public') }}</span>
        </div>
      </NFormItem>
      <p class="fx-upload__hint fx-muted">{{ t('foxfire.library.upload.publicHint') }}</p>
    </NForm>

    <template #footer>
      <div class="fx-upload__actions">
        <NButton :disabled="submitting" @click="show = false">
          {{ t('foxfire.common.cancel') }}
        </NButton>
        <NButton type="primary" :loading="submitting" @click="submit">
          {{ t('foxfire.library.upload.submit') }}
        </NButton>
      </div>
    </template>
  </NModal>
</template>

<style scoped>
.fx-upload__hint {
  margin: -8px 0 16px;
  font-size: 12px;
  line-height: 1.6;
}

.fx-upload__public {
  display: flex;
  gap: 10px;
  align-items: center;
  font-size: 14px;
}

.fx-upload__actions {
  display: flex;
  gap: 10px;
  justify-content: flex-end;
}
</style>
