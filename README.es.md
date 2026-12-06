<p align="center">
  <img src="docs/logo.png" width="140" alt="NeonFox">
</p>

<h1 align="center">NeonFox</h1>

<p align="center"><a href="README.md">English</a> · <b>Español</b></p>

<p align="center">
  Descarga videos y música sin anuncios, sin suscripciones y sin marcas de agua, solo pegando el enlace.
  <br><sub>(Antes llamada Kitsu)</sub>
</p>

<p align="center">
  <img src="https://img.shields.io/github/v/release/mscripst505-sys/Descargador-videos?label=versi%C3%B3n" alt="Versión">
  <img src="https://img.shields.io/github/license/mscripst505-sys/Descargador-videos?label=licencia" alt="Licencia">
  <img src="https://img.shields.io/badge/Android-7.0%2B-3DDC84" alt="Android 7.0 o superior">
</p>

---

## Capturas

<p align="center">
  <img src="docs/capturas/inicio.jpg" width="260" alt="Pantalla de inicio con la cola de descargas">
  <img src="docs/capturas/lista.jpg" width="260" alt="Descargar una lista de reproducción completa">
</p>
<p align="center">
  <img src="docs/capturas/descargas.jpg" width="260" alt="Mis descargas con filtros y espacio libre">
  <img src="docs/capturas/opciones.jpg" width="260" alt="Opciones con la paleta de 20 colores desplegada">
</p>
<p align="center">
  <img src="docs/capturas/recientes.jpg" width="260" alt="Inicio con descargas recientes y otro color de tema">
</p>
<p align="center">
  <img src="docs/capturas/notificacion.jpg" width="420" alt="Descarga en segundo plano desde la notificación">
</p>

## Funciones

- **Descarga desde más de 1000 sitios:** TikTok, YouTube, Instagram, Facebook, X y muchos más.
- **Elige la calidad** y ve cuánto pesará cada opción antes de descargar.
- **Música en MP3** con portada, título y artista incluidos.
- **Listas de reproducción completas**, cola de descargas y **varios enlaces a la vez**.
- **Saltar patrocinios** en YouTube (opcional) y capítulos incluidos en el video.
- **Aviso de archivos pesados** antes de descargar.
- **Descargas en segundo plano:** puedes salir de la app y seguir el avance en la notificación.
- **Solo con Wi-Fi** (opcional), para no gastar tus datos móviles.
- **Subtítulos en tu idioma** incluidos en el video cuando existen.
- **Reproductor integrado:** videos a pantalla completa y música que sigue sonando con la pantalla apagada.
- **Biblioteca** con miniaturas, buscador, filtros por fecha y tipo, orden y selección múltiple.
- **Descarga rápida al compartir:** desde cualquier app, Compartir → NeonFox y eliges Video o Solo audio en una hoja a media pantalla.
- **Accesos directos** a TikTok, Instagram, Facebook, X y **tus propios sitios**, con su ícono.
- **Detecta enlaces copiados** y los que compartes desde otras apps.
- **Personalización:** modo claro u oscuro y 20 colores.
- **Motor siempre al día:** se actualiza solo para seguir funcionando cuando los sitios cambian.
- **Actualizaciones desde la app:** te avisa cuando hay versión nueva y la instala encima cuando tú lo confirmas.
- **Español e inglés**, según el idioma de tu teléfono o el que elijas.

## Instalar

**Página de descarga:** https://mscripst505-sys.github.io/Descargador-videos/

1. Ve a [**Releases**](https://github.com/mscripst505-sys/Descargador-videos/releases/latest) y descarga **NeonFox-arm64.apk** (sirve en casi todos los celulares actuales; si no instala, usa **NeonFox-armv7.apk**).
2. Ábrelo. Como NeonFox no viene de la Play Store, Android te pedirá **permitir instalar apps de esta fuente**: acéptalo solo para tu navegador o tu app de archivos.
3. Si Play Protect muestra un aviso, léelo antes de continuar: puede aparecer porque NeonFox no viene de Google Play. Instálala solo si la descargaste de este repositorio o de la página oficial. Cada versión publica el **SHA-256** de cada APK y la huella del certificado de firma para que puedas verificarla.

Las actualizaciones se instalan encima de la versión anterior, sin perder nada.

## Privacidad

NeonFox **no recopila ningún dato**: no tiene cuentas, anuncios, rastreadores ni estadísticas. Todo se guarda en tu teléfono. Lee la [política de privacidad](PRIVACIDAD.md).

## ¿Algo no funciona?

[Reporta un problema](https://github.com/mscripst505-sys/Descargador-videos/issues/new) indicando el sitio, el enlace (si se puede compartir) y una captura del error. Antes, prueba **Opciones → Motor de descarga → Actualizar**: la mayoría de los fallos se deben a que un sitio cambió.

## Cómo está hecho

- **Lenguaje:** Kotlin, con vistas XML y Material Design 3.
- **Motor de descarga:** [yt-dlp](https://github.com/yt-dlp/yt-dlp) mediante [youtubedl-android](https://github.com/yausername/youtubedl-android), con FFmpeg para unir video y audio.
- **Reproductor:** AndroidX Media3 (ExoPlayer).
- **Hecho con IA:** el código lo escribió Claude (Anthropic) a partir de las ideas, pruebas y decisiones de Felipe.
- **Compilación:** GitHub Actions compila y firma cada versión automáticamente (ver `.github/workflows`).

Para compilar por tu cuenta necesitas JDK 17 y Gradle 8.7:

```bash
gradle :app:assembleRelease
```

La versión publicada se firma con una llave privada que no forma parte del repositorio.

## Historial de cambios

Consulta [CAMBIOS.md](CAMBIOS.md).

## Aviso de uso

NeonFox es una herramienta para descargar contenido al que tienes derecho de acceder. El usuario es el único responsable del uso que le dé y de respetar los derechos de autor y los términos de cada plataforma. Los creadores de NeonFox no se hacen responsables del uso indebido de la aplicación.

## Licencia

NeonFox es software libre bajo la licencia [GPL-3.0](LICENSE).
