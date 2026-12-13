# 狐火工坊设计系统

适用于 `frontend/` 用户端。目标是一个有产品感的皮肤站：暖纸底、墨色文字、狐火橙强调色，
像素元素只作为点缀出现。

## 1. 定位

- 关键词：暖纸、墨色、狐火橙、像素点缀、干净的产品界面。
- 背景负责氛围，界面负责信息。像素图案只出现在分隔线、角色头像等点缀位置。
- 不使用紫色/蓝色渐变、玻璃拟态、emoji 图标和满屏胶囊按钮。
- 颜色、圆角、字体只在 `frontend/app/theme/tokens.ts` 与 `frontend/app/assets/css/foxfire.css`
  中定义，组件样式一律引用 `--fx-*` 变量。

## 2. 色板

| 用途 | 浅色 | 深色 | CSS 变量 |
| --- | --- | --- | --- |
| 主色 | `#E8692E` | `#F2814A` | `--fx-primary` |
| 主色悬停 | `#F07C45` | `#F79465` | `--fx-primary-hover` |
| 主色按下 | `#C9551F` | `#E0703C` | `--fx-primary-pressed` |
| 页面底色 | `#F6F3EE` | `#14161A` | `--fx-body` |
| 卡片 / 弹窗 | `#FFFFFF` | `#1D2026` | `--fx-card` |
| 正文 | `#1F1B16` | `#ECE8E1` | `--fx-text` |
| 次要文字 | `#7A7066` | `#8E877D` | `--fx-muted` |
| 边框 / 分隔线 | `#E4DED4` | `#2C3038` | `--fx-line` |
| 成功 | `#3F9D5B` | `#3F9D5B` | `--fx-success` |
| 警告 | `#D9A03A` | `#D9A03A` | `--fx-warning` |
| 错误 | `#D2473C` | `#D2473C` | `--fx-error` |

Naive UI 组件的颜色由 `tokens.ts` 的 `lightOverrides` / `darkOverrides` 提供，与上表保持一致。

## 3. 形状与字体

| 项目 | 值 | 变量 |
| --- | --- | --- |
| 基础圆角 | 10px | `--fx-radius` |
| 卡片圆角 | 14px | `--fx-radius-card` |
| 弹窗圆角 | 18px | `--fx-radius-modal` |
| 正文字体 | `"HarmonyOS Sans SC","PingFang SC",system-ui,sans-serif` | — |
| 等宽字体 | `ui-monospace,SFMono-Regular,Menlo,monospace` | `--fx-mono` |

- 边框统一 1px `--fx-line`，阴影只用低强度暖色阴影。
- 数字、UUID、哈希、时间戳使用 `.fx-mono`。

## 4. 布局

| 布局 | 结构 |
| --- | --- |
| `public` | 吸顶顶栏（品牌、首页、皮肤库、语言、主题、登录或头像菜单）+ 页面内容 + 页脚（品牌与 ICP 备案） |
| `console`（≥ 768px） | 左侧可折叠侧栏（原生 `<aside>` + 自绘折叠按钮，236px，折叠 64px，状态存 `foxfire_sider_collapsed` cookie）+ 右侧 56px 顶栏（折叠按钮、语言、主题）+ 内容 |
| `console`（< 768px） | 不显示侧栏，内容底部留白，底部固定 5 个标签页（主页、衣柜、角色、皮肤库、账户设置） |

## 5. 弹窗与深链

- 登录 / 注册：`?auth=login`、`?auth=register`，由 `AuthModalHost` 读取 `useModalQuery('auth')` 渲染。
- 材质详情：`?texture=<id>`，由 `TextureModalHost` 读取 `useModalQuery('texture')` 渲染。
- 路由守卫：页面声明 `definePageMeta({ auth: 'required' })` 后，未登录访问会被全局中间件重定向到
  `/?auth=login&redirect=<原路径>`；`/login`、`/register` 由中间件改写为首页的登录/注册深链。
- 登录或注册成功后跳回 `redirect`，默认 `/dashboard`；`redirect` 只接受站内路径（以 `/` 开头且不以 `//` 开头）。
- 其他弹窗由页面用本地 `ref` 控制；删除、解绑、退出等危险操作统一用 `useDialog().warning({...})` 二次确认。

## 6. 页面与弹窗清单

| 路由 | 页面 | 访问 | 布局 | 阶段 |
| --- | --- | --- | --- | --- |
| `/` | 首页：hero、最新皮肤、启动器指引 | 公开 | `public` | 3 |
| `/skinlib` | 皮肤库：筛选、搜索、分页 | 公开 | `public` | 3 |
| `/dashboard` | 主页（登录后）：概览、当前角色、快捷入口 | 登录 | `console` | 4 |
| `/closet` | 衣柜 | 登录 | `console` | 4 |
| `/characters` | 角色管理 | 登录 | `console` | 5 |
| `/account` | 账户设置（标签页） | 登录 | `console` | 6 |
| `/oauth/callback` | OAuth 中转，只展示状态 | 公开 | 无 | 2 |
| `[...slug]` | 404 页面 | 公开 | `public` | 1 |

