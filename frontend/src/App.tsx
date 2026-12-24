import { useEffect, useRef, useState } from 'react';
import type { FormEvent } from 'react';
import { ApiClient, ApiError, errorMessage, wasCancelled } from './api';
import type { Account } from './api';
import { AuthForm } from './AuthForm';
import { Dashboard } from './Dashboard';
import './styles.css';

type Session = { kind: 'checking' } | { kind: 'anonymous' } | { kind: 'authenticated'; account: Account } | { kind: 'failed'; message: string };
export type Notice = { kind: 'success' | 'error'; message: string } | null;

export function Mark({ small = false }: { small?: boolean }) {
  return <span className={`brand-mark${small ? ' small' : ''}`} aria-hidden="true"><svg viewBox="0 0 40 40" fill="none"><path d="M12 9v22h7c9 0 13-5 13-11S28 9 19 9h-7Z" stroke="currentColor" strokeWidth="3" /><path d="M8 14h12m-12 6h16M8 26h12" stroke="currentColor" strokeWidth="2" strokeLinecap="round" /></svg></span>;
}
export function Message({ notice }: { notice: Notice }) {
  if (!notice) return null;
  return <div className={`message ${notice.kind}`} role={notice.kind === 'error' ? 'alert' : 'status'}>{notice.message}</div>;
}
export function prevent(event: FormEvent): void { event.preventDefault(); }

export default function App() {
  const [api] = useState(() => new ApiClient());
  const [session, setSession] = useState<Session>({ kind: 'checking' });
  const [attempt, setAttempt] = useState(0);
  const [notice, setNotice] = useState<Notice>(null);
  const main = useRef<HTMLElement>(null);
  useEffect(() => {
    const controller = new AbortController();
    api.me(controller.signal).then((account) => {
      if (!controller.signal.aborted) setSession({ kind: 'authenticated', account });
    }).catch((error: unknown) => {
      if (controller.signal.aborted || wasCancelled(error)) return;
      if (error instanceof ApiError && error.status === 401) setSession({ kind: 'anonymous' });
      else setSession({ kind: 'failed', message: errorMessage(error) });
    });
    return () => controller.abort();
  }, [api, attempt]);
  useEffect(() => { main.current?.focus(); }, [session.kind]);
  function retry() { setSession({ kind: 'checking' }); setAttempt((value) => value + 1); }
  function expire() {
    setSession({ kind: 'anonymous' });
    setNotice({ kind: 'error', message: 'Your session has expired. Please sign in again.' });
  }
  return <div className="app-shell">
    <a className="skip-link" href="#main">Skip to main content</a>
    <header className="site-header">
      <a className="brand" href="/" aria-label="DigitalLegacySwitch home"><Mark /><span>DigitalLegacy<span className="brand-light">Switch</span><small>THOUGHTFULLY, FOR TOMORROW.</small></span></a>
      <span className="header-badge"><span className="status-dot" />Foundation release</span>
    </header>
    <main id="main" ref={main} tabIndex={-1}>
      {session.kind === 'checking' && <section className="connection-card"><span className="spinner" aria-hidden="true" /><h1>A moment for peace of mind.</h1><p role="status">Checking your session…</p></section>}
      {session.kind === 'failed' && <section className="connection-card"><p className="eyebrow">CONNECTION INTERRUPTED</p><h1>Let’s reconnect.</h1><p>We couldn’t check your session. Please reconnect before continuing.</p><Message notice={{ kind: 'error', message: session.message }} /><button className="button primary" onClick={retry}>Retry connection</button></section>}
      {session.kind === 'anonymous' && <AuthForm api={api} notice={notice} setNotice={setNotice} onLogin={(account) => { setNotice(null); setSession({ kind: 'authenticated', account }); }} onSessionChanged={retry} />}
      {session.kind === 'authenticated' && <Dashboard api={api} account={session.account} notice={notice} onExpired={expire} onSignedOut={(message, isError) => {
        setSession({ kind: 'anonymous' });
        setNotice({ kind: isError ? 'error' : 'success', message });
      }} />}
    </main>
    <footer className="site-footer"><span>© {new Date().getFullYear()} DigitalLegacySwitch</span><span>A thoughtful start. Not a complete legacy plan.</span><a href="#scope">What’s available today</a></footer>
  </div>;
}
