# PartiturasDroid — contexto del repositorio

App de Android para **buscar partituras libres de música clásica** (piano sobre todo), reconocer
con Shazam la obra que suena para buscar la suya y guardarlas para leerlas sin conexión. Nació el
15-dic-2026 como «lo mismo que Letras, pero con partituras». En el móvil se llama **Partituras**;
paquete `es.altamirano.partituras`, clave en `~/.android/claves/partituras-release.*` (con copia
en `~/Documentos/Software/ClavesAndroid`). Lo común a las apps de Android (firma, `versionCode`,
secretos, entrega) está en el `CLAUDE.md` de la carpeta de proyectos; aquí va lo propio.

No hay app de iOS de la que partir: esta es la especificación.

## Estado (15-dic-2026)

**0.1 (15-dic-2026): primera versión.** Compila, pasan las pruebas y el lint, y la release abre
en el emulador. **Sin probar en el móvil** (ni el micrófono ni la descarga de IMSLP con su captcha,
que en el emulador sin pantalla no se puede resolver).

- **Buscar**: IMSLP y Mutopia a la vez, con «Sólo piano» (activado por defecto y recordado).
  Abajo, enlaces a MuseScore, Musicnotes, la búsqueda de IMSLP y YouTube para lo que tiene derechos.
- **Escuchar**: reconoce con Shazam (como Letras) y busca la partitura de lo reconocido. Si el
  género de Shazam no es clásica ni ópera (bandas sonoras…), los enlaces a MuseScore van primero.
- **Obra de IMSLP**: datos de la obra y sus PDF agrupados por parte y por arreglo; con «Sólo piano»
  sólo salen los arreglos «For Piano…» (no «For Violin and Piano»); «Sólo la original» los quita.
- **Visor**: `PdfRenderer` de Android, página a página, zoom por botones (hasta 3×), recuerda la
  página, pantalla encendida, abrir con otra app (`FileProvider`) y MIDI con `MediaPlayer`.
- **Biblioteca**: lo descargado, en `files/partituras/` + `biblioteca.json`; favoritas y borrar.
- Español e inglés. Sin cuentas ni analítica.

## Las fuentes (comprobado el 15-dic-2026)

| Fuente | Cómo | Qué da |
|---|---|---|
| **IMSLP** | API de MediaWiki (`imslp.org/api.php`): `list=search` con `srwhat=title` | PDF (escaneos antiguos y algunas ediciones grabadas) |
| **Mutopia** | HTML de `cgibin/make-table.cgi` (no hay API), de 10 en 10, `Instrument=Piano` | PDF A4 y MIDI de descarga directa |
| OpenScore | **No se usa**: en GitHub sólo tiene lieder y cuartetos; su piano está en musescore.com, sin API | — |
| MuseScore, Musicnotes | Sólo enlaces a su búsqueda (sin API, con derechos). MuseScore contesta 403 a `curl`: el enlace está sin probar en el móvil | — |

### Trampas de IMSLP

- **El buscador compara palabras enteras del título**, sin plurales ni acentos: «chopin nocturne
  op 9» no da nada y «chopin nocturne* Op.9» sí. `core/Query.kt` reescribe la consulta: números de
  catálogo como los escribe IMSLP (`Op.9`, `No.14`, `K.545`, `BWV 846`, `WoO 59`, `D.960`…),
  comodín en las palabras de 4 letras o más, fuera tonalidades y palabras vacías, y si no sale nada
  prueba más suelto (sin los `No.`, sólo catálogo y las dos palabras más largas…) y sin acentos.
- **Se ordena por el tamaño de la página** (`srprop=size`): la de la obra de verdad pesa decenas
  de KB; las de usuarios y las redirecciones, unos pocos bytes (fuera las de menos de 300).
- `generator=search` devuelve vacío en IMSLP: se busca con `list=search` y luego, para «Sólo
  piano», se pregunta por las categorías `For piano` / `For piano (arr)` con `clcategories`.
- **Los PDF tienen delante una comprobación anti-robots** (captcha de MTCaptcha, «IMSLP - Bot
  Check», desde 2026) y a veces el aviso de derechos. **La app no la salta**: intenta bajar con
  las cookies de la vista web; si llega HTML, abre la página en una vista web (`ImslpBrowser`)
  para que la resuelva la persona. IMSLP deja la cookie `BOT_DETECT_CLEARED` (400 días) y la app
  vuelve a pedir el PDF sola; cuando la vista web recibe el PDF como descarga, lo baja la app con
  esas cookies. **Sin probar con el captcha de verdad.**
- La página de una obra es una plantilla `{{#fte:imslppage}}` con `*****FILES*****` y
  `*****WORK INFO*****`; los arreglos van bajo `===Arrangements and Transcriptions===` con
  `=====For … (Arreglista)=====`. Lo lee `core/Imslp.kt` (`wiki()` limpia las plantillas que salen
  en los campos que se enseñan).

## Cómo está hecho

- `core/` (sin Android, con pruebas): `Query`, `Imslp`, `Mutopia`, `Song`/`Links`.
- `net/Net.kt`: Shazam (igual que en Letras, más el género), `ImslpApi`, `MutopiaApi`.
- `data/`: `Search` (estado del buscador), `Listener` (escucha hasta reconocer, se rinde a los
  30 s; sólo con la app a la vista), `Library`, `Downloads` (comprueba que un PDF empieza por `%PDF`).
- `ui/`: `App.kt` (aplicación, tema burdeos sobre papel, pestañas y pila de pantallas, `Fetcher`),
  una pantalla por fichero.
- El icono es vectorial (`drawable/ic_launcher_*.xml`, pentagrama y corchea); `docs/icono.png` se
  saca de él con `Tools/icono.py`.

## Ideas para después (habladas con Bruno el 15-dic-2026)

- **Seguir la partitura al compás** mientras suena la grabación (como la letra sincronizada de
  Letras): necesita MusicXML (Mutopia trae `.ly`, IMSLP sólo PDF) y alinear audio con partitura
  (cromagrama + DTW). Shazam da el segundo, no el compás.
- **Transcribir lo que suena** con Basic Pitch (Spotify, Apache 2.0, modelo pequeño) para lo que no
  se encuentre: un borrador, bueno con piano solo y malo con una banda.
- **Detectar notas como un afinador**: eso es detección de tono monofónica (YIN/MPM), sirve para
  una melodía a una voz (flauta, voz, una mano), no para acordes ni piano a dos manos.
