import { SELF } from 'cloudflare:test';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { resetState } from '../src/blizzard';
import { auth, INSTALL, mockBlizzard, newToken } from './helpers';

beforeEach(() => resetState());
afterEach(() => vi.unstubAllGlobals());

const get = (path: string, headers: HeadersInit = {}) => SELF.fetch(`https://proxy.test${path}`, { headers });

describe('sesión', () => {
  it('entrega un JWT a un UUID válido', async () => {
    const res = await SELF.fetch('https://proxy.test/v1/session', { method: 'POST', body: JSON.stringify({ installId: INSTALL }) });
    expect(res.status).toBe(200);
    const body = (await res.json()) as { token: string; expiresAt: number };
    expect(body.token.split('.')).toHaveLength(3);
    expect(body.expiresAt).toBeGreaterThan(Date.now() / 1000);
  });

  it('rechaza identificadores que no son UUID', async () => {
    for (const installId of ['', 'abc', 123, null, '../../etc/passwd']) {
      const res = await SELF.fetch('https://proxy.test/v1/session', { method: 'POST', body: JSON.stringify({ installId }) });
      expect(res.status).toBe(400);
    }
  });
});

describe('autenticación', () => {
  it('exige token', async () => {
    expect((await get('/v1/character/eu/diegoz-gomez')).status).toBe(401);
  });

  it('rechaza un token manipulado', async () => {
    const token = await newToken();
    const forged = token.slice(0, -4) + 'AAAA';
    expect((await get('/v1/character/eu/diegoz-gomez', auth(forged))).status).toBe(401);
    expect((await get('/v1/character/eu/diegoz-gomez', auth('a.b.c'))).status).toBe(401);
  });
});

describe('lista cerrada', () => {
  it('solo responde a las rutas conocidas y con GET', async () => {
    const token = await newToken();
    mockBlizzard();
    expect((await get('/v1/otra-cosa', auth(token))).status).toBe(404);
    expect((await get('/data/wow/auctions', auth(token))).status).toBe(404);
    expect((await get('/v1/character/xx/diegoz-gomez', auth(token))).status).toBe(400);
    expect((await get('/v1/character/eu/..%2F..%2Fdata', auth(token))).status).toBe(400);
    const post = await SELF.fetch('https://proxy.test/v1/character/eu/diegoz-gomez', { method: 'POST', headers: auth(token) });
    expect(post.status).toBe(405);
  });
});

describe('personaje', () => {
  it('une perfil, equipo y render, y nunca expone el token de Blizzard', async () => {
    const token = await newToken();
    const calls = mockBlizzard();
    const res = await get('/v1/character/eu/diegoz-gomez', auth(token));
    expect(res.status).toBe(200);
    const text = await res.text();
    expect(text).not.toContain('token-de-blizzard');
    expect(text).not.toContain('test-secret');
    const body = JSON.parse(text);
    expect(body.profile.name).toBe('Diegoz');
    expect(body.renderUrl).toBe('https://render.worldofwarcraft.com/x.png');
    const upstream = calls.filter((c) => c.url.includes('api.blizzard.com'));
    expect(upstream).toHaveLength(3);
    expect(upstream[0].url).toContain('namespace=profile-forever-eu');
    expect(upstream[0].headers.get('Authorization')).toBe('Bearer token-de-blizzard');
  });

  it('usa la caché y pide el token una sola vez', async () => {
    const token = await newToken();
    const calls = mockBlizzard();
    await get('/v1/character/eu/diegoz-gomez', auth(token));
    await get('/v1/character/eu/diegoz-gomez', auth(token));
    expect(calls.filter((c) => c.url.includes('api.blizzard.com'))).toHaveLength(3);
    expect(calls.filter((c) => c.url.includes('oauth.battle.net'))).toHaveLength(1);
  });

  it('devuelve 404 si el personaje no existe', async () => {
    const token = await newToken();
    mockBlizzard((url) => (url.pathname === '/profile/wow/character/nadie-nada' ? new Response('', { status: 404 }) : undefined));
    expect((await get('/v1/character/eu/nadie-nada', auth(token))).status).toBe(404);
  });

  it('limita las peticiones por instalación', async () => {
    const token = await newToken('11111111-2222-4333-8444-555555555555');
    mockBlizzard();
    const statuses: number[] = [];
    for (let i = 0; i < 5; i++) {
      resetState();
      statuses.push((await get('/v1/character/eu/diegoz-gomez', auth(token))).status);
    }
    expect(statuses).toEqual([200, 200, 200, 429, 429]);
    const blocked = await get('/v1/character/eu/diegoz-gomez', auth(token));
    expect(Number(blocked.headers.get('Retry-After'))).toBeGreaterThan(0);
  });

  it('responde 503 con Retry-After si Blizzard limita', async () => {
    const token = await newToken('aaaaaaaa-bbbb-4ccc-8ddd-eeeeeeeeeeee');
    mockBlizzard(() => new Response('', { status: 429 }));
    const res = await get('/v1/character/eu/diegoz-gomez', auth(token));
    expect(res.status).toBe(503);
    expect(res.headers.get('Retry-After')).toBeTruthy();
  });
});

describe('iconos', () => {
  it('devuelve las URL de los iconos y valida los ids', async () => {
    const token = await newToken();
    const calls = mockBlizzard();
    const res = await get('/v1/media/items?region=eu&ids=19019,22', auth(token));
    expect(res.status).toBe(200);
    const body = (await res.json()) as { icons: Record<string, string> };
    expect(body.icons['19019']).toBe('https://render.worldofwarcraft.com/icon.jpg');
    expect(calls.some((c) => c.url.includes('namespace=static-forever-eu'))).toBe(true);
    for (const ids of ['', 'a,b', '1;2', '0', Array.from({ length: 41 }, (_, i) => i + 1).join(',')]) {
      expect((await get(`/v1/media/items?region=eu&ids=${ids}`, auth(token))).status).toBe(400);
    }
  });
});
