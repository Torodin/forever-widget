import { defineWorkersConfig } from '@cloudflare/vitest-pool-workers/config';

export default defineWorkersConfig({
  test: {
    poolOptions: {
      workers: {
        wrangler: { configPath: './wrangler.toml' },
        miniflare: {
          bindings: {
            BLIZZARD_CLIENT_ID: 'test-id',
            BLIZZARD_CLIENT_SECRET: 'test-secret',
            JWT_SECRET: 'secreto-de-prueba-que-no-es-real-0123456789',
          },
        },
      },
    },
  },
});
