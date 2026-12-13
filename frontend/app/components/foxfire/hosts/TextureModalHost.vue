<script setup lang="ts">
const textureModal = useModalQuery('texture')

defineExpose({ textureModal })
</script>

<template>
  <span class="foxfire-modal-host" data-host="texture" hidden />
</template>
