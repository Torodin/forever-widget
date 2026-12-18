# Plan: proxy en Cloudflare Worker (pendiente, no implementado)

Objetivo: publicar la app sin incluir el client secret de Blizzard.

- Cloudflare Workers gratis: 100.000 peticiones/día, 10 ms de CPU por petición, 50 subrequests.
- Blizzard: 36.000 peticiones/hora por client ID.
- Un endpoint agregado por personaje (perfil, equipo, render, logros) = 1 petición al Worker.
- Lista cerrada de endpoints, namespace y locale fijados en el servidor.
- Límite por instalación (UUID) y por IP; 2 refrescos automáticos al día y botón con 1 por hora.
- Play Integrity: una verificación por instalación y token propio del Worker.
- El secreto vive solo como secret de Wrangler.
