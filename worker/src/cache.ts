/** Caché en memoria de cada instancia del Worker. No se comparte entre instancias. */
export class TtlCache<T> {
  private map = new Map<string, { value: T; expires: number }>();
  constructor(private maxEntries = 500) {}

  get(key: string, now = Date.now()): T | undefined {
    const hit = this.map.get(key);
    if (!hit) return undefined;
    if (hit.expires <= now) {
      this.map.delete(key);
      return undefined;
    }
    return hit.value;
  }

  set(key: string, value: T, ttlMs: number, now = Date.now()): void {
    if (this.map.size >= this.maxEntries) {
      const oldest = this.map.keys().next().value;
      if (oldest !== undefined) this.map.delete(oldest);
    }
    this.map.set(key, { value, expires: now + ttlMs });
  }

  clear(): void {
    this.map.clear();
  }
}
