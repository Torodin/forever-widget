import { SELF } from 'cloudflare:test';
import { vi } from 'vitest';

export const INSTALL = '3f2b8c1e-5d4a-4e7b-9a10-6c2d8e9f0a11';

export async function newToken(installId = INSTALL): Promise<string> {
  const res = await SELF.fetch('https://proxy.test/v1/session', {
    method: 'POST',
    body: JSON.stringify({ installId }),
    headers: { 'CF-Connecting-IP': '203.0.113.' + Math.floor(Math.random() * 200) },
  });
  return ((await res.json()) as { token: string }).token;
}

export function auth(token: string): HeadersInit {
  return { Authorization: `Bearer ${token}` };
}

export interface Call {
  url: string;
  headers: Headers;
}

/** Sustituye fetch hacia Blizzard por respuestas de prueba y apunta cada llamada. */
export function mockBlizzard(handler: (url: URL) => Response | undefined = () => undefined): Call[] {
  const calls: Call[] = [];
  vi.stubGlobal(
    'fetch',
    vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const url = new URL(typeof input === 'string' ? input : input instanceof URL ? input.href : input.url);
      calls.push({ url: url.href, headers: new Headers(init?.headers) });
      if (url.hostname === 'oauth.battle.net') {
        return Response.json({ access_token: 'token-de-blizzard', expires_in: 86399 });
      }
      const custom = handler(url);
      if (custom) return custom;
      if (url.pathname.endsWith('/equipment')) return Response.json({ equipped_items: [{ item: { id: 19019 } }] });
      if (url.pathname.endsWith('/character-media')) {
        return Response.json({ assets: [{ key: 'main-raw', value: 'https://render.worldofwarcraft.com/x.png' }] });
      }
      if (url.pathname.startsWith('/data/wow/media/item/')) {
        return Response.json({ assets: [{ key: 'icon', value: 'https://render.worldofwarcraft.com/icon.jpg' }] });
      }
      if (url.pathname.startsWith('/profile/wow/character/')) return Response.json({ name: 'Diegoz', level: 60 });
      return new Response('no mock', { status: 500 });
    }),
  );
  return calls;
}
