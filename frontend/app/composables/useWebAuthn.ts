import type {
  PasskeyAssertionFields,
  PasskeyAttestationFields,
  PasskeyCreationOptions,
  PasskeyRequestOptions,
} from '~/types/webauthn'

const BASE64URL_ALPHABET = 'ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_'

/** 浏览器环节失败时对应的文案键。 */
export type WebAuthnErrorKey =
  | 'foxfire.passkey.errors.cancelled'
  | 'foxfire.passkey.errors.unavailable'
  | 'foxfire.passkey.errors.unsupported'
  | 'foxfire.passkey.errors.insecureOrigin'
  | 'foxfire.passkey.errors.failed'

/** navigator.credentials 抛出的异常，key 是给界面用的文案键。 */
export class WebAuthnError extends Error {
  readonly key: WebAuthnErrorKey

  constructor(key: WebAuthnErrorKey) {
    super(key)
    this.name = 'WebAuthnError'
    this.key = key
  }
}

/** 浏览器异常名到文案键的对应关系；不在此列的异常一律按通用失败处理。 */
const BROWSER_ERROR_KEYS: Record<string, WebAuthnErrorKey> = {
  NotAllowedError: 'foxfire.passkey.errors.cancelled',
  InvalidStateError: 'foxfire.passkey.errors.unavailable',
  NotSupportedError: 'foxfire.passkey.errors.unsupported',
  SecurityError: 'foxfire.passkey.errors.insecureOrigin',
}

/** 把浏览器抛出的异常名映射成文案键。 */
export function webAuthnFailureKey(name: unknown): WebAuthnErrorKey {
  if (typeof name !== 'string') return 'foxfire.passkey.errors.failed'
  return BROWSER_ERROR_KEYS[name] ?? 'foxfire.passkey.errors.failed'
}

/** 错误来自浏览器的通行密钥流程时返回文案键，否则返回 null，交给调用方按普通请求错误展示。 */
export function webAuthnErrorKey(error: unknown): WebAuthnErrorKey | null {
  return error instanceof WebAuthnError ? error.key : null
}

/**
 * 当前浏览器能否使用通行密钥。只在客户端判断，服务端渲染时一律返回 false，避免水合不一致。
 * 这里只检查 WebAuthn 的入口是否存在：外接安全密钥和手机扫码同样可以完成验证，
 * 所以不按 isUserVerifyingPlatformAuthenticatorAvailable 的结果隐藏入口。
 */
export function isWebAuthnSupported(): boolean {
  if (!import.meta.client) return false
  return (
    typeof window.PublicKeyCredential === 'function' &&
    typeof navigator.credentials?.create === 'function' &&
    typeof navigator.credentials?.get === 'function'
  )
}

/** 把不带填充的 base64url 字符串解码成 ArrayBuffer。 */
export function base64UrlToBuffer(value: string): ArrayBuffer {
  const source = value.replace(/=+$/, '')
  const remainder = source.length % 4
  if (!/^[A-Za-z0-9_-]*$/.test(source) || remainder === 1) {
    throw new TypeError('Invalid base64url string')
  }
  const bytes = new Uint8Array(Math.floor((source.length * 3) / 4))
  let offset = 0
  for (let index = 0; index < source.length; index += 4) {
    const size = Math.min(4, source.length - index)
    let bits = 0
    for (let position = 0; position < size; position += 1) {
      bits = (bits << 6) | BASE64URL_ALPHABET.indexOf(source[index + position] ?? '')
    }
    if (size === 4) {
      bytes[offset] = (bits >> 16) & 0xff
      bytes[offset + 1] = (bits >> 8) & 0xff
      bytes[offset + 2] = bits & 0xff
    } else if (size === 3) {
      bytes[offset] = (bits >> 10) & 0xff
      bytes[offset + 1] = (bits >> 2) & 0xff
    } else {
      bytes[offset] = (bits >> 4) & 0xff
    }
    offset += size === 4 ? 3 : size - 1
  }
  return bytes.buffer
}

/** 把二进制数据编码成不带填充的 base64url 字符串。 */
export function bufferToBase64Url(buffer: ArrayBuffer | ArrayBufferView): string {
  const view = ArrayBuffer.isView(buffer)
    ? new Uint8Array(buffer.buffer, buffer.byteOffset, buffer.byteLength)
    : new Uint8Array(buffer)
  let result = ''
  for (let index = 0; index < view.byteLength; index += 3) {
    const remaining = view.byteLength - index
    const bits =
      ((view[index] ?? 0) << 16) |
      ((remaining > 1 ? view[index + 1] ?? 0 : 0) << 8) |
      (remaining > 2 ? view[index + 2] ?? 0 : 0)
    result += BASE64URL_ALPHABET.charAt((bits >> 18) & 63)
    result += BASE64URL_ALPHABET.charAt((bits >> 12) & 63)
    if (remaining > 1) result += BASE64URL_ALPHABET.charAt((bits >> 6) & 63)
    if (remaining > 2) result += BASE64URL_ALPHABET.charAt(bits & 63)
  }
  return result
}

