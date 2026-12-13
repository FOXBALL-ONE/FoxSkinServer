import en from './locales/en.json'
import zhCN from './locales/zh-CN.json'
import accountEn from './locales/foxfire/account.en.json'
import accountZhCN from './locales/foxfire/account.zh-CN.json'
import authEn from './locales/foxfire/auth.en.json'
import authZhCN from './locales/foxfire/auth.zh-CN.json'
import charactersEn from './locales/foxfire/characters.en.json'
import charactersZhCN from './locales/foxfire/characters.zh-CN.json'
import closetEn from './locales/foxfire/closet.en.json'
import closetZhCN from './locales/foxfire/closet.zh-CN.json'
import commonEn from './locales/foxfire/common.en.json'
import commonZhCN from './locales/foxfire/common.zh-CN.json'
import dashboardEn from './locales/foxfire/dashboard.en.json'
import dashboardZhCN from './locales/foxfire/dashboard.zh-CN.json'
import libraryEn from './locales/foxfire/library.en.json'
import libraryZhCN from './locales/foxfire/library.zh-CN.json'
import passkeyEn from './locales/foxfire/passkey.en.json'
import passkeyZhCN from './locales/foxfire/passkey.zh-CN.json'
import shellEn from './locales/foxfire/shell.en.json'
import shellZhCN from './locales/foxfire/shell.zh-CN.json'

/**
 * 语言包直接内联进构建产物。
 *
 * 注意：nuxt-i18n 的 `vueI18n` 路径是相对 `restructureDir`（这里是 `i18n/`）解析的，所以本文件放在
 * `i18n/` 下、并配置为 `./i18n.config.ts`。
 *
 * 不用 langDir + locales[].file 那套：它走按需动态导入，而语言包在 app/ 之外，dev 下 Vite 不服务该
 * 路径会 404，客户端就拿不到文案。只有两个小文件，内联更省事，也顺带消掉首屏切换语言的闪烁。
 *
 * 狐火工坊的新文案按功能拆在 locales/foxfire/<feature>.<locale>.json，统一挂到 `foxfire.<feature>` 下，
 * 与旧语言包的顶层键互不干扰。
 */
const foxfire = {
  'zh-CN': {
    shell: shellZhCN,
    common: commonZhCN,
    auth: authZhCN,
    library: libraryZhCN,
    dashboard: dashboardZhCN,
    closet: closetZhCN,
    characters: charactersZhCN,
    account: accountZhCN,
    passkey: passkeyZhCN,
  },
  en: {
    shell: shellEn,
    common: commonEn,
    auth: authEn,
    library: libraryEn,
    dashboard: dashboardEn,
    closet: closetEn,
    characters: charactersEn,
    account: accountEn,
    passkey: passkeyEn,
  },
}

export default {
  messages: {
    'zh-CN': { ...zhCN, foxfire: foxfire['zh-CN'] },
    en: { ...en, foxfire: foxfire.en },
  },
}
