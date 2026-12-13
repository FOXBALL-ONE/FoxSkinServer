<script setup lang="ts">
const authModal = useModalQuery<'login' | 'register'>('auth')

defineExpose({ authModal })
</script>

<template>
  <span class="foxfire-modal-host" data-host="auth" hidden />
</template>
