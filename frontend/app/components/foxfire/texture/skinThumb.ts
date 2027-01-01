/**
 * 皮肤贴图的 2D 处理：旧版 64x32 皮肤转 64x64 布局、Alex 手臂检测，
 * 以及把展开图裁成正面缩略图。所有绘制都关闭平滑，放大后保持像素感。
 */

const SKIN_SIZE = 64
const CAPE_WIDTH = 64

/** 正面缩略图的一个部位：目标位置 + 64x64 贴图中的源区域，单位均为贴图像素。 */
interface FrontPart {
  dx: number
  dy: number
  sx: number
  sy: number
  w: number
  h: number
}

/** 覆盖层区域：帽子永远清理，其余只在整张图不透明时清理。 */
const HAT_OVERLAY_AREAS: Array<[number, number, number, number]> = [
  [40, 0, 8, 8],
  [48, 0, 8, 8],
  [32, 8, 8, 8],
  [40, 8, 8, 8],
  [48, 8, 8, 8],
  [56, 8, 8, 8],
]

const BODY_OVERLAY_AREAS: Array<[number, number, number, number]> = [
  [4, 32, 4, 4],
  [8, 32, 4, 4],
  [0, 36, 4, 12],
  [4, 36, 4, 12],
  [8, 36, 4, 12],
  [12, 36, 4, 12],
  [20, 32, 8, 4],
  [28, 32, 8, 4],
  [16, 36, 4, 12],
  [20, 36, 8, 12],
  [28, 36, 4, 12],
  [32, 36, 8, 12],
  [44, 32, 4, 4],
  [48, 32, 4, 4],
  [40, 36, 4, 12],
  [44, 36, 4, 12],
  [48, 36, 4, 12],
  [52, 36, 12, 12],
  [4, 48, 4, 4],
  [8, 48, 4, 4],
  [0, 52, 4, 12],
  [4, 52, 4, 12],
  [8, 52, 4, 12],
  [12, 52, 4, 12],
  [52, 48, 4, 4],
  [56, 48, 4, 4],
  [48, 52, 4, 12],
  [52, 52, 4, 12],
  [56, 52, 4, 12],
  [60, 52, 4, 12],
]

/** 旧版 64x32 皮肤缺少独立的左肢，按 Minecraft 的方式从右肢镜像补齐。 */
const LEGACY_LIMB_COPIES: Array<[number, number, number, number, number, number]> = [
  [4, 16, 4, 4, 20, 48],
  [8, 16, 4, 4, 24, 48],
  [0, 20, 4, 12, 24, 52],
  [4, 20, 4, 12, 20, 52],
  [8, 20, 4, 12, 16, 52],
  [12, 20, 4, 12, 28, 52],
  [44, 16, 4, 4, 36, 48],
  [48, 16, 4, 4, 40, 48],
  [40, 20, 4, 12, 40, 52],
  [44, 20, 4, 12, 36, 52],
  [48, 20, 4, 12, 32, 52],
  [52, 20, 4, 12, 44, 52],
]

export interface LoadedSkinImage {
  image: HTMLImageElement
  width: number
  height: number
  /** 64x32 的旧版皮肤；按宽高比判断。 */
  legacy: boolean
  /** 文件字节数；图片元素不暴露它，取不到时为 null。 */
  size: number | null
}

/** 调用方没有给出字节数时，从资源计时里取传输大小；跨域后端未放开计时时为 null。 */
function resourceSize(url: string): number | null {
  const entries = performance.getEntriesByName(url)
  const entry = entries[entries.length - 1] as PerformanceResourceTiming | undefined
  return entry && entry.encodedBodySize > 0 ? entry.encodedBodySize : null
}

/** 加载材质图片；crossOrigin 让跨域后端的图片可以读进 canvas 与 WebGL。 */
export function loadSkinImage(url: string, size: number | null = null): Promise<LoadedSkinImage> {
  return new Promise((resolve, reject) => {
    const image = new Image()
    image.crossOrigin = 'anonymous'
    image.decoding = 'async'
    image.addEventListener(
      'load',
      () => {
        const width = image.naturalWidth
        const height = image.naturalHeight
        if (!width || !height) {
          reject(new Error('empty image'))
          return
        }
        resolve({
          image,
          width,
          height,
          legacy: width === height * 2,
          size: size ?? resourceSize(url),
        })
      },
      { once: true },
    )
    image.addEventListener('error', () => reject(new Error(`image load failed: ${url}`)), {
      once: true,
    })
    image.src = url
  })
}

