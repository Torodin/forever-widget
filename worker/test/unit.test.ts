import { describe, expect, it } from 'vitest';
import { TtlCache } from '../src/cache';
import { signJwt, verifyJwt } from '../src/jwt';
import { parseIds, parseSlug } from '../src/validate';

describe('jwt', () => {
  it('firma y verifica, y caduca', async () => {
    const { token } = await signJwt('abc', 'clave', 60, 1_000_000);
    expect((await verifyJwt(token, 'clave', 1_030_000))?.sub).toBe('abc');
    expect(await verifyJwt(token, 'clave', 1_100_000)).toBeNull();
    expect(await verifyJwt(token, 'otra-clave', 1_030_000)).toBeNull();
  });

  it('rechaza alg distinto de HS256', async () => {
    const none = btoa(JSON.stringify({ alg: 'none' })).replace(/=/g, '');
    const body = btoa(JSON.stringify({ sub: 'x', iat: 1, exp: 9_999_999_999 })).replace(/=/g, '');
    expect(await verifyJwt(`${none}.${body}.`, 'clave')).toBeNull();
  });
});

describe('validación', () => {
  it('acepta nombres con acentos y rechaza el resto', () => {
    expect(parseSlug('Diegoz-Gómez')).toBe('diegoz-gómez');
    for (const bad of ['', 'a', 'sin-guion-doble-' + 'x'.repeat(80), 'a b-c', '../x-y', 'x;y-z']) expect(parseSlug(bad)).toBeNull();
  });
  it('ids', () => {
    expect(parseIds('1,2,2,3')).toEqual([1, 2, 3]);
    expect(parseIds('1,,2')).toBeNull();
  });
});

describe('caché', () => {
  it('caduca y no pasa del máximo', () => {
    const c = new TtlCache<number>(2);
    c.set('a', 1, 100, 0);
    expect(c.get('a', 50)).toBe(1);
    expect(c.get('a', 150)).toBeUndefined();
    c.set('a', 1, 100, 0);
    c.set('b', 2, 100, 0);
    c.set('c', 3, 100, 0);
    expect(c.get('a', 1)).toBeUndefined();
    expect(c.get('c', 1)).toBe(3);
  });
});
