import { DurableObject } from 'cloudflare:workers';
import type { Env } from './env';

/** Un objeto por instalación: cuenta las peticiones de personaje en la última hora y el último día. */
export class InstallLimiter extends DurableObject<Env> {
  constructor(ctx: DurableObjectState, env: Env) {
    super(ctx, env);
    ctx.storage.sql.exec('CREATE TABLE IF NOT EXISTS hits (t INTEGER NOT NULL)');
  }

  /** Registra una petición si no se pasa de los topes. Devuelve los segundos de espera si se rechaza. */
  async hit(perHour: number, perDay: number, now = Date.now()): Promise<{ ok: true } | { ok: false; retryAfter: number }> {
    const sql = this.ctx.storage.sql;
    const hour = now - 3_600_000;
    const day = now - 86_400_000;
    sql.exec('DELETE FROM hits WHERE t < ?', day);
    const inHour = sql.exec('SELECT t FROM hits WHERE t >= ? ORDER BY t', hour).toArray() as { t: number }[];
    const all = sql.exec('SELECT t FROM hits ORDER BY t').toArray() as { t: number }[];
    if (inHour.length >= perHour) return { ok: false, retryAfter: Math.max(1, Math.ceil((inHour[0].t + 3_600_000 - now) / 1000)) };
    if (all.length >= perDay) return { ok: false, retryAfter: Math.max(1, Math.ceil((all[0].t + 86_400_000 - now) / 1000)) };
    sql.exec('INSERT INTO hits (t) VALUES (?)', now);
    return { ok: true };
  }
}
