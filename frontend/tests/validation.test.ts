import { describe, expect, it } from 'vitest';
import { emailError, passwordError, vaultNameError, normalizeEmail } from '../src/validation';

describe('form contract boundaries', () => {
  it.each(['', ' ', 'a@', 'a b@c.test', 'no-at.example', 'a@b',
    'a'.repeat(65) + '@mail.test', '.person@mail.test', 'person..name@mail.test',
    'person@-mail.test', 'person@' + 'a'.repeat(64) + '.test',
    'a'.repeat(64) + '@' + 'b'.repeat(63) + '.' + 'c'.repeat(63) + '.' + 'd'.repeat(62),
  ])('rejects invalid email %s', (email) => {
    expect(emailError(email)).not.toBeNull();
  });
  it.each(['a@b.co',
    'a'.repeat(64) + '@' + 'b'.repeat(63) + '.' + 'c'.repeat(63) + '.' + 'd'.repeat(60),
    'a'.repeat(64) + '@' + 'b'.repeat(63) + '.' + 'c'.repeat(63) + '.' + 'd'.repeat(61),
  ])('accepts valid email up to 254 characters', (email) => {
    expect(emailError(email)).toBeNull();
  });
  it('normalizes email only', () => expect(normalizeEmail('  Person@Example.COM ')).toBe('person@example.com'));
  it.each([0, 1, 11, 129])('rejects password length %i', (size) => {
    expect(passwordError('a'.repeat(size))).not.toBeNull();
  });
  it.each([12, 13, 127, 128])('accepts password length %i', (size) => {
    expect(passwordError('a'.repeat(size))).toBeNull();
  });
  it('counts Unicode code points rather than UTF-16 units', () => {
    expect(passwordError('😀'.repeat(11))).not.toBeNull();
    expect(passwordError('😀'.repeat(12))).toBeNull();
    expect(passwordError('😀'.repeat(128))).toBeNull();
    expect(passwordError('😀'.repeat(129))).not.toBeNull();
  });
  it.each(['', '   ', 'a'.repeat(101)])('rejects blank/oversize vault names', (name) => {
    expect(vaultNameError(name)).not.toBeNull();
  });
  it.each(['a', 'a'.repeat(100), '  Family  '])('accepts trimmed name boundaries', (name) => {
    expect(vaultNameError(name)).toBeNull();
  });
});
