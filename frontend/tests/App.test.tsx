import { act, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { beforeEach, expect, it, vi } from 'vitest';
import App from '../src/App';

const account = { id: 'd6d96f33-cffa-4617-a843-6aa6a4332370', email: 'person@example.test' };
const first = { id: 'dd8bbf62-c7bc-4e50-a216-fdc52fbd72fb', name: 'Family essentials', createdAt: '2026-12-24T12:00:00Z' };
const second = { ...first, id: 'df47c024-6dad-41a2-a603-4f36f219507c', name: 'Business records' };
const json = (value: unknown, status = 200) => new Response(JSON.stringify(value), { status, headers: { 'Content-Type': 'application/json' } });
const fetchMock = vi.fn<typeof fetch>();
const csrf = () => json({ token: 'csrf-token', headerName: 'X-CSRF-TOKEN' });
const fault = (status: number) => json({ status, errorCode: 'ERROR', detail: 'raw-stack-secret', correlationId: 'request-123' }, status);
const pending = () => {
  let resolve: (response: Response) => void = () => { throw new Error('not initialized'); };
  const promise = new Promise<Response>((done) => { resolve = done; });
  return { promise, resolve };
};
beforeEach(() => {
  vi.stubGlobal('fetch', fetchMock);
  fetchMock.mockReset();
  window.history.replaceState(null, '', '/');
});
async function signedOut() {
  fetchMock.mockResolvedValueOnce(fault(401));
  render(<App />);
  await screen.findByRole('heading', { name: 'Welcome back' });
}
async function dashboard(items: unknown[] = [], nextCursor: string | null = null) {
  fetchMock.mockResolvedValueOnce(json(account)).mockResolvedValueOnce(json({ items, nextCursor }));
  render(<App />);
  await screen.findByRole('heading', { name: 'Your vaults' });
  await waitFor(() => expect(screen.queryByText('Loading your vaults…')).not.toBeInTheDocument());
}
function credentials() {
  fireEvent.change(screen.getByLabelText('Email address'), { target: { value: ' Person@Example.Test ' } });
  fireEvent.change(screen.getByLabelText('Password'), { target: { value: 'test-password-12' } });
}
it('distinguishes an unavailable session service from signed-out and provides retry', async () => {
  fetchMock.mockResolvedValueOnce(fault(503));
  render(<App />);
  expect(screen.getByRole('status')).toHaveTextContent('Checking your session');
  expect(await screen.findByRole('alert')).toHaveTextContent('temporarily unavailable');
  expect(screen.queryByText(/Your account has not been signed out/)).not.toBeInTheDocument();
  expect(screen.queryByRole('heading', { name: 'Welcome back' })).not.toBeInTheDocument();
  fetchMock.mockResolvedValueOnce(fault(401));
  fireEvent.click(screen.getByRole('button', { name: 'Retry connection' }));
  await screen.findByRole('heading', { name: 'Welcome back' });
});
it('logs in with normalized email, then shows authenticated identity and honest capability status', async () => {
  await signedOut();
  credentials();
  fetchMock.mockResolvedValueOnce(csrf()).mockResolvedValueOnce(json(account)).mockResolvedValueOnce(csrf())
    .mockResolvedValueOnce(json({ items: [], nextCursor: null }));
  fireEvent.click(screen.getByRole('button', { name: 'Sign in' }));
  expect(await screen.findByRole('heading', { name: 'Your vaults' })).toBeInTheDocument();
  expect(screen.getByText(account.email)).toBeInTheDocument();
  expect(screen.getByText('Email unverified')).toBeInTheDocument();
  expect(screen.getAllByText(/metadata.only/i).length).toBeGreaterThan(0);
  expect(screen.getByRole('button', { name: /File uploads/ })).toBeDisabled();
  expect(screen.getByRole('button', { name: /End-to-end encryption/ })).toBeDisabled();
  expect(fetchMock.mock.calls[2]?.[1]?.body).toBe(JSON.stringify({ email: account.email, password: 'test-password-12' }));
});
it('registers then asks for an explicit sign-in; does not pretend registration starts a session', async () => {
  await signedOut();
  fireEvent.click(screen.getByRole('button', { name: 'Create an account' }));
  credentials();
  fetchMock.mockResolvedValueOnce(csrf()).mockResolvedValueOnce(json(account, 201));
  fireEvent.click(screen.getByRole('button', { name: 'Register' }));
  expect(await screen.findByRole('status')).toHaveTextContent('Account created');
  expect(screen.getByRole('heading', { name: 'Welcome back' })).toBeInTheDocument();
  expect(screen.getByLabelText('Password')).toHaveValue('');
  expect(screen.queryByRole('heading', { name: 'Your vaults' })).not.toBeInTheDocument();
});
it('rejects invalid form inputs accessibly without making a request', async () => {
  await signedOut();
  fireEvent.click(screen.getByRole('button', { name: 'Sign in' }));
  expect(screen.getAllByRole('alert').length).toBeGreaterThan(0);
  expect(screen.getByLabelText('Email address')).toHaveAttribute('aria-invalid', 'true');
  expect(screen.getByLabelText('Password')).toHaveAttribute('aria-invalid', 'true');
  expect(fetchMock).toHaveBeenCalledTimes(1);
});
it('shows actionable empty state and creates a named vault, clearing form only on success', async () => {
  await dashboard();
  expect(screen.getByText('A little organization. A meaningful beginning.')).toBeInTheDocument();
  fireEvent.change(screen.getByLabelText('Vault name'), { target: { value: ' Family essentials ' } });
  fetchMock.mockResolvedValueOnce(csrf()).mockResolvedValueOnce(json(first, 201))
    .mockResolvedValueOnce(json({ items: [first], nextCursor: null }));
  fireEvent.click(screen.getByRole('button', { name: 'Create vault' }));
  expect(await screen.findByText('Vault created.')).toBeInTheDocument();
  expect(await screen.findByRole('heading', { name: first.name })).toBeInTheDocument();
  expect(screen.getByLabelText('Vault name')).toHaveValue('');
  expect(fetchMock.mock.calls[3]?.[1]?.body).toBe('{"name":"Family essentials"}');
});
it('disables duplicate submits; reuses idempotency key after uncertainty; changes key on changed payload', async () => {
  await dashboard();
  fireEvent.change(screen.getByLabelText('Vault name'), { target: { value: first.name } });
  const response = pending();
  fetchMock.mockResolvedValueOnce(csrf()).mockReturnValueOnce(response.promise);
  fireEvent.click(screen.getByRole('button', { name: 'Create vault' }));
  await waitFor(() => expect(fetchMock).toHaveBeenCalledTimes(4));
  expect(screen.getByRole('button', { name: 'Creating…' })).toBeDisabled();
  const originalHeaders = fetchMock.mock.calls[3]?.[1]?.headers;
  await act(async () => response.resolve(fault(503)));
  expect(await screen.findByRole('alert')).toHaveTextContent('request-123');
  fetchMock.mockResolvedValueOnce(fault(409));
  fireEvent.click(screen.getByRole('button', { name: 'Create vault' }));
  await waitFor(() => expect(fetchMock).toHaveBeenCalledTimes(5));
  expect(fetchMock.mock.calls[4]?.[1]?.headers).toEqual(originalHeaders);
  await screen.findByText(/conflict/i);
  fireEvent.change(screen.getByLabelText('Vault name'), { target: { value: second.name } });
  fetchMock.mockResolvedValueOnce(json(second, 201)).mockResolvedValueOnce(json({ items: [second], nextCursor: null }));
  fireEvent.click(screen.getByRole('button', { name: 'Create vault' }));
  await screen.findByText('Vault created.');
  expect(fetchMock.mock.calls[5]?.[1]?.headers).not.toEqual(originalHeaders);
});
it('replays successful create after lost response without duplicating displayed records', async () => {
  await dashboard();
  fireEvent.change(screen.getByLabelText('Vault name'), { target: { value: first.name } });
  fetchMock.mockResolvedValueOnce(csrf()).mockRejectedValueOnce(new TypeError('offline'));
  fireEvent.click(screen.getByRole('button', { name: 'Create vault' }));
  await screen.findByRole('alert');
  const headers = fetchMock.mock.calls[3]?.[1]?.headers;
  fetchMock.mockResolvedValueOnce(json(first, 201)).mockResolvedValueOnce(json({ items: [first], nextCursor: null }));
  fireEvent.click(screen.getByRole('button', { name: 'Create vault' }));
  await screen.findByRole('heading', { name: first.name });
  expect(fetchMock.mock.calls[4]?.[1]?.headers).toEqual(headers);
  expect(screen.getAllByRole('heading', { name: first.name })).toHaveLength(1);
});
it('paginates next and previous with bounded requests', async () => {
  await dashboard([first], 'opaque-cursor');
  fetchMock.mockResolvedValueOnce(json({ items: [second], nextCursor: null }));
  fireEvent.click(screen.getByRole('button', { name: 'Next page' }));
  await screen.findByRole('heading', { name: second.name });
  expect(fetchMock.mock.calls[2]?.[0]).toBe('/api/v1/vaults?limit=20&cursor=opaque-cursor');
  expect(screen.getByRole('button', { name: 'Next page' })).toBeDisabled();
  fetchMock.mockResolvedValueOnce(json({ items: [first], nextCursor: 'opaque-cursor' }));
  fireEvent.click(screen.getByRole('button', { name: 'Previous page' }));
  await screen.findByRole('heading', { name: first.name });
  expect(fetchMock.mock.calls[3]?.[0]).toBe('/api/v1/vaults?limit=20');
});
it('shows a list failure as an error, not an empty successful vault list', async () => {
  fetchMock.mockResolvedValueOnce(json(account)).mockResolvedValueOnce(fault(503));
  render(<App />);
  expect(await screen.findByRole('alert')).toHaveTextContent('temporarily unavailable');
  expect(screen.queryByText('A little organization. A meaningful beginning.')).not.toBeInTheDocument();
  fetchMock.mockResolvedValueOnce(json({ items: [], nextCursor: null }));
  fireEvent.click(screen.getByRole('button', { name: 'Retry vaults' }));
  await screen.findByText('A little organization. A meaningful beginning.');
});
it('moves to sign-in with an accessible explanation when the session expires', async () => {
  await dashboard([first], 'next');
  fetchMock.mockResolvedValueOnce(fault(401));
  fireEvent.click(screen.getByRole('button', { name: 'Next page' }));
  await screen.findByRole('heading', { name: 'Welcome back' });
  expect(screen.getByRole('alert')).toHaveTextContent('session has expired');
});
it('logs out and removes private dashboard content', async () => {
  await dashboard([first]);
  fetchMock.mockResolvedValueOnce(csrf()).mockResolvedValueOnce(new Response(null, { status: 204 })).mockResolvedValueOnce(csrf());
  fireEvent.click(screen.getByRole('button', { name: 'Sign out' }));
  await screen.findByRole('heading', { name: 'Welcome back' });
  expect(screen.queryByText(first.name)).not.toBeInTheDocument();
  expect(screen.getByRole('status')).toHaveTextContent('signed out');
});
it('does not claim logout succeeded if the request fails', async () => {
  await dashboard();
  fetchMock.mockResolvedValueOnce(csrf()).mockResolvedValueOnce(fault(503));
  fireEvent.click(screen.getByRole('button', { name: 'Sign out' }));
  expect(await screen.findByRole('alert')).toHaveTextContent('temporarily unavailable');
  expect(screen.getByRole('heading', { name: 'Your vaults' })).toBeInTheDocument();
});
it('aborts pending bootstrap on unmount', () => {
  fetchMock.mockReturnValueOnce(pending().promise);
  const view = render(<App />);
  const signal = fetchMock.mock.calls[0]?.[1]?.signal;
  view.unmount();
  expect(signal?.aborted).toBe(true);
});
