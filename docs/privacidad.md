# Política de privacidad – Forever Widget

_Última actualización: 18 de diciembre de 2026_

Forever Widget es un widget de Android gratuito y de código abierto que muestra un personaje de
World of Warcraft: Forever. Es un proyecto de aficionado, sin relación con Blizzard Entertainment.
Código: https://github.com/Torodin/forever-widget

## Qué hace la app con tus datos

- **Credenciales de la API de Blizzard.** Escribes tu propio Client ID y Client Secret. Se guardan
  solo en tu dispositivo, en el almacenamiento privado de la app, y solo se envían a Blizzard
  (`oauth.battle.net` y `*.api.blizzard.com`) para obtener un token y datos públicos del personaje.
- **Datos del personaje.** La app envía a la API pública de Blizzard el nombre, el apellido y la
  región que eliges, y guarda en tu dispositivo, como caché, lo que recibe (perfil, equipo, logros
  e imágenes). Esa caché se borra a los 30 días.
- **Sin servidor del desarrollador.** Esta versión no envía datos al desarrollador ni a nadie que no
  sea Blizzard. No hay cuentas, anuncios, analíticas ni seguimiento.
- **El desarrollador no recoge información personal.**

## Permisos

- `INTERNET` y `ACCESS_NETWORK_STATE`: para consultar la API de Blizzard al actualizar el widget.

## Borrar tus datos

Al desinstalar la app, o al borrar su almacenamiento en los ajustes de Android, se elimina todo lo
que guardó.

## Cambios

Si una versión futura cambia cómo se tratan los datos (por ejemplo, al usar un servidor proxy),
esta política se actualizará antes de publicarla.

## Contacto

Abre una incidencia en https://github.com/Torodin/forever-widget/issues
