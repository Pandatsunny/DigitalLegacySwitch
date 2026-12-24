import { useEffect, useRef, useState } from 'react';
import type { FormEvent } from 'react';
import { ApiClient, ApiError, errorMessage, wasCancelled } from './api';
import type { Account, Vault, VaultPage } from './api';
import { Message } from './App';
import type { Notice } from './App';
import { characterCount, vaultNameError } from './validation';

interface Props {
  api: ApiClient;
  account: Account;
  notice: Notice;
  onExpired: () => void;
  onSignedOut: (message: string, isError: boolean) => void;
}
type Listing = { kind: 'loading' } | { kind: 'failed'; message: string } | { kind: 'ready'; page: VaultPage };
const dateLabel = (value: string) => new Intl.DateTimeFormat(undefined, { dateStyle: 'medium', timeZone: 'UTC' }).format(new Date(value));

export function Dashboard({ api, account, notice, onExpired, onSignedOut }: Props) {
  const [listing, setListing] = useState<Listing>({ kind: 'loading' });
  const [cursors, setCursors] = useState<(string | undefined)[]>([undefined]);
  const [pageIndex, setPageIndex] = useState(0);
  const [reload, setReload] = useState(0);
  const [name, setName] = useState('');
  const [nameTouched, setNameTouched] = useState(false);
  const [feedback, setFeedback] = useState<Notice>(notice);
  const [operation, setOperation] = useState<'create' | 'logout' | null>(null);
  const [selected, setSelected] = useState<string | null>(null);
  const mutation = useRef<AbortController | null>(null);
  const identity = useRef<{ name: string; key: string } | null>(null);
  const nameInput = useRef<HTMLInputElement>(null);
  const heading = useRef<HTMLHeadingElement>(null);
  const cursor = cursors[pageIndex];
  const nameIssue = nameTouched ? vaultNameError(name) : null;

  useEffect(() => () => mutation.current?.abort(), []);
  useEffect(() => {
    const controller = new AbortController();
    setListing({ kind: 'loading' });
    api.listVaults(cursor, controller.signal).then((page) => {
      if (!controller.signal.aborted) setListing({ kind: 'ready', page });
    }).catch((error: unknown) => {
      if (controller.signal.aborted || wasCancelled(error)) return;
      if (error instanceof ApiError && error.status === 401) onExpired();
      else setListing({ kind: 'failed', message: errorMessage(error) });
    });
    return () => controller.abort();
  }, [api, cursor, reload, onExpired]);

  function handleFailure(error: unknown) {
    if (error instanceof ApiError && error.status === 401) { onExpired(); return; }
    setFeedback({ kind: 'error', message: errorMessage(error) });
  }
  async function create(event: FormEvent) {
    event.preventDefault();
    if (mutation.current) return;
    setNameTouched(true);
    setFeedback(null);
    if (vaultNameError(name)) { nameInput.current?.focus(); return; }
    const trimmedName = name.trim();
    if (!identity.current || identity.current.name !== trimmedName) identity.current = { name: trimmedName, key: crypto.randomUUID() };
    const controller = new AbortController();
    mutation.current = controller;
    setOperation('create');
    try {
      await api.createVault(trimmedName, identity.current.key, controller.signal);
      if (controller.signal.aborted) return;
      setName(''); setNameTouched(false); identity.current = null;
      setFeedback({ kind: 'success', message: 'Vault created.' });
      setPageIndex(0); setCursors([undefined]); setReload((value) => value + 1);
    } catch (error) {
      if (!controller.signal.aborted && !wasCancelled(error)) handleFailure(error);
    } finally {
      mutation.current = null;
      if (!controller.signal.aborted) setOperation(null);
    }
  }
  async function logout() {
    if (mutation.current) return;
    const controller = new AbortController();
    mutation.current = controller;
    setOperation('logout'); setFeedback(null);
    try {
      await api.logout(controller.signal);
      if (!controller.signal.aborted) onSignedOut('You have been signed out.', false);
    } catch (error) {
      if (controller.signal.aborted || wasCancelled(error)) return;
      if (error instanceof ApiError && error.sessionChange === 'signed-out') onSignedOut(errorMessage(error), true);
      else handleFailure(error);
    } finally {
      mutation.current = null;
      if (!controller.signal.aborted) setOperation(null);
    }
  }
  function navigatePage(next: boolean) {
    if (listing.kind !== 'ready' || operation) return;
    if (next && listing.page.nextCursor) {
      setCursors((value) => [...value.slice(0, pageIndex + 1), listing.page.nextCursor ?? undefined].slice(0, 6));
      setPageIndex((value) => Math.min(value + 1, 5));
    } else if (!next) setPageIndex((value) => Math.max(value - 1, 0));
    heading.current?.focus();
  }
  return <div className="dashboard-layout">
    <aside className="sidebar" aria-label="Account navigation">
      <p className="eyebrow">YOUR PERSONAL SPACE</p>
      <nav><a className="nav-item active" href="#vaults" onClick={() => setSelected(null)} aria-current={!selected ? 'page' : undefined}><span aria-hidden="true">▦</span> Your vaults</a><a className="nav-item" href="#roadmap"><span aria-hidden="true">◇</span> What’s next</a></nav>
      <div className="sidebar-note"><span className="sidebar-flower" aria-hidden="true">✳</span><p>Every thoughtful plan<br />starts with a small step.</p></div>
      <div className="account-summary"><span className="avatar" aria-hidden="true">{account.email.charAt(0).toUpperCase()}</span><span className="account-email">{account.email}</span><span className="unverified">Email unverified</span><button className="text-button signout" onClick={() => { void logout(); }} disabled={operation !== null}>{operation === 'logout' ? 'Signing out…' : 'Sign out'} <span aria-hidden="true">↗</span></button></div>
    </aside>
    <div className="dashboard-main">
      <header className="dashboard-heading"><div><p className="eyebrow">A THOUGHTFUL START</p><h1>Make space for what matters.</h1><p className="muted">Your digital life, a little more organized.</p></div><span className="edition-label">01 / FOUNDATION</span></header>
      <Message notice={feedback} />
      <section className="foundation-banner" id="scope" aria-label="Current release limitations"><span className="scope-icon" aria-hidden="true">i</span><div><strong>Vaults are metadata-only.</strong><p>You can create names and view vault details. Files are not stored or encrypted here. Email verification is not available yet.</p></div><span className="pill">EARLY FOUNDATION</span></section>
      {selected ? <VaultDetail api={api} id={selected} onExpired={onExpired} onBack={() => { setSelected(null); requestAnimationFrame(() => heading.current?.focus()); }} /> : <div className="vault-workspace">
        <section className="vault-list-section" id="vaults" aria-labelledby="vaults-title">
          <div className="section-heading"><h2 id="vaults-title" tabIndex={-1} ref={heading}>Your vaults</h2><span className="count-label">Page {pageIndex + 1}</span></div>
          {listing.kind === 'loading' && <div className="list-state" role="status"><span className="spinner" aria-hidden="true" />Loading your vaults…</div>}
          {listing.kind === 'failed' && <div className="list-state"><Message notice={{ kind: 'error', message: listing.message }} /><button className="button secondary" onClick={() => setReload((value) => value + 1)}>Retry vaults</button></div>}
          {listing.kind === 'ready' && <>
            {listing.page.items.length === 0 ? <div className="empty-state"><div className="empty-folder" aria-hidden="true">＋</div><h3>A little organization. A meaningful beginning.</h3><p>Name your first vault for the things you want to keep track of. It’s a starting point, not file storage.</p><button className="text-button" onClick={() => nameInput.current?.focus()}>Name your first vault <span aria-hidden="true">→</span></button></div>
              : <div className="vault-grid">{listing.page.items.map((vault, index) => <article className="vault-card" key={vault.id}><div className={`vault-glyph tone-${index % 3}`} aria-hidden="true">▱</div><span className="vault-tag">METADATA ONLY</span><h3>{vault.name}</h3><p>Created <time dateTime={vault.createdAt}>{dateLabel(vault.createdAt)}</time> <span className="utc-label">UTC</span></p><button className="text-button" onClick={() => setSelected(vault.id)} aria-label={`View vault ${vault.name}`}>View details <span aria-hidden="true">↗</span></button></article>)}</div>}
            <nav className="pagination" aria-label="Vault pages"><button className="button secondary compact" onClick={() => navigatePage(false)} disabled={pageIndex === 0 || operation !== null}>Previous page</button><span>{listing.page.items.length} on this page</span><button className="button secondary compact" onClick={() => navigatePage(true)} disabled={!listing.page.nextCursor || pageIndex >= 4 || operation !== null}>Next page</button></nav>
          </>}
        </section>
        <section className="create-card" aria-labelledby="create-title"><span className="create-plus" aria-hidden="true">＋</span><h2 id="create-title">A new place to begin</h2><p className="muted">Give your next vault a meaningful name.</p><form onSubmit={(event) => { void create(event); }} noValidate aria-busy={operation === 'create'}><fieldset disabled={operation !== null}><label htmlFor="vault-name">Vault name</label><input ref={nameInput} id="vault-name" name="vaultName" placeholder="e.g. Family essentials" value={name} aria-invalid={Boolean(nameIssue)} aria-describedby={nameIssue ? 'name-hint name-error' : 'name-hint'} onChange={(event) => { const next = event.target.value; if (next.trim() !== name.trim()) identity.current = null; setName(next); }} /><p className="field-hint" id="name-hint">{characterCount(name.trim())}/100 characters · Up to 100 vaults</p>{nameIssue && <p className="field-error" id="name-error" role="alert">{nameIssue}</p>}<button className="button primary full-width" type="submit">{operation === 'create' ? 'Creating…' : 'Create vault'}<span aria-hidden="true">＋</span></button></fieldset></form><p className="create-disclaimer">Only a name and creation date are saved. Please don’t put sensitive information in your vault name.</p></section>
      </div>}
      <section className="roadmap-section" id="roadmap" aria-labelledby="roadmap-title"><div className="section-heading"><div><p className="eyebrow">THE ROAD AHEAD</p><h2 id="roadmap-title">More possibility. Not here yet.</h2></div><span className="pill neutral">FUTURE CAPABILITIES</span></div><div className="future-grid">{[
        ['↥', 'File uploads', 'Store documents in your vaults.'],
        ['◇', 'End-to-end encryption', 'Protect content with private keys.'],
        ['♧', 'Nominees', 'Designate the people you trust.'],
        ['↗', 'Legacy release', 'Plan how your wishes are shared.'],
      ].map(([symbol, title, description]) => <div className="future-card" key={title}><span aria-hidden="true" className="future-symbol">{symbol}</span><h3>{title}</h3><p>{description}</p><button disabled className="future-button" aria-label={`${title} — not available`}>Not available yet</button></div>)}</div><p className="roadmap-note">These are future capabilities, not current protections or delivery commitments. No recovery keys are generated in this release.</p></section>
    </div>
  </div>;
}

