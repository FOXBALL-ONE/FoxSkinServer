import {computed, ref} from "vue";
import {requestPasskey, webAuthnErrorKey} from "~/composables/useWebAuthn";
import type {PasskeyAttestationFields, PasskeyCreationOptions, PasskeyRecord, PasskeyRequestOptions} from "~/types/webauthn";

const AVATAR_VERSION_KEY = "foxskin_avatar_version";

interface AuthTokens {
    access_token: string;
    refresh_token?: string;
    expires_in: number;
}

export interface TotpChallenge {
    requires_totp: true;
    challenge_token: string;
    expires_in: number;
}

export interface TotpStatus {
    enabled: boolean;
    confirmed_at: string | null;
    remaining_backup_codes: number;
}

export interface TotpSetup {
    otpauth_uri: string;
    secret: string;
}

export interface AuthUser {
    user_id: number;
    email: string;
    username: string;
    nickname: string;
    permission: number;
    verified: boolean;
}

/** 个人中心展示用的完整资料，来自 GET /api/users/me。 */
export interface AccountProfile {
    user_id: number;
    email: string;
    username: string;
    nickname: string;
    locale: string | null;
    /** 头像引用的文件主键，为空表示用首字母头像。 */
    avatar_file_id: string | null;
    /** 公开头像端点 /avatar/{uid}，为 null 时前端回退到首字母。 */
    avatar_url: string | null;
    score: number;
    permission: number;
    verified: boolean;
    is_dark_mode: boolean;
    ip: string;
    last_sign_at: string;
    register_at: string;
}

/** 第三方登录提供商（OAuth/OIDC 扩展组件）暴露给前端的形态。 */
export interface OAuthProviderInfo {
    id: string;
    display_name: string;
}

/** 当前用户的一条第三方账号绑定。 */
export interface UserConnectionInfo {
    provider: string;
    open_id: string;
    nickname: string;
    avatar_url: string | null;
    created_at: string;
}

function errorMessage(error: unknown): string {
    const value = error as {
        statusMessage?: string;
        data?: { message?: string; statusMessage?: string };
        message?: string;
    };
    return value.data?.message || value.data?.statusMessage || value.statusMessage || value.message || "登录失败，请稍后再试";
}

