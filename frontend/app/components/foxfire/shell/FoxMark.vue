<script setup lang="ts">
withDefaults(defineProps<{ size?: number }>(), { size: 24 })
</script>

<template>
  <span
    aria-hidden="true"
    class="fox-mark"
    :style="{ width: `${size}px`, height: `${size}px` }"
  >
    <svg viewBox="0 0 16 16" focusable="false">
      <path
        fill="var(--fx-card)"
        d="M2 1h3v1H2zM11 1h3v1h-3zM1 2h4v2H1zM11 2h4v2h-4zM2 4h12v2H2zM1 6h14v4H1zM2 10h12v2H2zM3 12h10v2H3zM5 14h6v1H5z"
      />
      <path fill="var(--fx-primary)" d="M4 7h2v2H4zM10 7h2v2h-2zM7 11h2v1H7z" />
    </svg>
  </span>
</template>

<style scoped>
.fox-mark {
  display: inline-flex;
  flex: none;
  align-items: center;
  justify-content: center;
  background: var(--fx-primary);
  border-radius: 7px;
}

.fox-mark svg {
  width: 76%;
  height: 76%;
}
</style>