function VaultDetail({ api, id, onExpired, onBack }: { api: ApiClient; id: string; onExpired: () => void; onBack: () => void }) {
  const [vault, setVault] = useState<Vault | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [attempt, setAttempt] = useState(0);
  const title = useRef<HTMLHeadingElement>(null);
  useEffect(() => {
    const controller = new AbortController();
    setVault(null); setError(null);
    api.getVault(id, controller.signal).then((value) => {
      if (!controller.signal.aborted) setVault(value);
    }).catch((reason: unknown) => {
      if (controller.signal.aborted || wasCancelled(reason)) return;
      if (reason instanceof ApiError && reason.status === 401) onExpired();
      else setError(errorMessage(reason));
    });
    return () => controller.abort();
  }, [api, id, attempt, onExpired]);
  useEffect(() => { title.current?.focus(); }, [vault, error]);
  return <section className="detail-card" aria-label="Vault details"><button className="text-button" onClick={onBack}>← Back to vaults</button><h2 ref={title} tabIndex={-1}>{vault?.name ?? 'Vault details'}</h2>{!vault && !error && <p role="status">Loading vault details…</p>}{error && <><Message notice={{ kind: 'error', message: error }} /><button className="button secondary" onClick={() => setAttempt((value) => value + 1)}>Retry details</button></>}{vault && <><span className="pill">METADATA ONLY</span><dl><dt>Vault name</dt><dd>{vault.name}</dd><dt>Created (UTC)</dt><dd><time dateTime={vault.createdAt}>{dateLabel(vault.createdAt)}</time></dd><dt>Vault reference</dt><dd className="vault-reference">{vault.id}</dd></dl><p className="muted">This vault is a named record only. It contains no files, encryption keys, nominees, or release instructions.</p></>}</section>;
}
