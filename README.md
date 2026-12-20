<p align="center"><img src="docs/icono.png" width="96" alt="Icono de Partituras"></p>

<h1 align="center">Partituras</h1>

<p align="center"><b>Busca partituras libres de música clásica, reconoce la obra que suena y guárdalas para leerlas sin conexión</b></p>

<p align="center"><img alt="versión: 0.3" src="https://img.shields.io/badge/versi%C3%B3n-0.3-7A2E3B"> <img alt="Android: 12+" src="https://img.shields.io/badge/Android-12%2B-3DDC84?logo=android&logoColor=white"> <img alt="GrapheneOS: sin Google" src="https://img.shields.io/badge/GrapheneOS-sin%20Google-1A73E8"> <img alt="Kotlin: Compose" src="https://img.shields.io/badge/Kotlin-Compose-7F52FF?logo=kotlin&logoColor=white"></p>

App de Android, pensada sobre todo para **piano**, que busca a la vez en las dos grandes
bibliotecas de partituras libres y deja leerlas en el móvil. Es la hermana de
[Letras](https://github.com/baltamir1978/Letrasdroid): donde Letras reconoce la canción y enseña su
letra, Partituras reconoce la obra y busca su partitura.

## Descargar

El APK firmado de la última versión está en **[Releases](../../releases/latest)**: se descarga y se abre en el móvil.

## Qué hace

- **Buscador** en [IMSLP](https://imslp.org) (casi toda la música clásica de dominio público, en
  PDF de ediciones antiguas) y en [Mutopia](https://www.mutopiaproject.org) (partituras grabadas de
  nuevo con LilyPond, con PDF y MIDI). Basta con escribir como se habla: «chopin nocturne op 9»,
  «satie gymnopédie», «bwv 846», «mozart sonata kv 545». La app reescribe la consulta como la
  entiende IMSLP.
- **Sólo piano**: un filtro (activado por defecto) que se queda con las obras y arreglos para piano.
- **Reconoce lo que suena** con Shazam y busca su partitura. Reconoce grabaciones, no música tocada
  en directo. Para no enviar audio, la huella se calcula en el móvil, como en Letras.
- **Escribir notas**: toca o canta una melodía y la va escribiendo en un pentagrama doble (claves de
  sol y fa), con la nota que suena en grande y una aguja de afinador. Se puede escuchar lo escrito y
  compartirlo en **ABC** o **MIDI** para corregirlo en otra app (MuseScore, por ejemplo). Detecta una
  nota a la vez, como un afinador: sirve para melodías, no para acordes. Es un borrador.
- **Bandas sonoras y música actual**: tienen derechos de autor y no están en IMSLP ni en Mutopia.
  Para ellas hay enlaces a la búsqueda de MuseScore, Musicnotes y YouTube. Si lo reconocido no es
  clásica, esos enlaces salen primero.
- **Ficha de cada obra de IMSLP**: compositor, opus, año, instrumentos y todas sus ediciones,
  separadas por movimientos y arreglos, con editor, editorial y licencia.
- **Visor de PDF** con dos modos: desplazamiento continuo con zoom, o **atril**, una página entera en
  la pantalla, que se pasa tocando el borde derecho (o el izquierdo para volver), con zoom de pellizco.
  Recuerda la página por la que ibas y no deja que se apague la pantalla.
  También puede abrir el PDF con otra app y, en las partituras de Mutopia, **reproducir el MIDI**.
- **Biblioteca**: lo que abres se guarda para leerlo sin conexión, con favoritas.
- **Búsquedas recientes**, a un toque.
- Modo claro y oscuro, 6 idiomas (es, en, fr, de, it, pt). Sin cuentas ni analítica.

### Sobre IMSLP y su comprobación

IMSLP pide a veces comprobar que eres una persona (un captcha), o aceptar su aviso legal, antes de
dar un PDF. La app no se lo salta: te enseña su página, la resuelves una vez y la descarga sigue
sola. Las siguientes descargas ya no lo piden.

Lo que es de dominio público depende del país. IMSLP lo avisa en cada obra, y cada partitura dice
su licencia.

## Pila

Kotlin + Jetpack Compose (Material 3 Expressive), para **Android 12 o posterior**, también en
**GrapheneOS**: no usa los servicios de Google. Los PDF se pintan con el `PdfRenderer` del propio
Android, sin librerías aparte.

## Compilar

```sh
Tools/instalar-entorno.sh      # JDK 17, Android SDK y Gradle en ~/Android, sin sudo
./gradlew testDebugUnitTest lintDebug assembleRelease
```

Hace falta clonar también [droid-common](https://github.com/baltamir1978/droid-common) **en la
carpeta de al lado** (`../droid-common`): el código que comparten las apps de Android, que Gradle
incluye desde ahí. En cada push, GitHub Actions pasa las pruebas y el lint
(`.github/workflows/android.yml`).

La release se firma con una clave que vive fuera del repositorio (`~/.android/claves/`); sin ella
sale sin firmar.

## Créditos

Partituras de [IMSLP / Petrucci Music Library](https://imslp.org) y del
[Mutopia Project](https://www.mutopiaproject.org), con sus licencias. Reconocimiento: Shazam, con la
huella traducida de [shazamio](https://github.com/shazamio/ShazamIO) (MIT) y
[SongRec](https://github.com/marin-m/SongRec). Shazam no tiene una API pública para esto: si cambia
la suya, el reconocimiento deja de funcionar.
