import type { Env } from './env';
import { signJwt, verifyJwt } from './jwt';
import { getCharacter, getItemIcons, UpstreamError } from './blizzard';
import { isInstallId, parseIds, parseRegion, parseSlug } from './validate';
import type { InstallLimiter } from './limiter';

export { InstallLimiter } from './limiter';

function json(body: unknown, status = 200, headers: Record<string, string> = {}): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json; charset=utf-8', 'Cache-Control': 'no-store', ...headers },
  });
}

const error = (status: number, code: string, headers: Record<string, string> = {}) => json({ error: code }, status, headers);

function clientIp(request: Request): string {
  return request.headers.get('CF-Connecting-IP') ?? 'unknown';
}

async function limited(binding: Env['API_LIMIT'], key: string): Promise<boolean> {
  if (!binding) return false;
  const { success } = await binding.limit({ key });
  return !success;
}

async function session(request: Request, env: Env): Promise<Response> {
  if (await limited(env.SESSION_LIMIT, clientIp(request))) return error(429, 'rate_limited', { 'Retry-After': '60' });
  let body: { installId?: unknown };
  try {
    body = await request.json();
  } catch {
    return error(400, 'bad_request');
  }
  if (!isInstallId(body.installId)) return error(400, 'bad_request');
  const days = Math.min(Math.max(Number(env.JWT_TTL_DAYS) || 30, 1), 90);
  const { token, exp } = await signJwt(body.installId.toLowerCase(), env.JWT_SECRET, days * 86_400);
  return json({ token, expiresAt: exp });
}

async function authenticate(request: Request, env: Env): Promise<string | Response> {
  const header = request.headers.get('Authorization') ?? '';
  const match = /^Bearer (\S{20,2000})$/.exec(header);
  const claims = match ? await verifyJwt(match[1], env.JWT_SECRET) : null;
  if (!claims) return error(401, 'unauthorized');
  if (await limited(env.API_LIMIT, claims.sub)) return error(429, 'rate_limited', { 'Retry-After': '60' });
  return claims.sub;
}

async function character(installId: string, env: Env, regionRaw: string, slugRaw: string): Promise<Response> {
  const region = parseRegion(regionRaw);
  const slug = parseSlug(decodeURIComponentSafe(slugRaw));
  if (!region || !slug) return error(400, 'bad_request');
  const stub = env.INSTALLS.get(env.INSTALLS.idFromName(installId)) as unknown as DurableObjectStub<InstallLimiter>;
  const verdict = await stub.hit(Number(env.CHARACTER_PER_HOUR) || 3, Number(env.CHARACTER_PER_DAY) || 30);
  if (!verdict.ok) return error(429, 'install_limit', { 'Retry-After': String(verdict.retryAfter) });
  const data = await getCharacter(env, region, slug);
  return data ? json(data) : error(404, 'not_found');
}

async function items(env: Env, url: URL): Promise<Response> {
  const region = parseRegion(url.searchParams.get('region'));
  const ids = parseIds(url.searchParams.get('ids'));
  if (!region || !ids) return error(400, 'bad_request');
  return json({ icons: await getItemIcons(env, region, ids) });
}

function decodeURIComponentSafe(value: string): string {
  try {
    return decodeURIComponent(value);
  } catch {
    return '';
  }
}

export default {
  async fetch(request: Request, env: Env): Promise<Response> {
    const url = new URL(request.url);
    try {
      if (request.method === 'POST' && url.pathname === '/v1/session') return await session(request, env);
      if (request.method !== 'GET') return error(405, 'method_not_allowed', { Allow: 'GET, POST' });

      const who = await authenticate(request, env);
      if (who instanceof Response) return who;

      const route = /^\/v1\/character\/([a-z]{2})\/([^/]{1,200})$/.exec(url.pathname);
      if (route) return await character(who, env, route[1], route[2]);
      if (url.pathname === '/v1/media/items') return await items(env, url);
      return error(404, 'not_found');
    } catch (e) {
      if (e instanceof UpstreamError) {
        return error(e.status, 'upstream', e.retryAfter ? { 'Retry-After': String(e.retryAfter) } : {});
      }
      console.error('error inesperado', e instanceof Error ? e.message : e);
      return error(500, 'internal');
    }
  },
} satisfies ExportedHandler<Env>;
