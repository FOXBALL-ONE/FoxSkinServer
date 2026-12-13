<script setup lang="ts">
import { nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import type * as THREE from 'three'
import type { TextureType } from '~/types/texture'
import {
  detectSlimModel,
  drawSkinFrontFromCanvas,
  loadSkinImage,
  prepareSkinCanvas,
} from '~/components/foxfire/texture/skinThumb'

type ThreeModule = typeof import('three')
type OrbitControlsModule = typeof import('three/addons/controls/OrbitControls.js')

interface BoxSpec {
  x: number
  y: number
  z?: number
  w: number
  h: number
  d: number
  u: number
  v: number
  /** 覆盖层向外放大的量；只放大几何体，UV 仍按基础尺寸取。 */
  inflate?: number
}

interface FaceSpec {
  width: number
  height: number
  region: { x: number; y: number; width: number; height: number }
  position: [number, number, number]
  rotation: [number, number, number]
  flipV: boolean
}

/** 一个皮肤像素对应的世界单位；角色总高 32 像素，即 2 个单位。 */
const MODEL_SCALE = 1 / 16
const TEXTURE_SIZE = 64

const props = withDefaults(
  defineProps<{
    skinHash: string | null
    capeHash?: string | null
    model?: TextureType | null
  }>(),
  { capeHash: null, model: null },
)

const { t } = useI18n()
const { texture: textureUrl } = useAssetUrl()

const stageRef = ref<HTMLDivElement | null>(null)
const fallbackRef = ref<HTMLCanvasElement | null>(null)
const status = ref<'idle' | 'loading' | 'ready' | 'error'>(props.skinHash ? 'loading' : 'idle')
const webglAvailable = ref(true)

let three: ThreeModule | null = null
let renderer: THREE.WebGLRenderer | null = null
let scene: THREE.Scene | null = null
let camera: THREE.PerspectiveCamera | null = null
let controls: InstanceType<OrbitControlsModule['OrbitControls']> | null = null
let modelGroup: THREE.Group | null = null
let modelTexture: THREE.Texture | null = null
let capeTexture: THREE.Texture | null = null
const modelMaterials: THREE.Material[] = []
const modelGeometries: THREE.BufferGeometry[] = []

let animationFrame = 0
let loopRunning = false
let disposed = false
let loadToken = 0
let lastInteraction = 0
let reducedMotion = false
let resizeObserver: ResizeObserver | null = null

function boxSpecs(slim: boolean): BoxSpec[] {
  const armWidth = slim ? 3 : 4
  const armOffset = slim ? 5.5 : 6
  return [
    { x: 0, y: 28, w: 8, h: 8, d: 8, u: 0, v: 0 },
    { x: 0, y: 18, w: 8, h: 12, d: 4, u: 16, v: 16 },
    { x: -armOffset, y: 18, w: armWidth, h: 12, d: 4, u: 40, v: 16 },
    { x: armOffset, y: 18, w: armWidth, h: 12, d: 4, u: 32, v: 48 },
    { x: -2, y: 6, w: 4, h: 12, d: 4, u: 0, v: 16 },
    { x: 2, y: 6, w: 4, h: 12, d: 4, u: 16, v: 48 },
    { x: 0, y: 28, w: 8, h: 8, d: 8, u: 32, v: 0, inflate: 0.5 },
    { x: 0, y: 18, w: 8, h: 12, d: 4, u: 16, v: 32, inflate: 0.25 },
    { x: -armOffset, y: 18, w: armWidth, h: 12, d: 4, u: 40, v: 32, inflate: 0.25 },
    { x: armOffset, y: 18, w: armWidth, h: 12, d: 4, u: 48, v: 48, inflate: 0.25 },
    { x: -2, y: 6, w: 4, h: 12, d: 4, u: 0, v: 32, inflate: 0.25 },
    { x: 2, y: 6, w: 4, h: 12, d: 4, u: 0, v: 48, inflate: 0.25 },
  ]
}

function facesOf(spec: BoxSpec): FaceSpec[] {
  const { w, h, d, u, v } = spec
  const grow = (spec.inflate ?? 0) * 2
  const boxWidth = w + grow
  const boxHeight = h + grow
  const boxDepth = d + grow
  return [
    {
      width: boxWidth,
      height: boxHeight,
      region: { x: u + d, y: v + d, width: w, height: h },
      position: [0, 0, boxDepth / 2],
      rotation: [0, 0, 0],
      flipV: false,
    },
    {
      width: boxWidth,
      height: boxHeight,
      region: { x: u + d * 2 + w, y: v + d, width: w, height: h },
      position: [0, 0, -boxDepth / 2],
      rotation: [0, Math.PI, 0],
      flipV: false,
    },
    {
      width: boxDepth,
      height: boxHeight,
      region: { x: u, y: v + d, width: d, height: h },
      position: [-boxWidth / 2, 0, 0],
      rotation: [0, -Math.PI / 2, 0],
      flipV: false,
    },
    {
      width: boxDepth,
      height: boxHeight,
      region: { x: u + d + w, y: v + d, width: d, height: h },
      position: [boxWidth / 2, 0, 0],
      rotation: [0, Math.PI / 2, 0],
      flipV: false,
    },
    {
      width: boxWidth,
      height: boxDepth,
      region: { x: u + d, y: v, width: w, height: d },
      position: [0, boxHeight / 2, 0],
      rotation: [-Math.PI / 2, 0, 0],
      flipV: false,
    },
    {
      width: boxWidth,
      height: boxDepth,
      region: { x: u + d + w, y: v, width: w, height: d },
      position: [0, -boxHeight / 2, 0],
      rotation: [Math.PI / 2, 0, 0],
      flipV: true,
    },
  ]
}

function applyFaceUVs(
  geometry: THREE.PlaneGeometry,
  region: { x: number; y: number; width: number; height: number },
  textureWidth: number,
  textureHeight: number,
  flipV: boolean,
) {
  const u0 = region.x / textureWidth
  const u1 = (region.x + region.width) / textureWidth
  const v0 = 1 - (region.y + region.height) / textureHeight
  const v1 = 1 - region.y / textureHeight
  const top = flipV ? v0 : v1
  const bottom = flipV ? v1 : v0
  const uv = geometry.attributes.uv as THREE.BufferAttribute
  uv.setXY(0, u0, bottom)
  uv.setXY(1, u1, bottom)
  uv.setXY(2, u0, top)
  uv.setXY(3, u1, top)
  uv.needsUpdate = true
}

function disposeModel() {
  for (const geometry of modelGeometries) geometry.dispose()
  for (const material of modelMaterials) {
    material.dispose()
  }
  modelGeometries.length = 0
  modelMaterials.length = 0
  modelTexture?.dispose()
  modelTexture = null
  capeTexture?.dispose()
  capeTexture = null
  if (modelGroup) scene?.remove(modelGroup)
  modelGroup = null
}

function configureTexture(module: ThreeModule, texture: THREE.Texture) {
  texture.magFilter = module.NearestFilter
  texture.minFilter = module.NearestFilter
  texture.generateMipmaps = false
  texture.colorSpace = module.SRGBColorSpace
  texture.needsUpdate = true
}

function addBox(
  group: THREE.Group,
  spec: BoxSpec,
  material: THREE.Material,
  textureWidth: number,
  textureHeight: number,
) {
  if (!three) return
  const box = new three.Group()
  box.position.set(spec.x, spec.y, spec.z ?? 0)
  for (const face of facesOf(spec)) {
    const geometry = new three.PlaneGeometry(face.width, face.height)
    applyFaceUVs(geometry, face.region, textureWidth, textureHeight, face.flipV)
    const mesh = new three.Mesh(geometry, material)
    mesh.position.set(...face.position)
    mesh.rotation.set(...face.rotation)
    box.add(mesh)
    modelGeometries.push(geometry)
  }
  group.add(box)
}

function buildModel(skin: HTMLCanvasElement, slim: boolean) {
  if (!scene || !three) return
  disposeModel()

  modelTexture = new three.CanvasTexture(skin)
  configureTexture(three, modelTexture)
  const baseMaterial = new three.MeshStandardMaterial({
    map: modelTexture,
    roughness: 1,
    metalness: 0,
  })
  const overlayMaterial = new three.MeshStandardMaterial({
    map: modelTexture,
    roughness: 1,
    metalness: 0,
    side: three.DoubleSide,
    transparent: true,
    alphaTest: 1e-5,
  })
  modelMaterials.push(baseMaterial, overlayMaterial)

  const group = new three.Group()
  group.scale.setScalar(MODEL_SCALE)
  group.position.y = -1
  for (const spec of boxSpecs(slim)) {
    const material = spec.inflate ? overlayMaterial : baseMaterial
    addBox(group, spec, material, TEXTURE_SIZE, TEXTURE_SIZE)
  }
  modelGroup = group
  scene.add(group)
}

async function buildCape(hash: string) {
  const group = modelGroup
  if (!three || !group) return
  try {
    const loaded = await loadSkinImage(textureUrl(hash))
    if (disposed || !three || modelGroup !== group) return
    capeTexture = new three.Texture(loaded.image)
    configureTexture(three, capeTexture)
    const material = new three.MeshStandardMaterial({
      map: capeTexture,
      roughness: 1,
      metalness: 0,
      side: three.DoubleSide,
      transparent: true,
      alphaTest: 1e-5,
    })
    modelMaterials.push(material)
    const capeGroup = new three.Group()
    capeGroup.position.set(0, 24, -2)
    capeGroup.rotation.set((10.8 * Math.PI) / 180, Math.PI, 0)
    addBox(
      capeGroup,
      { x: 0, y: -8, z: 0.5, w: 10, h: 16, d: 1, u: 0, v: 0 },
      material,
      TEXTURE_SIZE,
      32,
    )
    group.add(capeGroup)
  } catch {
    // 披风是可选装饰，加载失败时保留皮肤本体。
  }
}

function resize() {
  const stage = stageRef.value
  if (!renderer || !camera || !stage) return
  const width = stage.clientWidth
  const height = stage.clientHeight
  if (width < 1 || height < 1) return
  camera.aspect = width / height
  camera.updateProjectionMatrix()
  renderer.setSize(width, height, false)
}

function renderFrame() {
  if (!renderer || !scene || !camera || !loopRunning) return
  if (!reducedMotion && modelGroup && performance.now() - lastInteraction > 2500) {
    modelGroup.rotation.y += 0.0035
  }
  controls?.update()
  renderer.render(scene, camera)
  animationFrame = requestAnimationFrame(renderFrame)
}

function startLoop() {
  if (loopRunning || disposed) return
  loopRunning = true
  animationFrame = requestAnimationFrame(renderFrame)
}

function stopLoop() {
  loopRunning = false
  cancelAnimationFrame(animationFrame)
}

function markInteraction() {
  lastInteraction = performance.now()
}

function onVisibilityChange() {
  if (document.hidden) stopLoop()
  else startLoop()
}

async function ensureScene(): Promise<boolean> {
  if (renderer) return true
  const stage = stageRef.value
  if (!stage) return false
  try {
    const [threeModule, orbitModule] = await Promise.all([
      import('three'),
      import('three/addons/controls/OrbitControls.js'),
    ])
    if (disposed) return false
    three = threeModule
    const instance = new threeModule.WebGLRenderer({ antialias: true, alpha: true })
    instance.setPixelRatio(Math.min(window.devicePixelRatio || 1, 2))
    instance.setClearColor(0x000000, 0)
    instance.outputColorSpace = threeModule.SRGBColorSpace
    stage.appendChild(instance.domElement)
    renderer = instance

    scene = new threeModule.Scene()
    camera = new threeModule.PerspectiveCamera(30, 1, 0.1, 100)
    camera.position.set(0, 0.6, 5.2)
    const ambient = new threeModule.AmbientLight(0xffffff, 2.4)
    const key = new threeModule.DirectionalLight(0xffffff, 1.2)
    key.position.set(2, 4, 3)
    const fill = new threeModule.DirectionalLight(0xffffff, 0.5)
    fill.position.set(-3, 1, -2)
    scene.add(ambient, key, fill)

    controls = new orbitModule.OrbitControls(camera, instance.domElement)
    controls.enableDamping = true
    controls.dampingFactor = 0.08
    controls.enablePan = false
    controls.minDistance = 3
    controls.maxDistance = 8
    controls.minPolarAngle = 0.25
    controls.maxPolarAngle = 2.9
    controls.target.set(0, 0, 0)
    controls.addEventListener('start', markInteraction)
    instance.domElement.addEventListener('wheel', markInteraction, { passive: true })
    controls.update()

    resizeObserver = new ResizeObserver(resize)
    resizeObserver.observe(stage)
    document.addEventListener('visibilitychange', onVisibilityChange)
    resize()
    return true
  } catch {
    webglAvailable.value = false
    return false
  }
}

async function load() {
  const hash = props.skinHash
  if (!hash) {
    status.value = 'idle'
    disposeModel()
    return
  }
  const token = ++loadToken
  status.value = 'loading'
  try {
    const loaded = await loadSkinImage(textureUrl(hash))
    if (token !== loadToken) return
    const skin = prepareSkinCanvas(loaded.image)
    const detected = detectSlimModel(skin)
    const slim = detected ? detected === 'alex' : props.model === 'alex'

    const available = await ensureScene()
    if (token !== loadToken) return
    if (!available) {
      status.value = 'ready'
      await nextTick()
      const target = fallbackRef.value
      if (target) drawSkinFrontFromCanvas(skin, target, 8)
      return
    }

    buildModel(skin, slim)
    if (props.capeHash) await buildCape(props.capeHash)
    if (token !== loadToken) return
    status.value = 'ready'
    resize()
    startLoop()
  } catch {
    if (token === loadToken) status.value = 'error'
  }
}

onMounted(() => {
  reducedMotion = window.matchMedia('(prefers-reduced-motion: reduce)').matches
  void load()
})

watch(
  () => [props.skinHash, props.capeHash, props.model],
  () => void load(),
)

onBeforeUnmount(() => {
  disposed = true
  loadToken += 1
  stopLoop()
  resizeObserver?.disconnect()
  resizeObserver = null
  document.removeEventListener('visibilitychange', onVisibilityChange)
  controls?.dispose()
  controls = null
  disposeModel()
  renderer?.dispose()
  renderer?.domElement.remove()
  renderer = null
  scene = null
  camera = null
  three = null
})
</script>

<template>
  <div class="fx-skin-viewer">
    <div ref="stageRef" class="fx-skin-viewer__stage" />

    <div v-if="status === 'loading'" class="fx-skin-viewer__state">
      <NSkeleton height="60%" :sharp="true" />
    </div>

    <div v-else-if="status === 'error'" class="fx-skin-viewer__state">
      <p class="fx-skin-viewer__message">{{ t('foxfire.library.viewer.loadFailed') }}</p>
      <NButton size="small" @click="load">{{ t('foxfire.common.retry') }}</NButton>
    </div>

    <div v-else-if="status === 'ready' && !webglAvailable" class="fx-skin-viewer__fallback">
      <canvas ref="fallbackRef" class="fx-skin-viewer__fallback-canvas" aria-hidden="true" />
      <p class="fx-skin-viewer__message">{{ t('foxfire.library.viewer.webglFallback') }}</p>
    </div>

    <div v-else-if="status === 'idle'" class="fx-skin-viewer__state">
      <p class="fx-skin-viewer__message">{{ t('foxfire.library.viewer.empty') }}</p>
    </div>

    <span v-if="status === 'ready' && webglAvailable" class="fx-skin-viewer__hint">
      {{ t('foxfire.library.viewer.rotateHint') }}
    </span>
  </div>
</template>

<style scoped>
.fx-skin-viewer {
  position: relative;
  width: 100%;
  aspect-ratio: 1 / 1;
  overflow: hidden;
  background:
    linear-gradient(var(--fx-line) 1px, transparent 1px),
    linear-gradient(90deg, var(--fx-line) 1px, transparent 1px),
    var(--fx-card-muted);
  background-size: 24px 24px;
  border-radius: var(--fx-radius-card);
}

.fx-skin-viewer__stage {
  position: absolute;
  inset: 0;
}

.fx-skin-viewer__stage :deep(canvas) {
  display: block;
  width: 100%;
  height: 100%;
}

.fx-skin-viewer__state,
.fx-skin-viewer__fallback {
  position: absolute;
  inset: 0;
  display: flex;
  flex-direction: column;
  gap: 10px;
  align-items: center;
  justify-content: center;
  padding: 16px;
  text-align: center;
}

.fx-skin-viewer__fallback-canvas {
  height: 82%;
  image-rendering: pixelated;
}

.fx-skin-viewer__message {
  margin: 0;
  color: var(--fx-muted);
  font-size: 12px;
}

.fx-skin-viewer__hint {
  position: absolute;
  right: 0;
  bottom: 8px;
  left: 0;
  color: var(--fx-muted);
  font-size: 11px;
  text-align: center;
  pointer-events: none;
}
</style>
