# PartiturasDroid — contexto del repositorio

App de Android para **buscar partituras libres de música clásica** (piano sobre todo), reconocer
con Shazam la obra que suena para buscar la suya y guardarlas para leerlas sin conexión. Nació el
15-dic-2026 como «lo mismo que Letras, pero con partituras». En el móvil se llama **Partituras**;
paquete `es.altamirano.partituras`, clave en `~/.android/claves/partituras-release.*` (con copia
en `~/Documentos/Software/ClavesAndroid`). Lo común a las apps de Android (firma, `versionCode`,
secretos, entrega) está en el `CLAUDE.md` de la carpeta de proyectos; aquí va lo propio.

No hay app de iOS de la que partir: esta es la especificación.

## Estado (20-dic-2026)

**0.3 (20-dic-2026; sin probar en el móvil): arreglos de la revisión general del código.**
- La biblioteca se escribe en disco fuera del hilo de la pantalla (pasar de página escribía en él).
- Los `.part` de descargas cortadas se borran (al fallar y al arrancar).
- **Micrófono** (reconocer la obra): un error de lectura ya no deja el bucle a tope de CPU.
- **Vista web de IMSLP**: un enlace que se toca y lleva fuera de IMSLP (publicidad) se abre en el navegador, no dentro con las cookies de la descarga. Las redirecciones a los espejos siguen igual.

**0.2 (15-dic-2026): escribir notas, modo atril, recientes y 6 idiomas.** Bruno pidió «sigue
avanzando todo lo que puedas».
- **Escribir notas** (segundo modo de Escuchar): YIN (`core/Pitch.kt`) sobre ventanas de 2048
  muestras a 16 kHz cada 512 (`data/Dictation.kt`, fuente `UNPROCESSED` si existe), `NoteTracker`
  (una nota nace tras 3 lecturas iguales), cuantización a semicorcheas con el tempo elegido
  (`core/Melody.kt`, posiciones contadas desde el principio para que el redondeo no se acumule),
  pentagrama doble dibujado a mano en un `Canvas` (sin claves: Android 12 no trae la fuente de
  símbolos musicales) y exportación a ABC (L:1/16, 4/4, ligaduras en las barras) y MIDI formato 0.
  Una voz sola: lo dice la pantalla. Probado con tonos sintéticos (pruebas); **sin probar con un
  instrumento de verdad**.
- **Modo atril** en el visor: `HorizontalPager`, tercios de la pantalla para pasar/volver/esconder la
  barra, pellizcar para ampliar (`transformable` con `canPan` sólo ampliado, para no pelearse con el
  deslizamiento del pager), doble toque para volver. Se recuerda la elección (`atril`).
- **Búsquedas recientes** (8, en las preferencias) y **fr, de, it, pt** (`values-*/strings.xml`).
- **Buscador más listo**: sigue las redirecciones de IMSLP y prueba raíces de palabra (abajo). Se
  repasó en el emulador: «fur elise», «debussy clair de lune», «satie gymnopedie», «chopin nocturne
  op 9», «mozart sonata kv 545», «liszt liebestraum», «chopin ballade 1» salen bien; «interstellar»
  no da nada en IMSLP/Mutopia (bien: es banda sonora). «bach prelude c major» saca primero Do♯ mayor.
- Probado en el emulador: escribir notas arranca y para (el emulador no tiene micrófono), modo
  atril (pasar página tocando, esconder la barra), búsquedas. Prueba de principio a fin de la
  escritura con una melodía sintética (`MelodyTest.pipelineWritesTheMelody`).

**0.1 (15-dic-2026): primera versión.** (Lo que sigue es lo de la 0.1.) Compila, pasan las pruebas y el lint, y la release abre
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
- Español e inglés (desde la 0.2, seis idiomas). Sin cuentas ni analítica.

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
- **Se siguen las redirecciones** (desde la 0.2): sin tildes muchas veces sólo casa una
  redirección («Fur elise» → «Für Elise, WoO 59», «Claire de Lune» → «Suite bergamasque»). Los
  títulos de la búsqueda se piden otra vez con `redirects=1&prop=info|categories` y se queda lo que
  resulta. **Se ordena por el tamaño** (`length`): la obra de verdad pesa decenas de KB; las de
  usuarios, poco (fuera las de menos de 300 bytes).
- **Raíces** (desde la 0.2): si nada casa, se prueba con las palabras de 7 letras o más cortadas a 5
  (`gymno*`), sólo con dos palabras o más («inter» de «interstellar» casaba con cualquier cosa).
  Mutopia busca por trozos de palabra: se le manda lo escrito y luego las raíces.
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
- ~~Detectar notas como un afinador~~: hecho en la 0.2 («Escribir notas»), para una voz.
- Polifonía (piano a dos manos): Basic Pitch, arriba.
