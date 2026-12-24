import { beforeEach, describe, expect, it, vi } from 'vitest';
import { ApiClient, ApiError } from '../src/api';

const account = { id: 'd6d96f33-cffa-4617-a843-6aa6a4332370', email: 'person@example.test' };
const vault = { id: 'dd8bbf62-c7bc-4e50-a216-fdc52fbd72fb', name: 'Family', createdAt: '2026-12-24T12:00:00Z' };
const json = (value: unknown, status = 200) => new Response(JSON.stringify(value), { status, headers: { 'Content-Type': 'application/json' } });
const fetchMock = vi.fn<typeof fetch>();
let api: ApiClient;
beforeEach(() => {
  vi.stubGlobal('fetch', fetchMock);
  fetchMock.mockReset();
  api = new ApiClient();
});

describe('same-origin typed API', () => {
  it('bootstraps the session with explicit credentials', async () => {
    fetchMock.mockResolvedValueOnce(json(account));
    expect(await api.me()).toEqual(account);
    expect(fetchMock).toHaveBeenCalledWith('/api/v1/auth/me', expect.objectContaining({ credentials: 'same-origin', signal: expect.any(AbortSignal) }));
  });
  it('fetches CSRF before login and rotates it afterwards', async () => {
    fetchMock.mockResolvedValueOnce(json({ token: 'first', headerName: 'X-CSRF-TOKEN' }))
      .mockResolvedValueOnce(json(account))
      .mockResolvedValueOnce(json({ token: 'rotated', headerName: 'X-CSRF-TOKEN' }))
      .mockResolvedValueOnce(json(vault, 201));
    await api.login({ email: account.email, password: 'test-password-12' });
    await api.createVault('Family', vault.id);
    expect(fetchMock.mock.calls.map(([url]) => url)).toEqual(['/api/v1/auth/csrf', '/api/v1/auth/login', '/api/v1/auth/csrf', '/api/v1/vaults']);
    expect(fetchMock.mock.calls[1]?.[1]?.headers).toEqual(expect.objectContaining({ 'X-CSRF-TOKEN': 'first' }));
    expect(fetchMock.mock.calls[3]?.[1]?.headers).toEqual(expect.objectContaining({ 'X-CSRF-TOKEN': 'rotated', 'Idempotency-Key': vault.id }));
  });
  it('registers without implicit login', async () => {
    fetchMock.mockResolvedValueOnce(json({ token: 'csrf', headerName: 'X-CSRF-TOKEN' })).mockResolvedValueOnce(json(account, 201));
    expect(await api.register({ email: account.email, password: 'test-password-12' })).toEqual(account);
    expect(fetchMock).toHaveBeenCalledTimes(2);
    expect(fetchMock.mock.calls[1]?.[0]).toBe('/api/v1/auth/register');
  });
  it('logs out and refetches a rotated anonymous CSRF token', async () => {
    fetchMock.mockResolvedValueOnce(json({ token: 'csrf', headerName: 'X-CSRF-TOKEN' }))
      .mockResolvedValueOnce(new Response(null, { status: 204 }))
      .mockResolvedValueOnce(json({ token: 'anonymous', headerName: 'X-CSRF-TOKEN' }));
    await api.logout();
    expect(fetchMock.mock.calls.map(([url]) => url)).toEqual(['/api/v1/auth/csrf', '/api/v1/auth/logout', '/api/v1/auth/csrf']);
  });
  it('URL-encodes opaque pagination cursors', async () => {
    fetchMock.mockResolvedValueOnce(json({ items: [vault], nextCursor: null }));
    expect(await api.listVaults('a+/=')).toEqual({ items: [vault], nextCursor: null });
    expect(fetchMock.mock.calls[0]?.[0]).toBe('/api/v1/vaults?limit=20&cursor=a%2B%2F%3D');
  });
  it.each([401, 403, 404, 409, 413, 429, 503])('maps HTTP %i to safe useful error with correlation reference', async (status) => {
    fetchMock.mockResolvedValueOnce(json({ status, errorCode: 'SAFE_CODE', detail: '<script>secret exception</script>', correlationId: 'ref-123' }, status));
    const error = await api.me().catch((reason: unknown) => reason);
    expect(error).toBeInstanceOf(ApiError);
    expect(error).toMatchObject({ status, correlationId: 'ref-123' });
    expect(error instanceof Error && error.message).not.toContain('script');
    expect(error instanceof Error && error.message).not.toContain('secret');
    expect(fetchMock).toHaveBeenCalledTimes(1);
  });
  it.each([null, {}, { id: 'x', email: 5 }, { id: 'not-a-uuid', email: account.email }, { id: account.id, email: '' }])('rejects malformed account shape', async (body) => {
    fetchMock.mockResolvedValueOnce(json(body));
    await expect(api.me()).rejects.toMatchObject({ code: 'INVALID_RESPONSE' });
  });
  it.each([{ items: [null], nextCursor: null }, { items: [], nextCursor: 7 }, { items: Array(101).fill(vault), nextCursor: null }])('rejects malformed or unbounded page', async (body) => {
    fetchMock.mockResolvedValueOnce(json(body));
    await expect(api.listVaults()).rejects.toMatchObject({ code: 'INVALID_RESPONSE' });
  });
  it.each([
    { ...vault, id: 'not-a-uuid' },
    { ...vault, createdAt: '2026-02-30T12:00:00Z' },
    { ...vault, createdAt: '2026-12-24T12:00:00+05:30' },
  ])('rejects invalid vault identity or UTC timestamp', async (body) => {
    fetchMock.mockResolvedValueOnce(json(body));
    await expect(api.getVault(vault.id)).rejects.toMatchObject({ code: 'INVALID_RESPONSE' });
  });
  it('rejects a response exceeding the requested page size', async () => {
    const items = Array.from({ length: 21 }, (_, index) => ({
      ...vault, id: `dd8bbf62-c7bc-4e50-a216-${String(index).padStart(12, '0')}`,
    }));
    fetchMock.mockResolvedValueOnce(json({ items, nextCursor: null }));
    await expect(api.listVaults()).rejects.toMatchObject({ code: 'INVALID_RESPONSE' });
  });
  it('rejects malformed JSON explicitly', async () => {
    fetchMock.mockResolvedValueOnce(new Response('not-json', { headers: { 'Content-Type': 'application/json' } }));
    await expect(api.me()).rejects.toMatchObject({ code: 'INVALID_RESPONSE' });
  });
  it('rejects successful HTML responses', async () => {
    fetchMock.mockResolvedValueOnce(new Response('<html>login</html>', { headers: { 'Content-Type': 'text/html' } }));
    await expect(api.me()).rejects.toMatchObject({ code: 'INVALID_RESPONSE' });
  });
  it('reports network failure without automatic mutation retry', async () => {
    fetchMock.mockRejectedValueOnce(new TypeError('Failed to fetch'));
    await expect(api.me()).rejects.toMatchObject({ code: 'NETWORK' });
    expect(fetchMock).toHaveBeenCalledTimes(1);
  });
  it('times out after 10 seconds and releases its timer', async () => {
    vi.useFakeTimers();
    fetchMock.mockImplementationOnce((_url, init) => new Promise((_resolve, reject) => {
      init?.signal?.addEventListener('abort', () => reject(new DOMException('aborted', 'AbortError')));
    }));
    const result = expect(api.me()).rejects.toMatchObject({ code: 'TIMEOUT' });
    await vi.advanceTimersByTimeAsync(10_000);
    await result;
    expect(vi.getTimerCount()).toBe(0);
  });
  it('honors component cancellation', async () => {
    const controller = new AbortController();
    fetchMock.mockImplementationOnce((_url, init) => new Promise((_resolve, reject) => {
      init?.signal?.addEventListener('abort', () => reject(new DOMException('aborted', 'AbortError')));
    }));
    const result = expect(api.me(controller.signal)).rejects.toMatchObject({ code: 'CANCELLED' });
    controller.abort();
    await result;
  });
  it('clears cached CSRF after 403 and does not loop; next manual retry refreshes it', async () => {
    fetchMock.mockResolvedValueOnce(json({ token: 'expired', headerName: 'X-CSRF-TOKEN' }))
      .mockResolvedValueOnce(json({ status: 403, errorCode: 'CSRF_INVALID', detail: '', correlationId: 'r1' }, 403))
      .mockResolvedValueOnce(json({ token: 'fresh', headerName: 'X-CSRF-TOKEN' }))
      .mockResolvedValueOnce(json(vault, 201));
    await expect(api.createVault('Family', vault.id)).rejects.toMatchObject({ status: 403 });
    expect(fetchMock).toHaveBeenCalledTimes(2);
    await api.createVault('Family', vault.id);
    expect(fetchMock.mock.calls[3]?.[1]?.headers).toEqual(expect.objectContaining({ 'X-CSRF-TOKEN': 'fresh' }));
  });
});
