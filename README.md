# Forever Widget

Widget de Android con tu personaje de World of Warcraft: Forever: cuerpo entero,
nivel, nivel de objeto, equipo, raza, clase y hermandad.

## Puesta en marcha

1. Crea un cliente en https://develop.battle.net/access/clients.
2. Instala la APK y abre la app.
3. Escribe nombre, apellido, región, Client ID y Client Secret.
4. Mantén pulsada la pantalla de inicio, entra en Widgets y arrastra Forever Widget.

Versión 1.3: estilo de la interfaz clásica de WoW (marco fino de 3 px con esquinas cortadas,
textura oscura, ranuras de 54 px que se solapan, 8 a cada lado y las armas abajo).
Las pestañas Equipo y Logros cuelgan bajo el marco. En Logros ves tus puntos, el progreso por
categoría y los últimos logros; toca una categoría para ver los suyos.
Toca un objeto para ver su ficha; tócalo otra vez, o fuera, para cerrarla.
Toca el personaje para cambiarlo o actualizarlo al momento.
Con el widget de 2 bloques de alto (menos de unos 170 dp) se muestra solo el equipo: sin datos de abajo, logros ni pestañas.
El equipo va siempre a los lados y todo escala al redimensionar.

## Compilar

Las imágenes del diseño están en `app/src/main/res/drawable-nodpi/ui_*.png`.
Cada push lanza `.github/workflows/apk.yml`. La APK queda en la pestaña Actions,
en el artefacto `forever-widget-debug`. También se abre tal cual en Android Studio.

### Firma

El repositorio **no contiene ninguna clave**. Sin configurar nada, el workflow genera una APK de
depuración instalable. Para firmar con tu propia clave, define las variables de entorno
`FOREVER_KEYSTORE`, `FOREVER_STORE_PASSWORD`, `FOREVER_KEY_ALIAS` y `FOREVER_KEY_PASSWORD`
(en local, o como secretos del repositorio en GitHub). Nunca subas un keystore.
Las credenciales de Blizzard tampoco están en el código: se escriben en la app y quedan en el móvil.

## Datos

- API: `/profile/wow/character/{nombre}-{apellido}`, namespace `profile-forever-{region}`.
- El personaje aparece a partir de nivel 10 y los datos cambian al salir del juego.
- El widget consulta cada hora. Android puede retrasarlo para ahorrar batería.
- Logros: `/profile/wow/character/{nombre}-{apellido}/achievements`, más los datos del juego
  (`/data/wow/achievement/{id}`, `/data/wow/achievement-category/{id}`, namespace
  `static-forever-{region}`) para los puntos de cada logro y los totales por categoría.
  Esos datos se guardan en el móvil y solo se piden los logros nuevos.
- Los datos guardados caducan a los 30 días, como piden los términos de la API.

## Aviso

Proyecto personal de aficionado, sin relación con Blizzard Entertainment. World of Warcraft es
marca de Blizzard Entertainment. Los datos vienen de la API pública de Blizzard; las imágenes de
la interfaz son recreaciones propias. Licencia del código: MIT (ver `LICENSE`).

## Código

| Fichero | Qué hace |
| --- | --- |
| `BlizzardApi` | Token y peticiones |
| `Hero` | Datos del personaje |
| `Achievements`, `AchievementSync` | Logros: modelo y descarga |
| `Store` | Ajustes, descargas y caché |
| `Card` | Dibuja la tarjeta |
| `CharacterWidget` | El widget |
| `SyncJob` | Actualización en segundo plano |
| `SetupActivity` | La pantalla de la app |
