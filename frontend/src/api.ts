import { emailError, vaultNameError } from './validation';

export interface Account { id: string; email: string }
export interface Vault { id: string; name: string; createdAt: string }
export interface VaultPage { items: Vault[]; nextCursor: string | null }
export interface Credentials { email: string; password: string }
interface Csrf { token: string; headerName: string }
type SessionChange = 'signed-in' | 'signed-out';
type Guard<T> = (value: unknown) => value is T;

const TIMEOUT_MS = 10_000;
const MAX_RESPONSE_BYTES = 262_144;
const UUID = /^[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}$/i;
const UTC_TIMESTAMP = /^\d{4}-(?:0[1-9]|1[0-2])-(?:0[1-9]|[12]\d|3[01])T(?:[01]\d|2[0-3]):[0-5]\d:[0-5]\d(?:\.\d{1,9})?Z$/;
const isRecord = (value: unknown): value is Record<string, unknown> => typeof value === 'object' && value !== null && !Array.isArray(value);
const isText = (value: unknown, max: number): value is string => typeof value === 'string' && value.length > 0 && value.length <= max;
const isUuid = (value: unknown): value is string => typeof value === 'string' && UUID.test(value);
function isUtcTimestamp(value: unknown): value is string {
  if (typeof value !== 'string' || !UTC_TIMESTAMP.test(value)) return false;
  const timestamp = Date.parse(value);
  return Number.isFinite(timestamp) && new Date(timestamp).toISOString().slice(0, 19) === value.slice(0, 19);
}
const isAccount: Guard<Account> = (value): value is Account => isRecord(value) && isUuid(value.id) && isText(value.email, 254) && emailError(value.email) === null;
const isVault: Guard<Vault> = (value): value is Vault => isRecord(value)
  && isUuid(value.id) && typeof value.name === 'string' && vaultNameError(value.name) === null
  && isUtcTimestamp(value.createdAt);
const isPage: Guard<VaultPage> = (value): value is VaultPage => isRecord(value)
  && Array.isArray(value.items) && value.items.length <= 20 && value.items.every(isVault)
  && new Set(value.items.map((item) => item.id)).size === value.items.length
  && (value.nextCursor === null || isText(value.nextCursor, 2048));
const isCsrf: Guard<Csrf> = (value): value is Csrf => isRecord(value)
  && isText(value.token, 4096) && !/[\r\n]/.test(value.token)
  && isText(value.headerName, 64) && /^X-[A-Za-z0-9-]+$/i.test(value.headerName);
const isEmpty: Guard<undefined> = (value): value is undefined => value === undefined;

export class ApiError extends Error {
  constructor(
    message: string,
    readonly code: string,
    readonly status = 0,
    readonly correlationId: string | null = null,
    readonly sessionChange: SessionChange | null = null,
    options?: ErrorOptions,
  ) {
    super(message, options);
    this.name = 'ApiError';
  }
}

const invalidResponse = () => new ApiError('The server returned an unexpected response. Please try again.', 'INVALID_RESPONSE');
const safeMessages: Record<number, string> = {
  400: 'Please check your entries and try again.',
  401: 'Your session has expired. Please sign in again.',
  403: 'This request could not be authorized. Please try again to refresh your security token.',
  404: 'This item could not be found. Refresh your vaults and try again.',
  409: 'There is a conflict with an existing account or request. Check your details before trying again.',
  413: 'This request is too large. Shorten your entries and try again.',
  429: 'Too many requests. Please wait a moment before trying again.',
  503: 'The service is temporarily unavailable. Please try again shortly.',
};
export function errorMessage(error: unknown): string {
  if (!(error instanceof ApiError)) return 'Something unexpected happened. Please try again.';
  return error.correlationId ? `${error.message} Reference: ${error.correlationId}` : error.message;
}
export const wasCancelled = (error: unknown): boolean => error instanceof ApiError && error.code === 'CANCELLED';

/** A single app-owned client. Session cookies are browser-managed; CSRF stays in memory only. */
export class ApiClient {
  private csrf: Csrf | null = null;