弹窗：

| 弹窗 | 触发方式 | 说明 |
| --- | --- | --- |
| 登录（含通行密钥登录）、注册、TOTP 二次验证 | `?auth=login` / `?auth=register` | 全局，query 驱动 |
| 材质详情 + 3D 预览 | `?texture=<id>` | 全局，query 驱动 |
| 上传材质 | 衣柜、皮肤库内触发 | 局部组件 |
| 衣柜条目重命名 | 衣柜内触发 | 局部组件 |
| 新建角色、重命名角色 | 角色页内触发 | 局部组件 |
| 为角色更换皮肤或披风 | 角色页内触发，从衣柜选择 | 局部组件 |
| 修改密码、修改昵称 | 账户设置内触发 | 局部组件 |
| 启用或停用 TOTP、重新生成备用码 | 账户设置内触发 | 局部组件 |
| 添加通行密钥 | 账户设置内触发 | 局部组件 |
| 绑定 Mojang 账号、绑定或解绑第三方登录 | 账户设置内触发 | 局部组件 |

流程规则：

- 未登录访问受保护路由：重定向到 `/?auth=login&redirect=<原始 fullPath>`。
- 登录或注册成功：跳转到清洗后的 `redirect`，默认 `/dashboard`。
- `redirect` 只接受站内路径（以 `/` 开头且不以 `//` 开头）。
- 核心闭环：上传或收藏材质 → 进入衣柜 → 应用到角色 → Minecraft 客户端看到新皮肤。

## 7. 工程约定

### 7.1 主题与样式

- `frontend/app/theme/tokens.ts` 导出 `lightOverrides`、`darkOverrides`，是 Naive UI 的唯一主题来源。
- `frontend/app/assets/css/foxfire.css` 定义 `--fx-*` 变量，`[data-theme='dark']` 切换深色值。
- 主题和语言只由 `usePreferencesStore()` 管理，不使用 `@bg-dev/nuxt-naiveui` 自带的颜色模式。

工具类：

| 类名 | 作用 |
| --- | --- |
| `.fx-mono` | 等宽字体 + 等宽数字，用于数字、UUID、哈希 |
| `.fx-muted` | 次要文字颜色 |
| `.fx-pixel-rule` | 主色像素阶梯分隔线，只作点缀 |
| `.fx-page` | 内容容器：最大宽度 1200px，居中，左右自适应留白 |
| `.fx-grid` | 响应式卡片网格：`repeat(auto-fill, minmax(240px, 1fr))` |
| `.fx-card` | 卡片表面：14px 圆角、1px `--fx-line` 边框、轻阴影 |

### 7.2 i18n

- 新文案按功能拆分为 `frontend/i18n/locales/foxfire/<feature>.<locale>.json`，
  在 `frontend/i18n/i18n.config.ts` 中挂载到 `foxfire.<feature>`。
- 现有功能：`shell`、`common`、`auth`、`library`、`dashboard`、`closet`、`characters`、`account`、`passkey`。
- 旧语言包 `frontend/i18n/locales/zh-CN.json` 与 `frontend/i18n/locales/en.json` 已清空，
  仅保留给 `i18n.config.ts` 合并。
- 模板中只写 `t('foxfire.<feature>.key')`，不出现硬编码文案；中文文案为准，英文为自然翻译。

### 7.3 代码约定

- 功能代码按功能域放在 `frontend/app/components/foxfire/<feature>/`，页面
  （`frontend/app/pages/`）只负责取数与编排；全局弹窗由 `GlobalModals.vue` 挂载。
- `<script setup lang="ts">`，应用代码显式 import（例如 `import { useModalQuery } from '~/composables/useModalQuery'`）。
- 组件类名以 `fx-` 开头，使用块__元素写法；样式用 scoped CSS + `--fx-*` 变量。
- 图标使用内联 SVG（`currentColor`，1.75 描边），不引入图标库。
- Naive UI 的 `NLayoutSider` 必须放在 `NLayout` 内，否则会报 `n-layout` 注入警告；控制台侧栏因此使用原生 `<aside>` + 自绘折叠按钮。
- 页面内操作需要登录时调用 `useRequireLogin().ensureLogin()`：已登录返回 `true`，否则跳转登录并返回 `false`。
- 资源地址统一走 `useAssetUrl()`：`texture(hash)` 生成材质图地址，`resolve(path)` 处理绝对地址与根相对路径，
  后端在另一个域名时自动补全来源。

### 7.4 验证命令

在 `frontend/` 下执行：

```bash
pnpm exec nuxt prepare
pnpm exec eslint . --max-warnings 0
pnpm exec vue-tsc --noEmit -p .nuxt/tsconfig.app.json
```