function roundedRect(value: number, length: number, scale: number) {
  return {
    start: Math.round(value * scale),
    size: Math.max(1, Math.round(length * scale)),
  }
}

function hasTransparency(
  context: CanvasRenderingContext2D,
  x: number,
  y: number,
  w: number,
  h: number,
  scale: number,
) {
  const area = roundedRect(x, w, scale)
  const vertical = roundedRect(y, h, scale)
  const data = context.getImageData(area.start, vertical.start, area.size, vertical.size).data
  for (let index = 3; index < data.length; index += 4) {
    if (data[index] !== 255) return true
  }
  return false
}

function clearAreas(
  context: CanvasRenderingContext2D,
  areas: Array<[number, number, number, number]>,
  scale: number,
) {
  for (const [x, y, w, h] of areas) {
    const horizontal = roundedRect(x, w, scale)
    const vertical = roundedRect(y, h, scale)
    context.clearRect(horizontal.start, vertical.start, horizontal.size, vertical.size)
  }
}

/**
 * 把皮肤图片整理成标准 64x64 布局的画布。
 * 旧版 64x32 皮肤会补齐左肢；整张图不透明时清掉覆盖层，避免帽子挡住整张脸。
 */
export function prepareSkinCanvas(image: HTMLImageElement): HTMLCanvasElement {
  const width = image.naturalWidth
  const height = image.naturalHeight
  const legacy = width === height * 2
  if (!legacy && width !== height) {
    throw new Error(`unsupported skin size: ${width}x${height}`)
  }

  const scale = width / SKIN_SIZE
  const canvas = document.createElement('canvas')
  canvas.width = width
  canvas.height = legacy ? width : height
  const context = canvas.getContext('2d', { willReadFrequently: true })
  if (!context) throw new Error('canvas 2d context unavailable')
  context.imageSmoothingEnabled = false
  context.clearRect(0, 0, canvas.width, canvas.height)
  context.drawImage(image, 0, 0, width, legacy ? width / 2 : height)

  if (legacy) {
    context.save()
    context.scale(-1, 1)
    for (const [sx, sy, w, h, dx, dy] of LEGACY_LIMB_COPIES) {
      context.drawImage(
        canvas,
        sx * scale,
        sy * scale,
        w * scale,
        h * scale,
        -dx * scale,
        dy * scale,
        -w * scale,
        h * scale,
      )
    }
    context.restore()
  }

  const opaqueBase = !hasTransparency(
    context,
    0,
    0,
    SKIN_SIZE,
    legacy ? SKIN_SIZE / 2 : SKIN_SIZE,
    scale,
  )
  if (opaqueBase) {
    clearAreas(context, HAT_OVERLAY_AREAS, scale)
    if (!legacy) clearAreas(context, BODY_OVERLAY_AREAS, scale)
  }
  return canvas
}

/** Alex 的手臂只有 3 像素宽，未使用的 2 像素区域必须是透明、全黑或全白。 */
export function detectSlimModel(canvas: HTMLCanvasElement): 'alex' | 'steve' | null {
  const context = canvas.getContext('2d', { willReadFrequently: true })
  if (!context) return null
  const scale = canvas.width / SKIN_SIZE
  const areas: Array<[number, number, number, number]> = [
    [50, 16, 2, 4],
    [54, 20, 2, 12],
    [42, 48, 2, 4],
    [46, 52, 2, 12],
  ]
  try {
    const pixels = areas.map(([x, y, w, h]) => {
      const horizontal = roundedRect(x, w, scale)
      const vertical = roundedRect(y, h, scale)
      return context.getImageData(horizontal.start, vertical.start, horizontal.size, vertical.size).data
    })
    const transparent = pixels.some((data) => {
      for (let index = 3; index < data.length; index += 4) {
        if (data[index] !== 255) return true
      }
      return false
    })
    if (transparent) return 'alex'
    const every = (test: (red: number, green: number, blue: number, alpha: number) => boolean) =>
      pixels.every((data) => {
        for (let index = 0; index + 3 < data.length; index += 4) {
          const red = data[index]
          const green = data[index + 1]
          const blue = data[index + 2]
          const alpha = data[index + 3]
          if (red === undefined || green === undefined || blue === undefined || alpha === undefined) {
            return false
          }
          if (!test(red, green, blue, alpha)) return false
        }
        return true
      })
    if (every((red, green, blue, alpha) => red === 0 && green === 0 && blue === 0 && alpha === 255)) {
      return 'alex'
    }
    if (every((red, green, blue, alpha) => red === 255 && green === 255 && blue === 255 && alpha === 255)) {
      return 'alex'
    }
    return 'steve'
  } catch {
    return null
  }
}