  me(signal?: AbortSignal): Promise<Account> {
    return this.request('/auth/me', 'GET', 200, isAccount, undefined, {}, signal);
  }
  register(credentials: Credentials, signal?: AbortSignal): Promise<Account> {
    return this.mutate('/auth/register', credentials, 201, isAccount, {}, signal);
  }
  async login(credentials: Credentials, signal?: AbortSignal): Promise<Account> {
    const account = await this.mutate('/auth/login', credentials, 200, isAccount, {}, signal);
    await this.rotateCsrf('signed-in', signal);
    return account;
  }
  async logout(signal?: AbortSignal): Promise<void> {
    await this.mutate('/auth/logout', undefined, 204, isEmpty, {}, signal);
    await this.rotateCsrf('signed-out', signal);
  }
  listVaults(cursor?: string, signal?: AbortSignal): Promise<VaultPage> {
    if (cursor !== undefined && (!cursor || cursor.length > 2048)) return Promise.reject(invalidResponse());
    const query = cursor ? `&cursor=${encodeURIComponent(cursor)}` : '';
    return this.request(`/vaults?limit=20${query}`, 'GET', 200, isPage, undefined, {}, signal);
  }
  getVault(id: string, signal?: AbortSignal): Promise<Vault> {
    return this.request(`/vaults/${encodeURIComponent(id)}`, 'GET', 200, isVault, undefined, {}, signal);
  }
  createVault(name: string, key: string, signal?: AbortSignal): Promise<Vault> {
    return this.mutate('/vaults', { name }, 201, isVault, { 'Idempotency-Key': key }, signal);
  }
  private async rotateCsrf(change: SessionChange, signal?: AbortSignal): Promise<void> {
    this.csrf = null;
    try {
      await this.getCsrf(signal);
    } catch (cause) {
      if (wasCancelled(cause)) throw cause;
      const message = change === 'signed-in'
        ? 'Sign-in completed, but the security token could not be refreshed. Checking your session again.'
        : 'You are signed out, but the security token could not be refreshed. Try signing in again when the connection returns.';
      throw new ApiError(message, 'CSRF_REFRESH', 0, null, change, { cause });
    }
  }
  private async getCsrf(signal?: AbortSignal): Promise<Csrf> {
    if (this.csrf) return this.csrf;
    const token = await this.request('/auth/csrf', 'GET', 200, isCsrf, undefined, {}, signal);
    this.csrf = token;
    return token;
  }
  private async mutate<T>(path: string, body: unknown, status: number, guard: Guard<T>, headers: Record<string, string>, signal?: AbortSignal): Promise<T> {
    const csrf = await this.getCsrf(signal);
    return this.request(path, 'POST', status, guard, body, { ...headers, [csrf.headerName]: csrf.token }, signal);
  }
  private async readJson(response: Response): Promise<unknown> {
    if (!response.headers.get('Content-Type')?.toLowerCase().includes('application/json')) throw invalidResponse();
    const reader = response.body?.getReader();
    if (!reader) throw invalidResponse();
    const decoder = new TextDecoder();
    let text = '';
    let size = 0;
    try {
      // At least one byte per nonempty chunk; byte cap and request deadline bound this read.
      for (let chunkCount = 0; chunkCount <= MAX_RESPONSE_BYTES; chunkCount += 1) {
        const { done, value } = await reader.read();
        if (done) {
          text += decoder.decode();
          try { return JSON.parse(text) as unknown; }
          catch (cause) { throw new ApiError(invalidResponse().message, 'INVALID_RESPONSE', 0, null, null, { cause }); }
        }
        size += value.byteLength;
        if (size > MAX_RESPONSE_BYTES) {
          await reader.cancel();
          throw invalidResponse();
        }
        text += decoder.decode(value, { stream: true });
      }
      await reader.cancel();
      throw invalidResponse();
    } finally {
      reader.releaseLock();
    }
  }
  private async request<T>(path: string, method: 'GET' | 'POST', expectedStatus: number, guard: Guard<T>, body: unknown, headers: Record<string, string>, signal?: AbortSignal): Promise<T> {
    const controller = new AbortController();
    let timedOut = false;
    const cancel = () => controller.abort();
    signal?.addEventListener('abort', cancel, { once: true });
    if (signal?.aborted) controller.abort();
    const timer = setTimeout(() => { timedOut = true; controller.abort(); }, TIMEOUT_MS);
    try {
      const response = await fetch(`/api/v1${path}`, {
        method, credentials: 'same-origin', cache: 'no-store', redirect: 'error',
        signal: controller.signal,
        headers: { Accept: 'application/json', ...(body !== undefined ? { 'Content-Type': 'application/json' } : {}), ...headers },
        ...(body !== undefined ? { body: JSON.stringify(body) } : {}),
      });
      if (!response.ok) {
        if (response.status === 401 || response.status === 403) this.csrf = null;
        let envelope: unknown;
        try { envelope = await this.readJson(response); }
        catch (cause) {
          if (!(cause instanceof ApiError && cause.code === 'INVALID_RESPONSE')) throw cause;
          // Even a malformed error body must retain HTTP auth/error semantics.
          envelope = null;
        }
        const correlationId = isRecord(envelope) && isText(envelope.correlationId, 128) && /^[A-Za-z0-9._:-]+$/.test(envelope.correlationId) ? envelope.correlationId : null;
        const code = isRecord(envelope) && isText(envelope.errorCode, 80) && /^[A-Z0-9_]+$/.test(envelope.errorCode) ? envelope.errorCode : 'HTTP_ERROR';
        const message = path === '/auth/login' && response.status === 401
          ? 'The email or password was not recognized. Please try again.'
          : safeMessages[response.status] ?? 'The request could not be completed. Please try again.';
        throw new ApiError(message, code, response.status, correlationId);
      }
      if (response.status !== expectedStatus) throw invalidResponse();
      const value: unknown = expectedStatus === 204 ? undefined : await this.readJson(response);
      if (!guard(value)) throw invalidResponse();
      return value;
    } catch (cause) {
      if (timedOut) throw new ApiError('The request timed out. Check your connection and try again.', 'TIMEOUT', 0, null, null, { cause });
      if (signal?.aborted) throw new ApiError('The request was cancelled.', 'CANCELLED', 0, null, null, { cause });
      if (cause instanceof ApiError) throw cause;
      throw new ApiError('Could not reach the service. Check your connection and try again.', 'NETWORK', 0, null, null, { cause });
    } finally {
      clearTimeout(timer);
      signal?.removeEventListener('abort', cancel);
    }
  }
}
