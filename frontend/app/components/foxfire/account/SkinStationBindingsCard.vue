<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { NButton, NFormItem, NInput, NSelect, NSpace } from 'naive-ui'
import type { SkinStationAccount, SkinStationBinding } from '~/types/skinStation'
import AccountCard from './AccountCard.vue'
import { errorMessage } from './utils'

const { t } = useI18n()
const http = useHttp()
const message = useMessage()

const account = ref<SkinStationAccount>({ stations: [], bindings: [] })
const stationId = ref<number | null>(null)
const username = ref('')
const password = ref('')
const busy = ref(false)
const stationOptions = computed(() => account.value.stations.map(station => ({
  label: station.enabled
    ? station.name
    : `${station.name} (${t('foxfire.account.skinStations.skinStationDisabled')})`,
  value: station.id,
  disabled: !station.enabled,
})))

async function load() {
  account.value = await http.get<SkinStationAccount>('/account/skin-stations')
  if (!account.value.stations.some(station => station.id === stationId.value && station.enabled)) {
    stationId.value = account.value.stations.find(station => station.enabled)?.id ?? null
  }
}

async function bind() {
  if (busy.value) return
  if (stationId.value === null || !username.value.trim() || !password.value) {
    message.error(t('foxfire.account.skinStations.skinStationFieldsRequired'))
    return
  }
  busy.value = true
  try {
    await http.post(
      `/account/skin-stations/${stationId.value}/bindings`,
      new URLSearchParams({ username: username.value.trim(), password: password.value }),
      { businessErrorStatuses: [400, 401, 403] },
    )
    username.value = ''
    password.value = ''
    await load()
    message.success(t('foxfire.account.skinStations.skinStationBound'))
  } catch (error) {
    message.error(errorMessage(error, t('foxfire.account.skinStations.skinStationBindFailed')))
  } finally {
    busy.value = false
  }
}

async function unbind(binding: SkinStationBinding) {
  if (busy.value) return
  busy.value = true
  try {
    await http.delete(`/account/skin-stations/bindings/${binding.id}`)
    await load()
    message.success(t('foxfire.account.skinStations.skinStationUnbound'))
  } catch (error) {
    message.error(errorMessage(error, t('foxfire.account.skinStations.skinStationUnbindFailed')))
  } finally {
    busy.value = false
  }
}

onMounted(async () => {
  try {
    await load()
  } catch {
    // 与角色页一致，皮肤站列表不可用时隐藏该模块。
  }
})
</script>

<template>
  <AccountCard
    v-if="account.stations.length || account.bindings.length"
    :title="t('foxfire.account.skinStations.skinStationsTitle')"
    :description="t('foxfire.account.skinStations.skinStationHint')"
  >
    <form v-if="stationOptions.some(option => !option.disabled)" @submit.prevent="bind">
      <NFormItem :label="t('foxfire.account.skinStations.skinStationChoose')">
        <NSelect v-model:value="stationId" :options="stationOptions" :disabled="busy" />
      </NFormItem>
      <NFormItem :label="t('foxfire.account.skinStations.skinStationUsername')" label-for="skin-station-username">
        <NInput v-model:value="username" :disabled="busy" :input-props="{ id: 'skin-station-username', autocomplete: 'username' }" />
      </NFormItem>
      <NFormItem :label="t('foxfire.account.skinStations.skinStationPassword')" label-for="skin-station-password">
        <NInput v-model:value="password" type="password" :disabled="busy" :input-props="{ id: 'skin-station-password', autocomplete: 'current-password' }" />
      </NFormItem>
      <NButton attr-type="submit" type="primary" :disabled="busy">
        {{ t('foxfire.account.skinStations.skinStationBind') }}
      </NButton>
    </form>

    <ul v-if="account.bindings.length" class="fx-skin-station-bindings">
      <li v-for="binding in account.bindings" :key="binding.id">
        <NSpace justify="space-between" align="center">
          <div>
            <strong>{{ binding.station.name }}</strong>
            <div class="fx-muted">
              {{ binding.external_username }} · {{ binding.profiles.length }}
              {{ t('foxfire.account.skinStations.skinStationProfiles') }}
            </div>
          </div>
          <NButton size="small" :disabled="busy" @click="unbind(binding)">
            {{ t('foxfire.account.bindings.unbind') }}
          </NButton>
        </NSpace>
      </li>
    </ul>
  </AccountCard>
</template>

<style scoped>
.fx-skin-station-bindings {
  display: grid;
  gap: 12px;
  padding: 0;
  list-style: none;
}
</style>
