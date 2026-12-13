# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

Project conventions (commit language, controller style, private functions, migrations, date/time) live in
`AGENTS.md`. Read it before changing backend code or writing commits; this file does not repeat it.

## Repository Layout

- `src/` — Spring Boot backend (Kotlin), built with the root Gradle project.
- `frontend/` — user-facing Nuxt app (pnpm).
- `adminFrontend/` — admin Nuxt app (pnpm). Currently only the default Nuxt `app.vue` scaffold.
- `docs/` — design docs: `mixed-authentication-design.md`, `oauth-extension.md`,
  `totp-authentication-design.md`, `blessing-skin-mc-login-flow.md`, `hmcl-microsoft-login-profile.md`,
  `DESIGN_SYSTEM.md`. Read the relevant one before touching auth or UI.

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
pnpm exec nuxt typecheck   # vue-tsc over the app and server configs
pnpm exec eslint .   # lint via @nuxt/eslint; there is no lint script
```

## Backend Architecture

Stack: Kotlin 2.3, Spring Boot 4.1 (webmvc, security, data-jpa, jdbc, data-redis, mail, restclient,
validation, actuator), Jackson 3 (`tools.jackson`), PostgreSQL, Redis, GraalVM native plugin.

Base package `top.foxball.foxskinserver`:

- `controller/` — public and user endpoints; `controller/admin/` — admin-only endpoints.
  `YggdrasilController` implements the Yggdrasil (authlib-injector) protocol for Minecraft clients.
- `service/` — business logic, with `service/impl/` and `service/oauth/` (OAuth/OIDC/QQ/SSO providers).
- `repository/` + `entity/jdbc/` — persistence (users, players, textures, capes, closets, TOTP,
  OAuth connections, Mojang bindings, options, notifications, reports, Minecraft servers).
- `security/` — `JwtAuthenticationFilter`, `JwtService`, Redis-backed stores (refresh tokens,
  access-token revocation, OAuth state, Yggdrasil tokens) and rate limiters (TOTP login, Yggdrasil).
- `config/` — `SecurityConfig` plus typed `*Properties` classes bound from `application.yaml`.
- `shared/` — `Response` / `ResponseBuilder`: the standard JSON envelope every non-Yggdrasil endpoint returns.
- `handler/` — `BusinessException` and `GlobalExceptionHandler` map errors to the envelope;
  `YggdrasilException` produces Yggdrasil-format errors instead.

Configuration is `src/main/resources/application.yaml`, driven by environment variables with defaults
(`DB_URL`, Redis, `MOJANG_*`, `YGGDRASIL_*`, `FOXSKIN_OAUTH_*`, `FILE_BASE_URL`, ...). The server port comes
from `SERVER_PORT` in the root `.env` (currently 4171). Some keys and the default DB name still use the
legacy `shopmall` prefix; keep them consistent with the `*Properties` classes when editing.

Authentication combines password login, optional TOTP second factor, OAuth/enterprise SSO (binding to
existing accounts by username/email), JWT access + refresh tokens, and Mojang identity binding. See the
`docs/` design files for the flows.

## Frontend Architecture

`frontend/` uses Nuxt with Naive UI (auto-imported via `unplugin-vue-components` + `NaiveUiResolver`),
Pinia stores (`app/stores`), `@nuxtjs/i18n` (`i18n/`), Tailwind, and dayjs.

- HTTP goes through `app/composables/useHttp.ts`; the API base is `runtimeConfig.public.apiBase`
  (`NUXT_PUBLIC_API_BASE`, default `/api`).
- In dev, Nitro `devProxy` forwards `/api`, `/textures`, `/avatar` to the backend. devProxy strips the
  matched prefix, so each target URL must include the prefix again (e.g. `http://127.0.0.1:4171/api`).
  Overrides: `NUXT_DEV_API_TARGET`, `NUXT_DEV_TEXTURE_TARGET`, `NUXT_DEV_AVATAR_TARGET`.
- Theme is written to `<html data-theme>` during SSR in `app.vue` via a `computed` passed to `useHead`.
- Footer ICP filing text/link: `NUXT_PUBLIC_ICP_TEXT`, `NUXT_PUBLIC_ICP_URL`.
