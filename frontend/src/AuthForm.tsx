import { useEffect, useRef, useState } from 'react';
import type { FormEvent } from 'react';
import { ApiClient, ApiError, errorMessage, wasCancelled } from './api';
import type { Account } from './api';
import type { Notice } from './App';
import { Message } from './App';
import { emailError, normalizeEmail, passwordError } from './validation';

interface Props {
  api: ApiClient;
  notice: Notice;
  setNotice: (notice: Notice) => void;
  onLogin: (account: Account) => void;
  onSessionChanged: () => void;
}
export function AuthForm({ api, notice, setNotice, onLogin, onSessionChanged }: Props) {
  const [mode, setMode] = useState<'login' | 'register'>('login');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [submitted, setSubmitted] = useState(false);
  const [busy, setBusy] = useState(false);
  const pending = useRef<AbortController | null>(null);
  const emailInput = useRef<HTMLInputElement>(null);
  useEffect(() => () => pending.current?.abort(), []);
  const emailIssue = submitted ? emailError(email) : null;
  const passwordIssue = submitted ? passwordError(password) : null;
  function switchMode() {
    setMode((value) => value === 'login' ? 'register' : 'login');
    setPassword(''); setSubmitted(false); setNotice(null);
    emailInput.current?.focus();
  }
  async function submit(event: FormEvent) {
    event.preventDefault();
    if (pending.current) return;
    setSubmitted(true);
    setNotice(null);
    if (emailError(email) || passwordError(password)) {
      if (emailError(email)) emailInput.current?.focus();
      else document.getElementById('password')?.focus();
      return;
    }
    const controller = new AbortController();
    pending.current = controller;
    setBusy(true);
    try {
      const credentials = { email: normalizeEmail(email), password };
      if (mode === 'register') {
        await api.register(credentials, controller.signal);
        if (controller.signal.aborted) return;
        setMode('login'); setPassword(''); setSubmitted(false);
        setNotice({ kind: 'success', message: 'Account created. Your email is unverified. Sign in to create your first vault.' });
        emailInput.current?.focus();
      } else {
        const account = await api.login(credentials, controller.signal);
        if (!controller.signal.aborted) { setPassword(''); onLogin(account); }
      }
    } catch (error) {
      if (controller.signal.aborted || wasCancelled(error)) return;
      setNotice({ kind: 'error', message: errorMessage(error) });
      if (error instanceof ApiError && error.sessionChange === 'signed-in') onSessionChanged();
    } finally {
      pending.current = null;
      if (!controller.signal.aborted) setBusy(false);
    }
  }
  return <div className="auth-layout">
    <section className="intro-panel" aria-labelledby="intro-title">
      <p className="eyebrow"><span className="tiny-line" /> FOR THE PEOPLE WHO MATTER</p>
      <h1 id="intro-title">A little care today.<br /><em>Clarity for tomorrow.</em></h1>
      <p className="intro-copy">Start organizing the shape of your digital life. One thoughtfully named vault at a time.</p>
      <div className="legacy-illustration" aria-hidden="true">
        <div className="orbit orbit-one" /><div className="orbit orbit-two" /><div className="illustration-spark">✦</div>
        <div className="paper-card paper-back" />
        <div className="paper-card paper-front"><span className="mini-folder">DLS</span><span className="paper-label">THE THINGS THAT MATTER</span><strong>A place to begin.</strong><span className="paper-rule" /><span className="paper-rule short" /><span className="paper-seal">↗</span></div>
        <span className="illustration-caption">Small steps. Lasting intention.</span>
      </div>
      <div className="scope-note" id="scope"><span className="scope-icon" aria-hidden="true">i</span><p><strong>A clear, honest beginning.</strong> This release creates vault names and metadata only. File storage, end-to-end encryption, nominees, and legacy release are not available yet.</p></div>
    </section>
    <section className="auth-card" aria-labelledby="auth-title">
      <p className="eyebrow">YOUR NEXT CHAPTER STARTS HERE</p>
      <h2 id="auth-title">{mode === 'login' ? 'Welcome back' : 'Make room for what matters'}</h2>
      <p className="muted">{mode === 'login' ? 'Sign in to your personal space.' : 'Create an account to start naming your vaults.'}</p>
      <Message notice={notice} />
      <form onSubmit={(event) => { void submit(event); }} noValidate aria-busy={busy}>
        <fieldset disabled={busy}>
          <label htmlFor="email">Email address</label>
          <input ref={emailInput} id="email" name="email" type="email" autoComplete="email" inputMode="email" placeholder="you@example.com" value={email} onChange={(event) => setEmail(event.target.value)} aria-invalid={Boolean(emailIssue)} aria-describedby={emailIssue ? 'email-error' : undefined} />
          {emailIssue && <p className="field-error" id="email-error" role="alert">{emailIssue}</p>}
          <label htmlFor="password">Password</label>
          <input id="password" name="password" type="password" autoComplete={mode === 'login' ? 'current-password' : 'new-password'} value={password} onChange={(event) => setPassword(event.target.value)} aria-invalid={Boolean(passwordIssue)} aria-describedby={passwordIssue ? 'password-hint password-error' : 'password-hint'} />
          <p className="field-hint" id="password-hint">12–128 characters. Your password is never stored in browser storage.</p>
          {passwordIssue && <p className="field-error" id="password-error" role="alert">{passwordIssue}</p>}
          <button className="button primary full-width" type="submit">{busy ? 'Please wait…' : mode === 'login' ? 'Sign in' : 'Register'}<span aria-hidden="true">↗</span></button>
        </fieldset>
      </form>
      <p className="auth-switch">{mode === 'login' ? 'New here?' : 'Already have an account?'} <button className="text-button" onClick={switchMode} disabled={busy}>{mode === 'login' ? 'Create an account' : 'Back to sign in'}</button></p>
      <div className="auth-fineprint"><span aria-hidden="true">◇</span><p>{mode === 'register' ? 'Registration does not sign you in. Email verification and account recovery are not available in this release.' : 'Your session uses an HTTP-only cookie. Email verification and account recovery are not available yet.'}</p></div>
    </section>
  </div>;
}
