import type { Env } from './env';
import { TtlCache } from './cache';
import type { Region } from './validate';

const UA = 'forever-widget-proxy/1.0 (+https://github.com/Torodin/forever-widget)';
const CHARACTER_TTL = 30 * 60_000;
const MEDIA_TTL = 24 * 60 * 60_000;
const BACKOFF_MS = 60_000;

export class UpstreamError extends Error {
  constructor(public status: number, public retryAfter?: number) {
    super(`upstream ${status}`);
  }
}

let token: { value: string; expires: number } | null = null;
let blockedUntil = 0;
const characters = new TtlCache<CharacterData>(300);
const media = new TtlCache<string | null>(2000);

export function resetState(): void {
  token = null;
  blockedUntil = 0;
  characters.clear();
  media.clear();
}

export interface CharacterData {
  profile: unknown;
  equipment: unknown | null;
  renderUrl: string | null;
  fetchedAt: string;
}

async function accessToken(env: Env, force = false): Promise<string> {
  const now = Date.now();
  if (!force && token && token.expires > now + 60_000) return token.value;
  const basic = btoa(`${env.BLIZZARD_CLIENT_ID}:${env.BLIZZARD_CLIENT_SECRET}`);
  const res = await fetch('https://oauth.battle.net/token', {
    method: 'POST',
    headers: { Authorization: `Basic ${basic}`, 'Content-Type': 'application/x-www-form-urlencoded', 'User-Agent': UA },
    body: 'grant_type=client_credentials',
  });
  if (!res.ok) throw new UpstreamError(res.status === 401 || res.status === 400 ? 502 : 503);
  const data = (await res.json()) as { access_token: string; expires_in: number };
  token = { value: data.access_token, expires: now + data.expires_in * 1000 };
  return token.value;
}

async function api(env: Env, region: Region, path: string, namespace: string): Promise<unknown | null> {
  if (Date.now() < blockedUntil) throw new UpstreamError(503, Math.ceil((blockedUntil - Date.now()) / 1000));
  const url = `https://${region}.api.blizzard.com${path}?namespace=${namespace}-${region}&locale=es_ES`;
  for (let attempt = 0; attempt < 2; attempt++) {
    const res = await fetch(url, { headers: { Authorization: `Bearer ${await accessToken(env, attempt > 0)}`, 'User-Agent': UA } });
    if (res.status === 401 && attempt === 0) continue; // token caducado: se renueva y se repite una vez
    if (res.status === 404 || res.status === 403) return null;
    if (res.status === 429 || res.status >= 500) {
      blockedUntil = Date.now() + BACKOFF_MS;
      throw new UpstreamError(503, BACKOFF_MS / 1000);
    }
    if (!res.ok) throw new UpstreamError(502);
    return res.json();
  }
  throw new UpstreamError(502);
}

function asset(mediaJson: unknown, key: string): string | null {
  const assets = (mediaJson as { assets?: { key: string; value: string }[] } | null)?.assets;
  const found = assets?.find((a) => a.key === key)?.value;
  if (!found) return null;
  return found.includes('://') ? found : `https://${found}`;
}

export async function getCharacter(env: Env, region: Region, slug: string): Promise<CharacterData | null> {
  const cacheKey = `${region}/${slug}`;
  const hit = characters.get(cacheKey);
  if (hit) return hit;
  const base = `/profile/wow/character/${encodeURIComponent(slug)}`;
  const profile = await api(env, region, base, 'profile-forever');
  if (profile === null) return null;
  const [equipment, mediaJson] = await Promise.all([
    api(env, region, `${base}/equipment`, 'profile-forever'),
    api(env, region, `${base}/character-media`, 'profile-forever'),
  ]);
  const data: CharacterData = {
    profile,
    equipment,
    renderUrl: asset(mediaJson, 'main-raw') ?? asset(mediaJson, 'main-sd-raw'),
    fetchedAt: new Date().toISOString(),
  };
  characters.set(cacheKey, data, CHARACTER_TTL);
  return data;
}

export async function getItemIcons(env: Env, region: Region, ids: number[]): Promise<Record<string, string | null>> {
  const out: Record<string, string | null> = {};
  await Promise.all(
    ids.map(async (id) => {
      const key = `${region}/${id}`;
      const hit = media.get(key);
      if (hit !== undefined) {
        out[id] = hit;
        return;
      }
      const json = await api(env, region, `/data/wow/media/item/${id}`, 'static-forever');
      const url = asset(json, 'icon');
      media.set(key, url, MEDIA_TTL);
      out[id] = url;
    }),
  );
  return out;
}
