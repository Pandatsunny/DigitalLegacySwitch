export const normalizeEmail = (value: string): string => value.trim().toLowerCase();
export const characterCount = (value: string): number => Array.from(value).length;
const EMAIL_MESSAGE = 'Enter a valid email address, up to 254 characters.';
const DOMAIN_LABEL = /^[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?$/;

export function emailError(value: string): string | null {
  const email = normalizeEmail(value);
  if (email.length < 3 || email.length > 254 || !/^[^\s@]+@[^\s@.]+(?:\.[^\s@.]+)+$/.test(email)) {
    return EMAIL_MESSAGE;
  }
  const [local, domain] = email.split('@');
  if (!local || !domain || local.length > 64 || local.startsWith('.') || local.endsWith('.') || local.includes('..')) return EMAIL_MESSAGE;
  if (!domain.split('.').every((label) => DOMAIN_LABEL.test(label))) return EMAIL_MESSAGE;
  return null;
}

export function passwordError(value: string): string | null {
  const length = characterCount(value);
  return length >= 12 && length <= 128 ? null : 'Use a password between 12 and 128 characters.';
}

export function vaultNameError(value: string): string | null {
  const length = characterCount(value.trim());
  return length >= 1 && length <= 100 ? null : 'Give your vault a name between 1 and 100 characters.';
}
