# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

Project conventions (commit language, controller style, private functions, migrations, date/time) live in
`AGENTS.md`. Read it before changing backend code or writing commits; this file does not repeat it.

## Repository Layout

- `src/` — Spring Boot backend (Kotlin), built with the root Gradle project.
- `frontend/` — user-facing Nuxt app (pnpm).
- `adminFrontend/` — admin Nuxt app (pnpm). Currently only the default Nuxt `app.vue` scaffold.
- `docs/` — design docs: `mixed-authentication-design.md`, `oauth-extension.md`,
  `totp-authentication-design.md`, `passkey-authentication-design.md`, `blessing-skin-mc-login-flow.md`,
  `hmcl-microsoft-login-profile.md`, `DESIGN_SYSTEM.md`. Read the relevant one before touching auth or UI.

## Commands

Backend (repository root, Gradle wrapper, Java 25 toolchain):

```bash
./gradlew bootRun                 # run the server
./gradlew build                   # compile + test
./gradlew test                    # all tests
./gradlew test --tests "top.foxball.foxskinserver.YggdrasilServiceTest"          # one test class
./gradlew test --tests "top.foxball.foxskinserver.YggdrasilServiceTest.someTest" # one test method
```

Frontends (run inside `frontend/` or `adminFrontend/`):

```bash
pnpm install
pnpm dev        # frontend dev server listens on port 7048
pnpm build
pnpm exec nuxt prepare
pnpm exec eslint . --max-warnings 0
pnpm exec vue-tsc --noEmit -p .nuxt/tsconfig.app.json
```

## Backend Architecture

Stack: Kotlin 2.3, Spring Boot 4.1 (webmvc, security, data-jpa, jdbc, data-redis, mail, restclient,
validation, actuator), Jackson 3 (`tools.jackson`), PostgreSQL, Redis, GraalVM native plugin.

Base package `top.foxball.foxskinserver`:

- `controller/` — public and user endpoints; `controller/admin/` — admin-only endpoints.
  `YggdrasilController` implements the Yggdrasil (authlib-injector) protocol for Minecraft clients.
- `service/` — business logic, with `service/impl/` and `service/oauth/` (OAuth/OIDC/QQ/SSO providers).
- `repository/` + `entity/jdbc/` — persistence (users, players, textures, capes, closets, TOTP,
  passkeys, OAuth connections, Mojang bindings, options, notifications, reports, Minecraft servers).
- `security/` — `JwtAuthenticationFilter`, `JwtService`, Redis-backed stores (refresh tokens, passkey challenges,
  access-token revocation, OAuth state, Yggdrasil tokens) and rate limiters (TOTP login, Yggdrasil).
- `config/` — `SecurityConfig` plus typed `*Properties` classes bound from `application.yaml`.
- `shared/` — `Response` / `ResponseBuilder`: the standard JSON envelope every non-Yggdrasil endpoint returns.
- `handler/` — `BusinessException` and `GlobalExceptionHandler` map errors to the envelope;
  `YggdrasilException` produces Yggdrasil-format errors instead.

Configuration is `src/main/resources/application.yaml`, driven by environment variables with defaults
(`DB_URL`, Redis, `MOJANG_*`, `YGGDRASIL_*`, `FOXSKIN_OAUTH_*`, `WEB_AUTHN_*`, `FILE_BASE_URL`, ...). The server port comes
from `SERVER_PORT` in the root `.env` (currently 4171). Some keys and the default DB name still use the
legacy `shopmall` prefix; keep them consistent with the `*Properties` classes when editing.
`WEB_AUTHN_*` configures the passkey relying party (`rp-id`, `origins`, challenge TTL, per-user limit); passkeys
only work when the site is reached through a domain or `localhost`, not an IP address.

Authentication combines password login, passkey (WebAuthn) login verified with webauthn4j, optional TOTP second
factor, OAuth/enterprise SSO (binding to existing accounts by username/email), JWT access + refresh tokens, and
Mojang identity binding. See the `docs/` design files for the flows.

## Frontend Architecture

`frontend/` uses Nuxt with Naive UI (auto-imported via `unplugin-vue-components` + `NaiveUiResolver`),
Pinia stores (`app/stores`), `@nuxtjs/i18n` (`i18n/`), Tailwind, and dayjs.

- Pages live in `app/pages`. `/`, `/skinlib` and the 404 catch-all use `app/layouts/public.vue`;
  `/dashboard`, `/closet`, `/characters` and `/account` use `app/layouts/console.vue` and declare
  `auth: 'required'`; `/oauth/callback` sets `layout: false`.
- Feature code lives in `app/components/foxfire/<feature>/` (`account`, `auth`, `character`, `closet`,
  `hosts`, `shell`, `texture`, `viewer`). `GlobalModals.vue` mounts `AuthModalHost` and `TextureModalHost`.
- Login and register open through `?auth=login|register`; the texture detail modal opens through
  `?texture=<id>`. Both are read with `useModalQuery`.
- All copy lives in `i18n/locales/foxfire/<feature>.<locale>.json` and is mounted as `foxfire.<feature>`
  in `i18n/i18n.config.ts`; the legacy `i18n/locales/zh-CN.json` and `en.json` are empty.
- HTTP goes through `app/composables/useHttp.ts`; the API base is `runtimeConfig.public.apiBase`
  (`NUXT_PUBLIC_API_BASE`, default `/api`).
- In dev, Nitro `devProxy` forwards `/api`, `/textures`, `/avatar` to the backend. devProxy strips the
  matched prefix, so each target URL must include the prefix again (e.g. `http://127.0.0.1:4171/api`).
  Overrides: `NUXT_DEV_API_TARGET`, `NUXT_DEV_TEXTURE_TARGET`, `NUXT_DEV_AVATAR_TARGET`.
- Theme is written to `<html data-theme>` during SSR in `app.vue` via a `computed` passed to `useHead`.
- Footer ICP filing text/link: `NUXT_PUBLIC_ICP_TEXT`, `NUXT_PUBLIC_ICP_URL`.
