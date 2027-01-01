<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref, watch } from 'vue'
import type { TextureType } from '~/types/texture'
import { drawCapeThumb, drawSkinFront, loadSkinImage } from './skinThumb'

const props = withDefaults(
  defineProps<{
    hash: string
    type: TextureType
    /** 一个贴图像素画成多少个画布像素。 */
    scale?: number
    /** 披风是否放进 16×32 的画布，和皮肤缩略图同尺寸。 */
    padded?: boolean
  }>(),
  { scale: 2, padded: true },
)

const { texture: textureUrl } = useAssetUrl()
const canvasRef = ref<HTMLCanvasElement | null>(null)
const status = ref<'loading' | 'ready' | 'error'>('loading')
let loadToken = 0

async function render() {
  const token = ++loadToken
  const canvas = canvasRef.value
  if (!canvas) return
  if (!props.hash) {
    status.value = 'error'
    return
  }
  status.value = 'loading'
  try {
    const loaded = await loadSkinImage(textureUrl(props.hash))
    if (token !== loadToken) return
    if (props.type === 'cape') drawCapeThumb(loaded.image, canvas, props.scale, props.padded)
    else drawSkinFront(loaded.image, canvas, props.scale)
    status.value = 'ready'
  } catch {
    if (token === loadToken) status.value = 'error'
  }
}

onMounted(render)
watch(() => [props.hash, props.type, props.scale, props.padded], render)
onBeforeUnmount(() => {
  loadToken += 1
})
</script>

<template>
  <div class="fx-texture-thumb" :class="{ 'is-cape': !padded }">
    <canvas ref="canvasRef" class="fx-texture-thumb__canvas" aria-hidden="true" />
    <NSkeleton
      v-if="status === 'loading'"
      class="fx-texture-thumb__skeleton"
      height="100%"
      :sharp="true"
    />
    <span v-else-if="status === 'error'" class="fx-texture-thumb__error" aria-hidden="true">
      <svg fill="none" stroke="currentColor" stroke-linecap="square" stroke-width="1.75" viewBox="0 0 24 24">
        <path d="M4 5h16v14H4zM4 15l4-4 3 3 5-5 4 4" />
        <circle cx="9" cy="9" r="1.5" />
      </svg>
    </span>
  </div>
</template>

<style scoped>
.fx-texture-thumb {
  position: relative;
  width: 100%;
  aspect-ratio: 1 / 2;
  overflow: hidden;
  background: var(--fx-card-muted);
  border-radius: var(--fx-radius);
}

.fx-texture-thumb.is-cape {
  aspect-ratio: 10 / 16;
}

.fx-texture-thumb__canvas {
  display: block;
  width: 100%;
  height: 100%;
  image-rendering: pixelated;
}

.fx-texture-thumb__skeleton {
  position: absolute;
  inset: 0;
  width: 100%;
}

.fx-texture-thumb__error {
  position: absolute;
  inset: 0;
  display: grid;
  color: var(--fx-muted);
  place-items: center;
}

.fx-texture-thumb__error svg {
  width: 42%;
  height: 42%;
}
</style>
