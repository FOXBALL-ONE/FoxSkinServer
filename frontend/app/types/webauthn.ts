/**
 * 通行密钥（WebAuthn）的接口结构，字段名与后端契约一致。
 * 二进制字段一律是不带填充的 base64url 字符串。
 */

export type WebAuthnUserVerification = 'required' | 'preferred' | 'discouraged'

export type WebAuthnResidentKey = 'required' | 'preferred' | 'discouraged'

/** 注册参数，来自 POST /api/users/me/passkeys/options 的 public_key。 */
export interface PasskeyCreationOptions {
  challenge: string
  rp_id: string
  rp_name: string
  user: { id: string; name: string; display_name: string }
  pub_key_cred_params: { type: 'public-key'; alg: number }[]
  timeout: number
  exclude_credentials: { type: 'public-key'; id: string; transports?: string[] }[]
  authenticator_selection: {
    resident_key: WebAuthnResidentKey
    user_verification: WebAuthnUserVerification
  } | null
  attestation: 'none' | 'indirect' | 'direct' | 'enterprise'
}

/** 登录参数，来自 POST /api/auth/login/passkey/options 的 public_key。 */
export interface PasskeyRequestOptions {
  challenge: string
  rp_id: string
  timeout: number
  user_verification: WebAuthnUserVerification
}

/** 当前用户的一条通行密钥，来自 GET /api/users/me/passkeys。 */
export interface PasskeyRecord {
  id: number
  name: string
  created_at: string
  last_used_at: string | null
  /** 这条凭据能否同步到云端（例如 iCloud 钥匙串或 Google 密码管理工具）。 */
  backup_eligible: boolean
  /** 这条凭据当前是否已经同步到云端。 */
  backup_state: boolean
}

/** 登录验证的表单，POST /api/auth/login/passkey/verify。 */
export interface PasskeyAssertionFields {
  challenge_id: string
  credential_id: string
  client_data_json: string
  authenticator_data: string
  signature: string
  user_handle?: string
}

/** 注册验证的表单，POST /api/users/me/passkeys/verify。 */
export interface PasskeyAttestationFields {
  challenge_id: string
  credential_id: string
  client_data_json: string
  attestation_object: string
  authenticator_data: string
  /** 认证器支持的传输方式，逗号分隔。 */
  transports?: string
}
