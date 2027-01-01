<script setup lang="ts">
import { computed } from 'vue'
import {
  darkTheme,
  dateEnUS,
  dateZhCN,
  enUS,
  zhCN,
  type GlobalThemeOverrides,
} from 'naive-ui'
import { darkOverrides, lightOverrides } from '~/theme/tokens'
import GlobalModals from '~/components/foxfire/GlobalModals.vue'

// 主题在服务端渲染时就写进 <html data-theme>，避免首屏先亮后暗的闪烁。
// 这里必须传 computed：直接读成字符串的话 unhead 拿到的是一次性的常量，切换主题不会更新 dom。
const preferences = usePreferencesStore()
const themeAttribute = computed(() => preferences.colorMode)
const localeAttribute = computed(() => preferences.locale)

const naiveTheme = computed(() => (preferences.isDark ? darkTheme : null))
const themeOverrides = computed<GlobalThemeOverrides>(() =>
  preferences.isDark ? darkOverrides : lightOverrides,
)
const naiveLocale = computed(() => (preferences.locale === 'zh-CN' ? zhCN : enUS))
const naiveDateLocale = computed(() => (preferences.locale === 'zh-CN' ? dateZhCN : dateEnUS))

useHead({
  htmlAttrs: {
    'data-theme': themeAttribute,
    lang: localeAttribute,
  },
})
</script>

<template>
  <NConfigProvider
    inline-theme-disabled
    :date-locale="naiveDateLocale"
    :locale="naiveLocale"
    :theme="naiveTheme"
    :theme-overrides="themeOverrides"
  >
    <NLoadingBarProvider>
      <NDialogProvider>
        <NNotificationProvider>
          <NMessageProvider>
            <NuxtLayout>
              <NuxtPage />
            </NuxtLayout>
            <GlobalModals />
          </NMessageProvider>
        </NNotificationProvider>
      </NDialogProvider>
    </NLoadingBarProvider>
  </NConfigProvider>
</template>
