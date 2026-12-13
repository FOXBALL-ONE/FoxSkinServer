<script setup lang="ts">
import TextureDetailModal from '~/components/foxfire/texture/TextureDetailModal.vue'
import { useModalQuery } from '~/composables/useModalQuery'

const textureModal = useModalQuery('texture')

defineExpose({ textureModal })
</script>

<template>
  <!-- 弹窗只在客户端挂载：naive-ui 的 NModal 在 SSR 与客户端的渲染结果不一致，深链直开会 hydration 不匹配。 -->
  <ClientOnly>
    <TextureDetailModal />
  </ClientOnly>
</template>
