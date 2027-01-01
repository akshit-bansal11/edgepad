import type en from "../en/home";

/** The landing page, its demo video and its two figures. */
const home = {
  "hero.title": "Tu laptop, desde el otro lado de la sala.",
  "hero.download": "Descargar",

  "demo.title": "Un recorrido por una versión anterior, en menos de tres minutos.",
  "demo.captions": "Inglés (igual que los subtítulos de la imagen)",
  "demo.fallback": "Descargar el video de demostración",
  "demo.chaptersNav": "Capítulos de la demostración",
  "demo.chapters": "Capítulos",
  "demo.download": "Descargar la demostración (MP4, 13 MB)",
  "demo.chapter.what": "Qué es",
  "demo.chapter.surface": "La superficie",
  "demo.chapter.type": "Escribir y jugar",
  "demo.chapter.present": "Presentar y capturar",
  "demo.chapter.move": "Mover cosas",
  "demo.chapter.developers": "Para desarrolladores",
  "demo.chapter.small": "Detalles",
  "demo.chapter.straight": "Sin rodeos",
  "demo.chapter.get": "Descárgalo",

  "setup.title": "El escritorio donde se construye Edgepad.",
  "setup.lede":
    "El teléfono descansa en la ranura del teclado con el volumen, la pista que suena, la carga de la laptop, su velocidad de red y los límites de uso de IA en una sola pantalla.",
  "setup.deskAlt":
    "Un escritorio oscuro con un monitor, una laptop, un teclado y un ratón. Un teléfono con Edgepad está colocado en la ranura sobre el teclado.",
  "setup.phoneAlt":
    "Primer plano del teléfono con las reglas de esquina de Edgepad, reloj, anillos de uso, velocidad de red, anillos de CPU y memoria y botones multimedia.",
  "setup.screenAlt":
    "Captura de la misma pantalla de Edgepad: volumen en 35, reglas de zoom, apps y pestañas en las esquinas y una canción sonando en el centro.",

  "features.title": "Toda la pantalla del teléfono es la superficie de control.",
  "features.lede":
    "Un toque se clasifica según dónde empieza: dentro de la zona de una esquina pertenece a esa regla durante todo el gesto, sobre un elemento multimedia o un botón superior es una pulsación, y en cualquier otro lugar es el panel táctil.",
  "features.more": "Más funciones",
  "feature.dials.title": "Reglas de esquina",
  "feature.dials.body":
    "Desliza por la regla de cualquier esquina para cambiar el volumen, el brillo, el zoom y más. En sentido horario sube.",
  "feature.trackpad.title": "Panel táctil",
  "feature.trackpad.body":
    "Todo lo que queda entre las esquinas mueve el puntero. Un dedo hace clic, dos desplazan y hacen clic derecho, y tres o cuatro ejecutan lo que asignes.",
  "feature.media.title": "Multimedia",
  "feature.media.body":
    "Ve qué suena y en qué app. Anterior, reproducir/pausar y siguiente están donde los pongas. Si hay más de un reproductor abierto, desliza la tarjeta para cambiar.",
  "feature.keyboard.title": "Teclado",
  "feature.keyboard.body":
    "Un teclado completo en pantalla. Mantén pulsadas o toca las teclas modificadoras. Se abre en horizontal.",
  "feature.files.title": "Enviar archivos",
  "feature.files.body":
    "Mueve un archivo o una carpeta en ambos sentidos, de cualquier tamaño por Wi-Fi y USB y hasta 2 GB por Bluetooth, desde Controles › Enviar, el menú de compartir, o la bandeja y «Enviar a» del portátil. Varios archivos van uno tras otro, y una transferencia cortada se reanuda.",
  "feature.presenter.title": "Presentador y puntero láser",
  "feature.presenter.body":
    "Diapositiva siguiente y anterior desde el teléfono, también con las teclas de volumen. El panel láser dibuja un punto rojo en la laptop y no deja rastro.",
  "feature.stats.title": "Estadísticas",
  "feature.stats.body":
    "Controles › Estadísticas muestra el procesador, la memoria, los discos y la batería de la laptop o de este teléfono, además de la velocidad de red y una prueba de velocidad que inicias tú. Activa «Estadísticas del sistema» en la ventana Integraciones de la laptop.",
  "feature.history.title": "Historial del portapapeles",
  "feature.history.body":
    "Las últimas copias de la laptop y del teléfono. Toca una para volver a enviarla. Windows también tiene un panel del portapapeles con Win+Alt+V.",
  "feature.overlays.title": "Superposiciones",
  "feature.overlays.body":
    "Reloj, estadísticas, red y reproducción actual quedan detrás del panel táctil y nunca reciben toques, cada uno con 10 estilos o más. Ajustes › Aspecto y tacto › Superposiciones.",
  "feature.profiles.title": "Perfiles de apps",
  "feature.profiles.body":
    "Las reglas y los gestos cambian con la app en primer plano del portátil. Los perfiles automáticos vienen activados. Windows, Mac y Linux con X11.",
  "feature.airMouse.title": "Ratón aéreo",
  "feature.airMouse.body":
    "Inclina el teléfono para mover el puntero mientras apoyas un dedo en el panel táctil. Se detiene al levantar el dedo.",
  "feature.floating.title": "Diales flotantes",
  "feature.floating.body":
    "Mantén las reglas sobre otras apps en el teléfono. Necesita el permiso de Android para mostrar sobre otras apps y «Mantener la conexión».",
  "feature.power.title": "Energía",
  "feature.power.body":
    "Bloquea, suspende, hiberna, reinicia o apaga la laptop desde el panel Controles. Reiniciar y Apagar esperan 60 segundos, y puedes cancelar en el teléfono o en la laptop. Cada laptop muestra solo lo que puede hacer.",
  "feature.tile.title": "Mosaico de Configuración rápida",
  "feature.tile.body":
    "Un mosaico en la configuración rápida de Android, y botones de reproducir/pausar y volumen en la notificación de «Mantener la conexión».",
  "feature.update.title": "Actualización directa",
  "feature.update.body":
    "El teléfono ofrece «Más tarde» y «Omitir esta versión». Windows, Mac y Linux comprueban una lista firmada de hashes de archivos antes de reemplazarse.",
  "feature.notifications.title": "Notificaciones del portátil",
  "feature.notifications.body":
    "Muestra en el teléfono las notificaciones de un portátil Windows o Linux, y en el portátil las del teléfono. Ambas están desactivadas hasta que las actives.",
  "feature.ai.title": "Para desarrolladores: pantalla de desarrollador",
  "feature.ai.body":
    "Opcional, desactivada hasta conectarla en la ventana Integraciones de la laptop. Consulta límites y gasto de sesiones de Claude Code, Codex, Gemini CLI y OpenCode, y aprueba sus solicitudes desde el teléfono.",
  "feature.uses.title": "Lo que usa Edgepad",
  "feature.uses.body":
    "Una página que enumera cada permiso que piden las apps y cada destino de red, y para qué sirve cada uno. Configuración › Acerca de y actualizaciones.",
  "feature.gamepad.title": "Gamepad",
  "feature.gamepad.body":
    "Juega desde el otro lado de la sala. Con ViGEmBus en Windows funciona como un controlador real de Xbox; sin él, envía pulsaciones de teclado y lo indica.",
  "feature.bindings.title": "Tu gamepad, tus asignaciones",
  "feature.bindings.body":
    "Coloca, cambia el tamaño, etiqueta y asigna cada control. Los diseños se guardan uno por juego.",
  "feature.shapes.title": "Formas",
  "feature.shapes.body":
    "Mantén pulsado y luego dibuja una forma para ejecutar una acción o una macro. Un trazo que no coincide con nada no hace nada.",
  "feature.macros.title": "Macros",
  "feature.macros.body":
    "Botones que abren una app, un documento, una carpeta o una dirección web, pulsan un atajo, escriben texto o ejecutan un comando. Agrúpalos en carpetas, o convierte una carpeta en una escena que abre todas sus apps con un toque. Los eliges en la laptop; el teléfono solo los pulsa.",
  "feature.annotate.title": "Anotar y firmar",
  "feature.annotate.body":
    "Dibuja en la pantalla de la laptop usando el teléfono como lápiz, borra o señala con un lápiz láser que se desvanece sobre una imagen de la pantalla. O firma y guarda un PNG transparente.",
  "feature.capture.title": "Captura",
  "feature.capture.body":
    "Haz una captura de pantalla o inicia una grabación con el propio atajo de la laptop, y arrastra la región desde el teléfono.",
  "feature.clipboard.title": "Compartir portapapeles",
  "feature.clipboard.body":
    "Copia en uno, pega en el otro: texto e imágenes. Desactivado hasta que lo elijas en el primer inicio.",
  "feature.laptops.title": "Varias laptops",
  "feature.laptops.body":
    "Mantente conectado a más de una laptop y cambia con la regla Cambiar de laptop.",
  "feature.connected.title": "Mantener la conexión",
  "feature.connected.body":
    "Una notificación mantiene la conexión mientras Edgepad está minimizada. Activado por defecto; desactívalo en Configuración.",
  "feature.security.title": "Niveles de seguridad y un PIN",
  "feature.security.body":
    "Confía en un teléfono una vez, o pide también un PIN: una vez por teléfono o en cada conexión.",
  "feature.live.title": "Estado en vivo",
  "feature.live.body":
    "Las reglas muestran el volumen real, el silencio y el brillo de la laptop, y siguen los cambios hechos en ella.",

  "how.title": "Dos programas, una unión, nada en medio.",
  "how.lede":
    "Las alternativas habituales son una app de control que solo envía teclas multimedia o una app de escritorio remoto que pide una cuenta y un servidor para cambiar el volumen. Edgepad es ante todo una superficie de control: las vistas de pantalla y cámara son extras que van entre tus dos dispositivos.",
  "how.pair.title": "Vincula una vez, como unos auriculares",
  "how.pair.body":
    "Vincula el teléfono en la configuración de Bluetooth de la laptop y confirma el código en ambos lados. No hay cuenta. Wi-Fi y USB son opcionales, están desactivados hasta que los activas en el menú de la laptop y usan un código de vinculación de un solo uso. La laptop pregunta ¿Confiar en NAME? una vez; puedes olvidar un teléfono después en Seguridad….",
  "how.send.title": "El teléfono envía toques, la laptop actúa",
  "how.send.body":
    "El teléfono convierte cada toque en un mensaje pequeño, como mover, hacer clic o desplazar. La laptop decide qué hace cada mensaje, así que un teléfono puede pedir una acción pero nunca inventar una. Un teléfono vinculado es un dispositivo de entrada de confianza: confía solo en los tuyos.",
  "how.report.title": "La laptop responde con su estado",
  "how.report.body":
    "El volumen, el brillo y lo que está sonando vuelven al teléfono, para que las reglas vayan al compás de la laptop. Los detalles del protocolo están en la documentación.",
  "how.transport.title": "El transporte",
  "how.transport.body":
    "Bluetooth Classic RFCOMM por defecto: un flujo de bytes ordenado y cifrado entre dos dispositivos ya vinculados, sin servidor ni descubrimiento. Las conexiones opcionales por Wi-Fi y USB escuchan en el puerto 47321 y se vinculan una vez con un código de seis dígitos. Las tramas miden de 2 a 258 bytes y salen en una sola escritura por lote; los movimientos de puntero acumulados se fusionan en uno antes de enviarse, para que una conexión lenta se ponga al día en lugar de retrasarse.",
  "how.protocol": "El protocolo en red, byte a byte",

  "beam.phone": "Teléfono",
  "beam.phoneDetail": "Reconoce el toque",
  "beam.link": "Conexión",
  "beam.linkDetail": "Bluetooth, o Wi-Fi y USB si están activos",
  "beam.laptop": "Laptop",
  "beam.laptopDetail": "Ejecuta la acción",
  "beam.caption":
    "Las tramas van a la laptop. El volumen, el silencio, el brillo y lo que suena vuelven al teléfono.",

  "figure.label":
    "La superficie de control del teléfono: una regla en cada una de las cuatro esquinas, cuatro botones arriba, las piezas multimedia en el centro y el panel táctil en todo lo demás.",
  "figure.title": "La superficie de control del teléfono",
  "figure.volume": "VOL",
  "figure.brightness": "BRILLO",
  "figure.scrub": "AVANCE",
  "figure.zoom": "ZOOM",
  "figure.trackpad": "Panel táctil",

  "limits.title": "Lo que no hace.",
  "limits.lede":
    "Los límites propios de la conexión Bluetooth por defecto son el precio de no tener un servidor en medio. Aquí no se oculta nada porque resulte incómodo.",
  "limits.link":
    "La conexión por defecto es Bluetooth, así que ambos extremos lo necesitan, y no llega a otra habitación ni a internet. Las conexiones Wi-Fi y USB son opcionales, probadas con un teléfono Android y una laptop con Windows, no con una Mac ni con una laptop Linux.",
  "limits.testing":
    "Mac y Linux siguen en pruebas. Úsalos bajo tu propio riesgo. Las apps del teléfono Android y del portátil Windows se han usado en dispositivos reales; las de Mac y Linux se comprueban sobre todo con pruebas automáticas en CI, y la compilación Linux arm64 nunca se ha ejecutado en un dispositivo.",
  "limits.release":
    "El teléfono y el portátil deben ser de la misma versión. Una mitad 6.x usa el protocolo 7, rechaza una mitad más antigua e indica qué lado actualizar.",
  "limits.system":
    "Algunas funciones dependen del sistema: el teléfono muestra las notificaciones del portátil solo desde Windows y Linux, con Android 9 el teléfono no puede enviar su sonido al portátil, los perfiles por app funcionan en Windows, Mac y Linux con X11, y el panel del portapapeles con Win+Alt+V es de Windows. En Windows 10 la webcam es una cámara que ven Zoom, Teams y los navegadores, pero no la app Cámara de Windows.",
  "limits.requirements":
    "La app de la laptop necesita Windows 10 versión 2004 o posterior (64 bits), macOS 13 o posterior, o una laptop con Linux de 64 bits y BlueZ. La del teléfono necesita Android 9 o posterior.",
  "limits.unsigned":
    "Edgepad.exe no está firmado con certificado de código, así que SmartScreen avisa la primera vez que lo ejecutas.",
  "limits.gamepad":
    "El controlador virtual del gamepad necesita ViGEmBus, un controlador de kernel firmado de terceros que instalas por tu cuenta. Su autor lo archivó en noviembre de 2023 y no recibe actualizaciones, aunque sigue firmado y funcionando. Sin él, el gamepad envía pulsaciones de teclado, y la laptop indica al teléfono en cuál de los dos modos está.",
  "limits.elevated":
    "El Administrador de tareas y cualquier programa ejecutado como administrador ignoran al teléfono a menos que Edgepad también se ejecute como administrador. La pantalla de bloqueo, los avisos de UAC y Ctrl+Alt+Del son inaccesibles por completo.",
  "limits.all": "Todos los límites conocidos, uno a uno",

  "proof.title": "Las palabras de dos usuarios y un vídeo.",
  "proof.video": "Vídeo en YouTube",
  "proof.videoLanguage": "En portugués",
  "proof.numbers": "Cifras medidas",
  "proof.response": "Tiempo de respuesta de ida y vuelta (mediana y rango)",
  "proof.wifi": "Wi-Fi",
  "proof.bluetooth": "Bluetooth",
  "review.source": "Fuente",

  "get.title": "Ambas mitades, de la versión {version}.",
  "get.lede":
    "Instala siempre ambas de la misma versión: se rechazan en el saludo inicial cuando sus versiones de protocolo difieren, y avisan de ello. Esta versión habla el protocolo {protocol}.",
  "get.laptop": "Laptop",
  "get.laptopRequirement": "Windows 10 2004+",
  "get.laptopStep1":
    "Descárgalo. Un solo archivo autónomo de 64 bits; la laptop no necesita .NET.",
  "get.laptopStep2":
    "Ejecútalo. SmartScreen pregunta primero: Más información y luego Ejecutar de todas formas.",
  "get.laptopStep3":
    "Vive en el área de notificaciones. Activa ahí Conexiones Wi-Fi y USB si las quieres: los pasos de Wi-Fi y USB están en la guía de instalación.",
  "get.laptopStep4":
    "Opcional: instala ViGEmBus si quieres que el gamepad funcione como un controlador real. Todo lo demás funciona sin él.",
  "get.phone": "Teléfono",
  "get.phoneRequirement": "Android 9+",
  "get.phoneStep1":
    "Descárgalo y ábrelo. Si el navegador o Android avisan, permítelo: Descargar de todos modos, luego Configuración para permitir instalar, y después Instalar de todos modos si Play Protect pregunta.",
  "get.phoneStep2":
    "Permite Dispositivos cercanos en el primer inicio. Muestra las laptops ya vinculadas por Bluetooth y, si activas Wi-Fi y USB, encuentra las laptops en tu red.",
  "get.phoneStep3": "Ábrela, toca la laptop y ahí está la superficie.",
  "get.testingTitle":
    "Mac y Linux siguen en pruebas. Úsalos bajo tu propia responsabilidad.",
  "get.testingBody":
    "La app de Windows es la que se ha usado en una laptop real. La de Mac se ha compilado y pasado pruebas unitarias en CI, y la de Linux todavía no se ha visto funcionando en una laptop Linux. Espera fallos menores y cuéntanos lo que encuentres. En un Mac, la mitad de la laptop es {mac}; macOS la bloquea al principio, así que elige Abrir de todos modos en Configuración del Sistema > Privacidad y seguridad. En Linux es {linux}{arm}, instalada con sudo ./install.sh.",
  "get.testingArm": "(o {file} en un equipo ARM)",
  "get.testingSteps": "Pasos de instalación en Mac y Linux",
  "get.windows": "Descargar para Windows",
  "get.android": "Descargar para Android",
  "get.all": "Todas las descargas",
  "get.guide": "Guía de instalación completa",
  "get.free":
    "Gratis y bajo licencia MIT. No hay cuenta que crear, ni servidor al que conectarse, ni nada que se envíe de vuelta: ambas mitades están en el repositorio, y la versión se compila desde él con GitHub Actions.",
  "hero.sub":
    "Edgepad convierte un teléfono Android en panel táctil, mando multimedia y panel de control para tu portátil Windows, Mac o Linux.",
  "hero.demo": "Ver la demo",
  "stage.hint": "Pruébalo: arrastra sobre el teléfono.",
  "figure.volumeRange": "Volumen",
  "how.facts":
    "Los dos se emparejan una vez y luego hablan por un enlace directo. Wi-Fi y USB son opcionales y solo hacen falta para pantallas y cámaras; no hay cuenta, ni servidor, ni telemetría, con licencia MIT.",
  "review.rating": "{rating} de 5",
  "feature.screen.title": "La pantalla del portátil en el teléfono",
  "feature.screen.body":
    "Mírala y tócala por Wi-Fi o USB, desde un portátil Windows o Mac, o Linux con X11. Un portátil bloqueado nunca se muestra.",
  "feature.phoneScreen.title": "La pantalla del teléfono en el portátil",
  "feature.phoneScreen.body":
    "Por Wi-Fi o USB, en un portátil Windows. Android pregunta cada vez, y el control desde el portátil está desactivado hasta que lo actives.",
  "feature.webcam.title": "El teléfono como webcam",
  "feature.webcam.body":
    "Por Wi-Fi o USB, en Windows 10 y 11: elige Edgepad Camera en Zoom, Meet, Teams u OBS. La app Cámara de Windows solo la muestra en Windows 11.",
  "feature.laptopCamera.title": "La cámara del portátil en el teléfono",
  "feature.laptopCamera.body":
    "Mira la cámara de un portátil Windows por Wi-Fi o USB. Desactivada hasta que la permitas en el portátil.",
  "proof.conditions":
    "Android 13 y Windows 11. Otros dispositivos y redes dan otras cifras.",
  "proof.reconnect": "Reconexión tras un toque",
  "proof.wifi5": "Wi-Fi a 5 GHz",
  "proof.wifi24": "unos 11 ms a 2,4 GHz ({range})",
  "proof.screenValue":
    "60 imágenes por segundo al ajustarlo a 60 (58–60); unas 100 al ajustarlo a 120 en un teléfono de 120 Hz (94–107)",
  "proof.webcamValue": "unas 30 imágenes por segundo, en directo en menos de 2 s",
  "proof.files": "Archivos por Wi-Fi de 5 GHz",
  "proof.filesValue": "14–17 MB/s hacia el teléfono, 15–16 MB/s hacia el portátil",
  "proof.reconnectValue":
    "menos de 0,5 s por USB y Wi-Fi de 2,4 GHz, unos 0,5 s por Bluetooth (0,31–0,56)",
  "proof.phoneApp": "La app del teléfono",
  "proof.phoneAppValue":
    "se abre en unos 0,22 s y usa 51–65 MB de memoria mientras está conectada",
} satisfies Record<keyof typeof en, string>;

export default home;
