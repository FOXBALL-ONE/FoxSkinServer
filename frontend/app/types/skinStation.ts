export interface SkinStation {
  id: number
  name: string
  enabled: boolean
}

export interface SkinStationBinding {
  id: number
  station: SkinStation
  external_username: string
  profiles: { uuid: string; name: string }[]
}

export interface SkinStationAccount {
  stations: SkinStation[]
  bindings: SkinStationBinding[]
}