/** 把后端的 snake_case 注册参数翻译成 navigator.credentials.create 需要的结构。 */
export function toCreationOptions(options: PasskeyCreationOptions): PublicKeyCredentialCreationOptions {
  const selection = options.authenticator_selection
  return {
    challenge: base64UrlToBuffer(options.challenge),
    rp: { id: options.rp_id, name: options.rp_name },
    user: {
      id: base64UrlToBuffer(options.user.id),
      name: options.user.name,
      displayName: options.user.display_name,
    },
    pubKeyCredParams: options.pub_key_cred_params.map((item) => ({ type: item.type, alg: item.alg })),
    timeout: options.timeout,
    excludeCredentials: options.exclude_credentials.map((item) => ({
      type: item.type,
      id: base64UrlToBuffer(item.id),
      // 契约里 transports 是普通字符串数组，浏览器接口要求 AuthenticatorTransport。
      ...(item.transports?.length ? { transports: [...item.transports] as AuthenticatorTransport[] } : {}),
    })),
    ...(selection
      ? {
          authenticatorSelection: {
            residentKey: selection.resident_key,
            // 只支持 WebAuthn Level 1 的浏览器不认识 residentKey，需要同时给出 requireResidentKey。
            requireResidentKey: selection.resident_key === 'required',
            userVerification: selection.user_verification,
          },
        }
      : {}),
    attestation: options.attestation,
  }
}

/** 把后端的 snake_case 登录参数翻译成 navigator.credentials.get 需要的结构。 */
export function toRequestOptions(options: PasskeyRequestOptions): PublicKeyCredentialRequestOptions {
  return {
    challenge: base64UrlToBuffer(options.challenge),
    rpId: options.rp_id,
    timeout: options.timeout,
    userVerification: options.user_verification,
  }
}

async function runBrowserStep<T>(step: () => Promise<T>): Promise<T> {
  try {
    return await step()
  } catch (error: unknown) {
    if (error instanceof WebAuthnError) throw error
    throw new WebAuthnError(webAuthnFailureKey((error as { name?: unknown } | null)?.name))
  }
}

function toPublicKeyCredential(credential: Credential | null): PublicKeyCredential {
  if (!credential || credential.type !== 'public-key') {
    throw new WebAuthnError('foxfire.passkey.errors.failed')
  }
  return credential as PublicKeyCredential
}

/** 调起浏览器的登录验证，返回契约要求的断言字段。 */
export async function requestPasskey(
  challengeId: string,
  options: PasskeyRequestOptions,
): Promise<PasskeyAssertionFields> {
  return runBrowserStep(async () => {
    const credential = toPublicKeyCredential(
      await navigator.credentials.get({ publicKey: toRequestOptions(options) }),
    )
    const response = credential.response as AuthenticatorAssertionResponse
    return {
      challenge_id: challengeId,
      credential_id: bufferToBase64Url(credential.rawId),
      client_data_json: bufferToBase64Url(response.clientDataJSON),
      authenticator_data: bufferToBase64Url(response.authenticatorData),
      signature: bufferToBase64Url(response.signature),
      ...(response.userHandle ? { user_handle: bufferToBase64Url(response.userHandle) } : {}),
    }
  })
}

/** 调起浏览器的创建流程，返回契约要求的证明字段。 */
export async function createPasskey(
  challengeId: string,
  options: PasskeyCreationOptions,
): Promise<PasskeyAttestationFields> {
  return runBrowserStep(async () => {
    const credential = toPublicKeyCredential(
      await navigator.credentials.create({ publicKey: toCreationOptions(options) }),
    )
    const response = credential.response as AuthenticatorAttestationResponse
    const transports = typeof response.getTransports === 'function' ? response.getTransports() : []
    return {
      challenge_id: challengeId,
      credential_id: bufferToBase64Url(credential.rawId),
      client_data_json: bufferToBase64Url(response.clientDataJSON),
      attestation_object: bufferToBase64Url(response.attestationObject),
      authenticator_data: bufferToBase64Url(response.getAuthenticatorData()),
      ...(transports.length ? { transports: transports.join(',') } : {}),
    }
  })
}