function frontParts(armWidth: number): FrontPart[] {
  return [
    { dx: 4, dy: 0, sx: 8, sy: 8, w: 8, h: 8 },
    { dx: 4, dy: 0, sx: 40, sy: 8, w: 8, h: 8 },
    { dx: 4, dy: 8, sx: 20, sy: 20, w: 8, h: 12 },
    { dx: 4, dy: 8, sx: 20, sy: 36, w: 8, h: 12 },
    { dx: 4 - armWidth, dy: 8, sx: 44, sy: 20, w: armWidth, h: 12 },
    { dx: 4 - armWidth, dy: 8, sx: 44, sy: 36, w: armWidth, h: 12 },
    { dx: 12, dy: 8, sx: 36, sy: 52, w: armWidth, h: 12 },
    { dx: 12, dy: 8, sx: 52, sy: 52, w: armWidth, h: 12 },
    { dx: 4, dy: 20, sx: 4, sy: 20, w: 4, h: 12 },
    { dx: 4, dy: 20, sx: 4, sy: 36, w: 4, h: 12 },
    { dx: 8, dy: 20, sx: 20, sy: 52, w: 4, h: 12 },
    { dx: 8, dy: 20, sx: 4, sy: 52, w: 4, h: 12 },
  ]
}

/** 从整理好的 64x64 皮肤画布绘制正面视图，画布为 16×32 的整数倍。 */
export function drawSkinFrontFromCanvas(
  skin: HTMLCanvasElement,
  canvas: HTMLCanvasElement,
  scale = 2,
): void {
  const context = canvas.getContext('2d')
  if (!context) return
  const armWidth = detectSlimModel(skin) === 'alex' ? 3 : 4
  const skinScale = skin.width / SKIN_SIZE
  canvas.width = 16 * scale
  canvas.height = 32 * scale
  context.imageSmoothingEnabled = false
  context.clearRect(0, 0, canvas.width, canvas.height)
  for (const part of frontParts(armWidth)) {
    const sourceX = roundedRect(part.sx, part.w, skinScale)
    const sourceY = roundedRect(part.sy, part.h, skinScale)
    context.drawImage(
      skin,
      sourceX.start,
      sourceY.start,
      sourceX.size,
      sourceY.size,
      part.dx * scale,
      part.dy * scale,
      part.w * scale,
      part.h * scale,
    )
  }
}

/** 给定皮肤图片，绘制正面缩略图。 */
export function drawSkinFront(
  image: HTMLImageElement,
  canvas: HTMLCanvasElement,
  scale = 2,
): void {
  drawSkinFrontFromCanvas(prepareSkinCanvas(image), canvas, scale)
}

/** 绘制披风正面；padded 为 true 时放进 16×32 的画布，和皮肤卡片同尺寸。 */
export function drawCapeThumb(
  image: HTMLImageElement,
  canvas: HTMLCanvasElement,
  scale = 2,
  padded = true,
): void {
  const context = canvas.getContext('2d')
  if (!context) return
  const sourceScale = image.naturalWidth / CAPE_WIDTH
  const width = padded ? 16 : 10
  const height = padded ? 32 : 16
  canvas.width = width * scale
  canvas.height = height * scale
  context.imageSmoothingEnabled = false
  context.clearRect(0, 0, canvas.width, canvas.height)
  context.drawImage(
    image,
    1 * sourceScale,
    1 * sourceScale,
    10 * sourceScale,
    16 * sourceScale,
    (padded ? 3 : 0) * scale,
    (padded ? 8 : 0) * scale,
    10 * scale,
    16 * scale,
  )
}
