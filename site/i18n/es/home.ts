import type en from "../en/home";

/** The landing page, its demo video and its two figures. */
const home = {
  "hero.title": "Tu laptop, desde el otro lado de la sala.",
  "hero.download": "Descargar",

  "demo.title": "Míralo en tres minutos",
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

  "features.title":
    "Diales en las esquinas, botones arriba y el resto es tu panel táctil.",
  "features.lede":
    "Empieza a deslizar en una esquina y girarás ese dial hasta que levantes el dedo. Toca un botón de arriba o un control multimedia para pulsarlo. Toca en cualquier otro sitio para mover el puntero.",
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
    "Controles › Estadísticas muestra el procesador, la memoria, los discos, la batería y la velocidad de red de una laptop o de este teléfono, con una prueba de velocidad que inicias tú. En la laptop, activa «Mostrar estadísticas del sistema en el teléfono» en Integraciones › Estadísticas….",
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

  "how.title": "El teléfono y la laptop hablan directamente. Sin cuenta ni servidor.",
  "how.lede":
    "Otras apps de control solo envían teclas multimedia, o piden una cuenta y un servidor solo para cambiar el volumen. Edgepad es ante todo un control remoto. Ver pantallas y cámaras es un extra, y funciona solo entre tus dos dispositivos.",
  "how.pair.title": "Vincula una vez, como unos auriculares",
  "how.pair.body":
    "Vincula el teléfono en la configuración de Bluetooth de la laptop y confirma el código en ambos lados. No hay cuenta. Wi-Fi y USB son opcionales, están desactivados hasta que los activas en el menú de la laptop y usan un código de vinculación de un solo uso. La laptop pregunta ¿Confiar en NAME? una vez; puedes olvidar un teléfono después en Seguridad….",
  "how.send.title": "El teléfono envía toques, la laptop actúa",
  "how.send.body":
    "El teléfono convierte cada toque en un mensaje pequeño, como mover, hacer clic o desplazar. La laptop decide qué hace cada mensaje, así que un teléfono puede pedir una acción pero nunca inventar una. Un teléfono vinculado es un dispositivo de entrada de confianza: confía solo en los tuyos.",
  "how.report.title": "La laptop responde con su estado",
  "how.report.body":
    "El volumen, el brillo y lo que está sonando vuelven al teléfono, para que las reglas vayan al compás de la laptop. Los detalles del protocolo están en la documentación.",
  "how.protocol": "El protocolo en red, byte a byte",

  "beam.phone": "Teléfono",
  "beam.phoneDetail": "Reconoce el toque",
  "beam.link": "Conexión",
  "beam.linkDetail": "Bluetooth, o Wi-Fi y USB si están activos",
  "beam.laptop": "Laptop",
  "beam.laptopDetail": "Ejecuta la acción",
  "beam.caption":
    "Tus toques van a la laptop. El volumen, el silencio, el brillo y lo que suena vuelven.",

  "figure.volume": "VOL",
  "figure.brightness": "BRILLO",
  "figure.scrub": "AVANCE",
  "figure.zoom": "ZOOM",
  "figure.trackpad": "Panel táctil",

  "limits.title": "Lo que no hace.",
  "limits.lede":
    "Bluetooth tiene límites. Es el precio de no tener un servidor en medio. Nada se oculta por ser incómodo.",
  "limits.link":
    "La conexión habitual es Bluetooth, así que ambos dispositivos lo necesitan. No llega a otra habitación ni a internet. Wi-Fi y USB son opcionales. Se probaron con un teléfono Android y una laptop con Windows, no con una Mac ni una laptop con Linux.",
  "limits.testing":
    "Mac y Linux siguen en pruebas, así que úsalos bajo tu propio riesgo. Las apps de Android y Windows se han usado en dispositivos reales. Las de Mac y Linux se comprueban sobre todo con pruebas automáticas en CI. La compilación de Linux arm64 nunca se ha ejecutado en un dispositivo.",
  "limits.release":
    "Instala las apps del teléfono y de la laptop de la misma versión. Una app 6.x usa el protocolo 7. Rechaza una app más antigua y dice cuál actualizar.",
  "limits.system":
    "Algunas funciones dependen del sistema. El teléfono solo muestra notificaciones de laptops con Windows y Linux. En Android 9 el teléfono no puede enviar su sonido a la laptop. Los perfiles de app funcionan en Windows, Mac y Linux con X11. El panel del portapapeles Win+Alt+V solo está en Windows. En Windows 10, Zoom, Teams y los navegadores ven la webcam, pero la app Cámara de Windows no.",
  "limits.requirements":
    "La laptop necesita Windows 10 versión 2004 o posterior (64 bits), macOS 13 o posterior, o Linux de 64 bits con BlueZ. El teléfono necesita Android 9 o posterior.",
  "limits.unsigned":
    "Edgepad.exe no está firmado con certificado de código, así que SmartScreen avisa la primera vez que lo ejecutas.",
  "limits.gamepad":
    "Para actuar como un mando real, el gamepad necesita ViGEmBus, un controlador firmado de otro fabricante que instalas tú. Su autor lo archivó en noviembre de 2023. No recibe actualizaciones, pero sigue firmado y funciona. Sin él, el gamepad envía teclas de teclado, y la laptop le dice al teléfono cuál de las dos cosas está haciendo.",
  "limits.elevated":
    "El Administrador de tareas y otras apps ejecutadas como administrador ignoran el teléfono, salvo que Edgepad también se ejecute como administrador. El teléfono nunca puede llegar a la pantalla de bloqueo, los avisos de UAC ni Ctrl+Alt+Supr.",
  "limits.all": "Todos los límites conocidos, uno a uno",

  "proof.title": "Lo que dicen quienes lo usan a diario",
  "proof.video": "Vídeo en YouTube",
  "proof.videoLanguage": "En portugués",
  "proof.numbers": "Cifras medidas",
  "proof.response": "Tiempo de respuesta de ida y vuelta (mediana y rango)",
  "proof.wifi": "Wi-Fi",
  "proof.bluetooth": "Bluetooth",
  "review.source": "Fuente",

  "get.title":
    "Consigue Edgepad {version}: una app para la laptop y otra para el teléfono.",
  "get.lede":
    "Instala siempre ambas de la misma versión. Si no coinciden, Edgepad te dice cuál actualizar.",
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
    "La app de Windows es la que se ha usado en una laptop real. La de Mac se ha compilado y pasado pruebas unitarias en CI, y la de Linux todavía no se ha visto funcionando en una laptop Linux. Espera fallos menores y cuéntanos lo que encuentres. En un Mac, la app de la laptop es {mac}; macOS la bloquea al principio, así que elige Abrir de todos modos en Configuración del Sistema > Privacidad y seguridad. En Linux es {linux}{arm}, instalada con sudo ./install.sh.",
  "get.testingArm": "(o {file} en un equipo ARM)",
  "get.testingSteps": "Pasos de instalación en Mac y Linux",
  "get.windows": "Descargar para Windows",
  "get.android": "Descargar para Android",
  "get.all": "Todas las descargas",
  "get.guide": "Guía de instalación completa",
  "get.free":
    "Gratis y bajo licencia MIT. No hay cuenta que crear, ni servidor al que conectarse, ni nada que se envíe de vuelta: ambas apps están en el repositorio, y la versión se compila desde él con GitHub Actions.",
  "hero.sub":
    "Edgepad convierte un teléfono Android en panel táctil, mando multimedia y panel de control para tu portátil Windows, Mac o Linux.",
  "hero.demo": "Ver la demo",
  "stage.hint": "Pruébalo: arrastra sobre el teléfono.",
  "how.facts":
    "Los dos se emparejan una vez y luego hablan por un enlace directo. Wi-Fi y USB son opcionales y solo hacen falta para pantallas y cámaras; no hay cuenta, ni servidor, ni telemetría, con licencia MIT.",
  "review.rating": "{rating} de 5",
  "feature.screen.title": "La pantalla del portátil en el teléfono",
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
  "demo.earlier": "El video muestra una versión anterior de Edgepad.",
  "feature.screens.title": "Pantallas, en ambos sentidos",
  "feature.screens.body":
    "Mira y toca la pantalla de la laptop en el teléfono (Windows, Mac o Linux con X11), o muestra la pantalla del teléfono en una laptop con Windows, por Wi-Fi o USB. Una laptop bloqueada nunca se muestra. Android pregunta cada vez, y el control desde la laptop está apagado hasta que lo actives.",
  "feature.remote.title": "Mini mando desde la notificación",
  "feature.remote.body":
    "Toca «Mando» en la notificación: multimedia, volumen y un panel táctil sobre cualquier app.",
  "feature.autoKeyboard.title": "Teclado que se abre solo",
  "feature.autoKeyboard.body":
    "Haz clic en un cuadro de texto de la laptop desde el panel táctil y aparece el teclado.",
  "feature.keyboardPad.title": "Teclado y panel táctil juntos",
  "feature.keyboardPad.body":
    "Un panel táctil junto a las teclas, o debajo en una tablet en vertical.",
  "feature.dialStyles.title": "Estilo de reglas",
  "feature.dialStyles.body": "Esquinas, Vertical, Horizontal o Las 8.",
  "intro.skip": "Saltar intro",
  "header.try": "Probar",
  "badge.free": "Gratis y de código abierto",
  "badge.account": "Sin cuenta",
  "badge.server": "Sin servidor",
  "try.title": "Pruébalo aquí mismo",
  "try.lede":
    "Un modelo que funciona del teléfono y del portátil que controla. No se toca nada de tu ordenador real.",
  "try.phone": "El teléfono",
  "try.laptop": "El portátil",
  "try.hint":
    "Desliza por una esquina para girar su dial, tócalo para su acción y mantenlo pulsado para cambiarlo. Un dedo en el panel táctil mueve el puntero.",
  "try.ask": "Toca para usar el panel táctil",
  "try.reset": "Restablecer",
  "try.apps": "APPS",
  "try.tabs": "PESTAÑAS",
  "try.controls": "Controles",
  "try.type": "Escribir texto",
  "try.settings": "Ajustes",
  "try.lock": "Bloquear",
  "try.back": "Atrás",
  "try.presenter": "Presentador",
  "try.clipboard": "Portapapeles",
  "try.send": "Enviar",
  "try.annotate": "Anotar",
  "try.prevSlide": "Diapositiva anterior",
  "try.nextSlide": "Diapositiva siguiente",
  "try.laser": "Arrastra aquí para señalar",
  "try.sleep": "Suspender",
  "try.restart": "Reiniciar",
  "try.shutdown": "Apagar",
  "try.cancel": "Cancelar",
  "try.wake": "Activar",
  "try.restarting": "Reiniciando en {seconds} s",
  "try.shuttingDown": "Apagando en {seconds} s",
  "try.received": "{name} enviado al portátil",
  "try.pasted": "Pegado en el portátil",
  "try.clear": "Borrar",
  "try.draw": "Dibujar en la pantalla del portátil",
  "try.play": "Reproducir o pausar",
  "try.previous": "Pista anterior",
  "try.next": "Pista siguiente",
  "try.hideDials": "Ocultar diales",
  "try.hideMedia": "Ocultar multimedia",
  "try.clock": "Reloj",
  "try.locked": "Bloqueado",
  "try.asleep": "En suspensión",
  "try.muted": "Silenciado",
  "try.space": "espacio",
  "try.delete": "Borrar carácter",
  "filter.label": "Filtrar funciones",
  "filter.core": "Esenciales",
  "filter.control": "Control",
  "filter.screens": "Pantallas",
  "filter.sharing": "Compartir",
  "filter.all": "Todo",
} satisfies Record<keyof typeof en, string>;

export default home;
