export interface RateLimit {
  limit(options: { key: string }): Promise<{ success: boolean }>;
}

export interface Env {
  BLIZZARD_CLIENT_ID: string;
  BLIZZARD_CLIENT_SECRET: string;
  JWT_SECRET: string;
  JWT_TTL_DAYS?: string;
  CHARACTER_PER_HOUR?: string;
  CHARACTER_PER_DAY?: string;
  INSTALLS: DurableObjectNamespace;
  // Opcionales: si el plan no los ofrece, el Worker sigue funcionando sin ellos.
  SESSION_LIMIT?: RateLimit;
  API_LIMIT?: RateLimit;
}