export const useAuthStore = defineStore("auth", () => {
    const accessToken = useCookie<string | null>("foxskin_access_token", {
        maxAge: 60 * 60 * 24 * 7,
        sameSite: "lax",
        path: "/",
    });
    const user = ref<AuthUser | null>(null);
    const profile = ref<AccountProfile | null>(null);
    const loading = ref(false);
    const hydrated = ref(false);
    const lastError = ref<string | null>(null);
    /**
     * 通行密钥在浏览器环节失败（用户取消、认证器不可用等）时的文案键。
     * 这些原因不是后端消息，需要由调用方用 t() 翻译；此时 lastError 为空。
     */
    const lastErrorKey = ref<string | null>(null);
    const totpChallenge = ref<TotpChallenge | null>(null);
    /** 已启用的第三方登录提供商；未配置任何提供商时为空数组，登录页随之隐藏入口。 */
    const oauthProviders = ref<OAuthProviderInfo[]>([]);
    /** 当前用户的第三方账号绑定列表。 */
    const connections = ref<UserConnectionInfo[]>([]);
    /** 头像地址的缓存版本；上传或移除头像后自增，让图片地址变化以绕过 /avatar/{uid} 的 5 分钟公共缓存。 */
    const avatarVersion = ref(0);
    const http = useHttp();

    const isAuthenticated = computed(() => Boolean(accessToken.value));
    const isAdmin = computed(() => (user.value?.permission ?? 0) >= 1);
    /** 当前头像地址；版本号大于 0 时带上 ?v=，浏览器才会重新取图。 */
    const avatarUrl = computed(() => {
        const url = profile.value?.avatar_url;
        if (!url) return null;
        return avatarVersion.value ? `${url}?v=${avatarVersion.value}` : url;
    });

    async function login(username: string, password: string) {
        loading.value = true;
        lastError.value = null;
        try {
            const result = await http.post<AuthTokens | TotpChallenge, { username: string; password: string }>("/auth/login", {username, password}, {businessErrorStatuses: [401]});
            if ("requires_totp" in result && result.requires_totp) {
                totpChallenge.value = result;
                return false;
            }
            const tokens = result as AuthTokens;
            accessToken.value = tokens.access_token;
            await loadCurrentUser();
            return true;
        } catch (error: unknown) {
            lastError.value = errorMessage(error);
            return false;
        } finally {
            loading.value = false;
        }
    }

    /** 登录端点把用户名和邮箱作为两个独立参数接收，这里按输入形态选择其中一个。 */
    async function loginWithIdentifier(identifier: string, password: string) {
        const isEmail = /^[^@\s]+@[^@\s]+\.[^@\s]+$/.test(identifier);
        loading.value = true;
        lastError.value = null;
        try {
            const result = await http.post<AuthTokens | TotpChallenge, { username?: string; email?: string; password: string }>(
                "/auth/login",
                isEmail ? {email: identifier, password} : {username: identifier, password},
                {businessErrorStatuses: [401]},
            );
            if ("requires_totp" in result && result.requires_totp) {
                totpChallenge.value = result;
                return false;
            }
            const tokens = result as AuthTokens;
            accessToken.value = tokens.access_token;
            await loadCurrentUser();
            return true;
        } catch (error: unknown) {
            lastError.value = errorMessage(error);
            return false;
        } finally {
            loading.value = false;
        }
    }

    /** 通行密钥登录：取挑战 → 浏览器完成验证 → 提交断言；启用了两步验证的账号会进入二次验证步骤。 */
    async function loginWithPasskey() {
        loading.value = true;
        lastError.value = null;
        lastErrorKey.value = null;
        try {
            // 这两个接口都是公开的登录入口：400、401 是业务错误，不能当成会话失效去刷新或清理登录态。
            // 这个接口没有入参，仍然发送空的表单体，保证请求头是契约约定的表单类型。
            const options = await http.post<{ challenge_id: string; public_key: PasskeyRequestOptions }, URLSearchParams>("/auth/login/passkey/options", formBody({}), {businessErrorStatuses: [400, 401]});
            const assertion = await requestPasskey(options.challenge_id, options.public_key);
            const result = await http.post<AuthTokens | TotpChallenge, URLSearchParams>("/auth/login/passkey/verify", formBody(assertion), {businessErrorStatuses: [400, 401]});
            if ("requires_totp" in result && result.requires_totp) {
                totpChallenge.value = result;
                return false;
            }
            const tokens = result as AuthTokens;
            accessToken.value = tokens.access_token;
            await loadCurrentUser();
            return true;
        } catch (error: unknown) {
            lastErrorKey.value = webAuthnErrorKey(error);
            if (lastErrorKey.value === null) lastError.value = errorMessage(error);
            return false;
        } finally {
            loading.value = false;
        }
    }

    async function verifyTotp(code: string) {
        if (!totpChallenge.value) return false;
        loading.value = true;
        lastError.value = null;
        try {
            const tokens = await http.post<AuthTokens, { challenge_token: string; code: string }>("/auth/login/totp", {
                challenge_token: totpChallenge.value.challenge_token,
                code,
            }, {businessErrorStatuses: [400, 401]});
            accessToken.value = tokens.access_token;
            totpChallenge.value = null;
            await loadCurrentUser();
            return true;
        } catch (error: unknown) {
            lastError.value = errorMessage(error);
            return false;
        } finally {
            loading.value = false;
        }
    }

    function cancelTotp() {
        totpChallenge.value = null;
        lastError.value = null;
    }

    async function loadCurrentUser() {
        if (!accessToken.value) {
            user.value = null;
            return null;
        }
        user.value = await http.get<AuthUser>("/auth/me");
        return user.value;
    }

    /**
     * 发起第三方登录/绑定：后端返回授权页地址后整页跳转过去。
     * 跳走前把当前路径带上，回调完成后能回到原位。
     */
    async function startOAuth(providerId: string, mode: "login" | "bind", redirectPath?: string, playerId?: number) {
        const params: Record<string, string> = mode === "bind" ? {mode: "bind"} : {redirect: redirectPath ?? "/dashboard"};
        if (mode === "bind" && playerId != null) params.player_id = String(playerId);
        const result = await http.get<{ authorize_url: string }>(`/auth/oauth/${providerId}/redirect`, params);
        if (import.meta.client && result.authorize_url) {
            window.location.href = result.authorize_url;
        }
    }

    /** OAuth 回调落地页调用：接管后端换到的 access token 并拉取当前用户。 */
    async function applyOAuthToken(token: string) {
        accessToken.value = token;
        hydrated.value = false;
        await loadCurrentUser();
    }

    /** 拉取启用中的第三方登录提供商列表（公开接口）。 */
    async function loadOauthProviders() {
        try {
            oauthProviders.value = await http.get<OAuthProviderInfo[]>("/auth/oauth/providers");
        } catch {
            // 提供商列表失败不阻塞登录页，按未启用处理。
            oauthProviders.value = [];
        }
    }

    /** 拉取当前用户的第三方绑定列表。 */
    async function loadConnections() {
        connections.value = await http.get<UserConnectionInfo[]>("/auth/connections");
    }

    /** 解绑第三方账号；后端会在只剩这一种登录方式时拒绝。 */
    async function unbind(providerId: string) {
        await http.delete(`/auth/connections/${providerId}`);
        await loadConnections();
    }

    /** 开放注册；成功即拿到令牌（后端已写 refresh cookie），等价于完成登录。 */
    async function register(input: { email: string; username: string; password: string; nickname?: string }) {
        loading.value = true;
        lastError.value = null;
        try {
            const tokens = await http.post<AuthTokens, { email: string; username: string; password: string; nickname?: string }>(
                "/auth/register",
                {
                    email: input.email,
                    username: input.username,
                    password: input.password,
                    ...(input.nickname ? {nickname: input.nickname} : {}),
                },
            );
            accessToken.value = tokens.access_token;
            await loadCurrentUser();
            return true;
        } catch (error: unknown) {
            lastError.value = errorMessage(error);
            return false;
        } finally {
            loading.value = false;
        }
    }

    async function hydrate() {
        if (hydrated.value) return user.value;
        hydrated.value = true;
        // 上传或移除头像后刷新页面会丢失内存中的版本号，这里从 localStorage 读回，避免继续显示旧缓存的头像。
        if (import.meta.client) {
            const storedVersion = Number(localStorage.getItem(AVATAR_VERSION_KEY));
            if (Number.isFinite(storedVersion) && storedVersion > avatarVersion.value) avatarVersion.value = storedVersion;
        }
        if (!accessToken.value) return null;
        try {
            return await loadCurrentUser();
        } catch {
            user.value = null;
            return null;
        }
    }

    async function logout() {
        try {
            await http.post("/auth/logout");
        } catch {
            // The local session must still be cleared if the server is unavailable.
        } finally {
            accessToken.value = null;
            user.value = null;
            profile.value = null;
            totpChallenge.value = null;
            hydrated.value = true;
        }
    }

    /** 读取当前用户的完整资料。 */
    async function loadProfile() {
        if (!accessToken.value) {
            profile.value = null;
            return null;
        }
        try {
            profile.value = await http.get<AccountProfile>("/users/me");
            return profile.value;
        } catch (error: unknown) {
            lastError.value = errorMessage(error);
            return null;
        }
    }

    async function loadTotp() {
        return await http.get<TotpStatus>("/users/me/totp");
    }

    async function setupTotp(currentPassword: string) {
        return await http.post<TotpSetup, { current_password: string }>("/users/me/totp/setup", {current_password: currentPassword});
    }

    async function confirmTotp(currentPassword: string, code: string) {
        return await http.post<{ enabled: boolean; backup_codes: string[] }, { current_password: string; code: string }>(
            "/users/me/totp/confirm",
            {current_password: currentPassword, code},
        );
    }

    async function disableTotp(currentPassword: string, code: string) {
        return await http.post<{ enabled: boolean }, { current_password: string; code: string }>(
            "/users/me/totp/disable",
            {current_password: currentPassword, code},
        );
    }

    async function regenerateTotpBackupCodes(currentPassword: string, code: string) {
        return await http.post<{ backup_codes: string[] }, { current_password: string; code: string }>(
            "/users/me/totp/backup-codes/regenerate",
            {current_password: currentPassword, code},
        );
    }

    async function loadPasskeys() {
        return await http.get<PasskeyRecord[]>("/users/me/passkeys");
    }

    /** 取通行密钥的注册参数；账号启用两步验证时必须带上验证码。 */
    async function requestPasskeyRegistration(input: { current_password: string; code?: string; name?: string }) {
        return await http.post<{ challenge_id: string; public_key: PasskeyCreationOptions }, URLSearchParams>(
            "/users/me/passkeys/options",
            formBody({current_password: input.current_password, code: input.code, name: input.name}),
        );
    }

    async function verifyPasskeyRegistration(input: PasskeyAttestationFields & { name?: string }) {
        return await http.post<PasskeyRecord, URLSearchParams>(
            "/users/me/passkeys/verify",
            formBody({
                challenge_id: input.challenge_id,
                credential_id: input.credential_id,
                client_data_json: input.client_data_json,
                attestation_object: input.attestation_object,
                authenticator_data: input.authenticator_data,
                transports: input.transports,
                name: input.name,
            }),
        );
    }

    async function removePasskey(id: number) {
        return await http.delete<{ removed: boolean }>(`/users/me/passkeys/${id}`);
    }

    /** 把 snake_case 字段整理成表单体；值为 undefined 的字段不发送。 */
    function formBody(fields: object): URLSearchParams {
        const body = new URLSearchParams();
        for (const [name, value] of Object.entries(fields)) {
            if (typeof value === "string") body.set(name, value);
        }
        return body;
    }

    /** 更新资料；成功后同步 user 上的昵称，让顶栏展示立刻跟上。 */
    async function updateProfile(input: { nickname?: string; locale?: string; is_dark_mode?: boolean }) {
        loading.value = true;
        lastError.value = null;
        try {
            const params: Record<string, string> = {};
            if (input.nickname !== undefined) params.nickname = input.nickname;
            if (input.locale !== undefined) params.locale = input.locale;
            if (input.is_dark_mode !== undefined) params.is_dark_mode = String(input.is_dark_mode);
            profile.value = await http.patch<AccountProfile>("/users/me", params);
            if (user.value) user.value = {...user.value, nickname: profile.value.nickname};
            return true;
        } catch (error: unknown) {
            lastError.value = errorMessage(error);
            return false;
        } finally {
            loading.value = false;
        }
    }

    /** 修改密码。成功后后端会吊销该用户全部 token，调用方需要清理本地会话并重新登录。 */
    async function changePassword(currentPassword: string, newPassword: string) {
        loading.value = true;
        lastError.value = null;
        try {
            await http.post("/users/me/password", {
                current_password: currentPassword,
                new_password: newPassword,
            });
            return true;
        } catch (error: unknown) {
            lastError.value = errorMessage(error);
            return false;
        } finally {
            loading.value = false;
        }
    }

    /** 上传并替换头像；后端沿用文件那套存储，头像字段存的是 file_metadata 主键。 */
    async function uploadAvatar(file: File) {
        const body = new FormData();
        body.append("file", file);
        const result = await http.post<{ avatar_file_id: string; avatar_url: string }>("/users/me/avatar", body);
        if (profile.value) {
            profile.value = {...profile.value, avatar_file_id: result.avatar_file_id, avatar_url: result.avatar_url};
        }
        bumpAvatarVersion();
        return result;
    }

    /** 移除头像，回到首字母头像。 */
    async function removeAvatar() {
        await http.delete("/users/me/avatar");
        if (profile.value) {
            profile.value = {...profile.value, avatar_file_id: null, avatar_url: null};
        }
        bumpAvatarVersion();
    }

    function bumpAvatarVersion() {
        avatarVersion.value += 1;
        if (import.meta.client) localStorage.setItem(AVATAR_VERSION_KEY, String(avatarVersion.value));
    }

    function clearError() {
        lastError.value = null;
        lastErrorKey.value = null;
    }

    return {
        accessToken,
        user,
        profile,
        loading,
        hydrated,
        lastError,
        lastErrorKey,
        totpChallenge,
        oauthProviders,
        connections,
        avatarVersion,
        avatarUrl,
        isAuthenticated,
        isAdmin,
        login,
        loginWithIdentifier,
        loginWithPasskey,
        verifyTotp,
        cancelTotp,
        register,
        startOAuth,
        applyOAuthToken,
        loadOauthProviders,
        loadConnections,
        unbind,
        loadCurrentUser,
        loadProfile,
        loadTotp,
        setupTotp,
        confirmTotp,
        disableTotp,
        regenerateTotpBackupCodes,
        loadPasskeys,
        requestPasskeyRegistration,
        verifyPasskeyRegistration,
        removePasskey,
        updateProfile,
        changePassword,
        uploadAvatar,
        removeAvatar,
        hydrate,
        logout,
        clearError,
    };
});
