# Proxy de Forever Widget (Cloudflare Worker)

Guarda el secreto de Blizzard y responde solo a lo que necesita el widget: datos públicos de un
personaje de WoW Forever y los iconos de su equipo. La app no necesita (ni conoce) las credenciales.

## Endpoints

Todos devuelven JSON. Menos `POST /v1/session`, exigen `Authorization: Bearer <token>`.

| Método y ruta | Qué hace |
| --- | --- |
| `POST /v1/session` con `{"installId":"<uuid>"}` | Devuelve `{token, expiresAt}`: un JWT de sesión (30 días). Limitado por IP. |
| `GET /v1/character/{eu\|us}/{nombre}-{apellido}` | `{profile, equipment, renderUrl, fetchedAt}` (3 llamadas a Blizzard, caché de 30 min). Limitado por instalación: 3 por hora y 30 al día. |
| `GET /v1/media/items?region=eu&ids=1,2,3` | `{icons: {id: url}}` para hasta 40 objetos (caché de 24 h). |

Cualquier otra ruta o método responde 404/405. El Worker construye él mismo cada URL de Blizzard; nunca
reenvía rutas ni parámetros recibidos.

## Qué protege y qué no

- El token de Blizzard vive solo en la memoria del Worker. El secreto es un *secret* de Cloudflare.
- El JWT **identifica** una instalación, pero no prueba que la app sea auténtica: quien conozca el
  protocolo puede pedir sesiones. Lo frenan el límite por IP y el de cada instalación. Una comprobación
  con Play Integrity está prevista para la versión 1.5.
- Cada petición que llega al Worker cuenta para los 100.000 diarios del plan gratuito, aunque se rechace.
  Los límites del Worker protegen la cuota de Blizzard, no la de Cloudflare. Para rechazar antes de llegar
  al Worker haría falta un dominio propio en Cloudflare y una regla de WAF.
- Si Blizzard responde 429 o error de servidor, el Worker deja de preguntarle 60 s y responde 503 con `Retry-After`.

## Desplegar tu propio proxy

1. Crea una cuenta gratuita en https://dash.cloudflare.com y, en **Workers y Pages**, elige tu subdominio
   `workers.dev` si te lo pide.
2. Crea un cliente en https://develop.battle.net/access/clients y apunta el Client ID y el Client Secret.
3. En Cloudflare, **My Profile → API Tokens → Create Token**, con la plantilla **Edit Cloudflare Workers**.
   Apunta también tu **Account ID** (en la página de Workers).
4. Genera un secreto para las sesiones: `openssl rand -base64 48`.
5. Haz un *fork* del repositorio y en **Settings → Secrets and variables → Actions** crea estos secretos:
   `CLOUDFLARE_API_TOKEN`, `CLOUDFLARE_ACCOUNT_ID`, `BLIZZARD_CLIENT_ID`, `BLIZZARD_CLIENT_SECRET`, `JWT_SECRET`.
6. Lanza el workflow **Worker** (Actions → Worker → Run workflow) sobre `main`. Ejecuta los tests, despliega y sube
   los secretos. La dirección será `https://forever-widget.<tu-subdominio>.workers.dev`.
7. Comprueba que responde: `curl -X POST https://forever-widget.<tu-subdominio>.workers.dev/v1/session -d '{"installId":"3f2b8c1e-5d4a-4e7b-9a10-6c2d8e9f0a11"}'` debe devolver un token.
8. En la app, **Avanzado → Mi propio proxy**, escribe esa dirección.

Si tu plan no admite el *Rate Limiting binding*, borra las dos secciones `[[ratelimits]]` de
`wrangler.toml`: el Worker funciona igual, sin el límite por IP.

**Nunca** pegues los secretos en un chat, un issue o un archivo del repositorio.

## Desarrollo

```bash
cd worker
npm ci
npm run typecheck
npm test
# Para probar en local, crea worker/.dev.vars (ignorado por git) con:
#   BLIZZARD_CLIENT_ID=...
#   BLIZZARD_CLIENT_SECRET=...
#   JWT_SECRET=...
npm run dev
```
