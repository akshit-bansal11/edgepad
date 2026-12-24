import type en from "../../en/docs/limits";

/** The known limits section on /docs. */
const limits = {
  "docs.limits.eyebrow": "Referencia",
  "docs.limits.title": "Límites conocidos",
  "docs.limits.lede":
    "Lo que no está construido, lo que no está verificado y lo que es un intercambio deliberado. Aquí no se oculta nada porque sea incómodo.",
  "docs.limits.kindNotBuilt": "sin implementar",
  "docs.limits.kindUnverified": "sin verificar",
  "docs.limits.kindAccepted": "aceptado",
  "docs.limits.rttTitle":
    "Los tiempos de respuesta se miden en un solo par de dispositivos",
  "docs.limits.rttBody":
    "El 17 de diciembre de 2026, la propia lectura de la app mostró unos 8 ms por USB, 15 ms por Wi-Fi y 36 ms por Bluetooth, entre un teléfono Android 13 y una laptop Windows. Eso es un mensaje de ida y vuelta, no el tiempo desde un toque hasta que el puntero se mueve, y otros dispositivos serán distintos.",
  "docs.limits.feelTitle": "Las constantes de tacto son suposiciones iniciales",
  "docs.limits.feelBody":
    "La ganancia del puntero, las unidades de desplazamiento por dp, y los tamaños de paso del zoom y del cambio en TrackpadRecognizer; las unidades base por dp, las unidades por paso y el tamaño de la muesca háptica en Dial; los tamaños de la regla y las profundidades de acierto en ControlSurface; la zona muerta del stick en PadAxis. Están ajustados a ojo en lugar de medidos, así que cuenta con ajustar la configuración de sensibilidad a tu gusto.",
  "docs.limits.shapesTitle":
    "Ningún trazo real se ha puntuado contra los umbrales de las formas",
  "docs.limits.shapesBody":
    "MIN_SCORE y MIN_MARGIN en Shapes deciden qué tan cerca es suficientemente cerca y por cuánto debe superar la mejor coincidencia a la segunda antes de dispararse. Ambas son suposiciones no medidas, como cualquier otra constante de tacto de aquí, y son los dos números que vale la pena ajustar si las formas se disparan con demasiada facilidad o no lo suficiente.",
  "docs.limits.vigemArchivedTitle": "ViGEmBus está archivado y sin mantenimiento",
  "docs.limits.vigemArchivedBody":
    "El controlador virtual es un controlador de kernel firmado de terceros que su autor archivó en noviembre de 2023; no recibe actualizaciones. Sigue firmado, se instala y funciona hoy, y nada de Edgepad puede cambiar eso. Edgepad ni lo distribuye ni lo instala, funciona sin él, y dice en la pantalla del gamepad en cuál de los dos modos está. Una versión de Windows que dejara de aceptar el controlador se llevaría por delante el controlador virtual y dejaría el modo teclado.",
  "docs.limits.vigemReconnectTitle":
    "Un ViGEmBus instalado a mitad de sesión no se detecta hasta que vuelves a conectar",
  "docs.limits.vigemReconnectBody":
    "El controlador se busca una vez por conexión y la respuesta se guarda, porque el teléfono envía PAD_ATTACH cada vez que se abre la pantalla del gamepad y reintentar un controlador ausente sería un sondeo y una línea de registro por cada pulsación. El costo es una reconexión después de una instalación que ya estás viendo.",
  "docs.limits.layout2xTitle":
    "Un diseño de gamepad guardado con la 2.x se rechaza, no se migra",
  "docs.limits.layout2xBody":
    "Un diseño de 2.x no tiene asignaciones de controlador que migrar, así que migrar sería una mentira; el primer diseño integrado, ahora un controlador de verdad, ocupa su lugar. Las posiciones arrastradas se pierden, una vez. La antigua clave de diseño único se sigue leyendo una vez al actualizar, así que una disposición que ya está en la codificación de 3.0 pasa a ser la primera entrada de la biblioteca en vez de perderse con ella.",
  "docs.limits.overlayTitle": "El modo superposición no está implementado",
  "docs.limits.overlayBody":
    "Un modo que dibuja solo las reglas sobre lo que haya en pantalla, mantenido vivo por un servicio en primer plano, está planeado y no existe. En el modo superposición no se puede reclamar nada frente a los gestos propios de Android, así que el gesto del asistente o el panel de notificaciones pueden robar los arrastres de las esquinas.",
  "docs.limits.backlightTitle": "Sin regla de retroiluminación del teclado",
  "docs.limits.backlightBody":
    "Se pidió. Windows no tiene una API general para la retroiluminación del teclado de una laptop: pasa por el controlador y la utilidad propios del fabricante. Iluminación dinámica de Windows solo cubre dispositivos RGB compatibles, y no se ha comprobado si el teclado de una laptop cualquiera lo es. Se deja abierto en vez de suponerlo.",
  "docs.limits.backGestureTitle":
    "El gesto de retroceso de Android gana parte del borde",
  "docs.limits.backGestureBody":
    "Se solicita la exclusión del gesto de retroceso para cada regla, pero Android respeta como máximo 200 dp por borde vertical y el borde inferior no se puede reclamar en absoluto. Con algunos diseños, partes de una regla perderán frente al gesto de retroceso con la navegación por gestos. El modo inmersivo puede suavizarlo; sin probar.",
  "docs.limits.seekingTitle": "El avance depende del reproductor",
  "docs.limits.seekingBody":
    "La posición multimedia se lee de los controles de transporte multimedia del sistema de Windows y el avance usa TryChangePlaybackPositionAsync, que se descarta donde el reproductor no lo permite. Los navegadores varían según el sitio.",
  "docs.limits.backgroundTabTitle":
    "Una pestaña del navegador en segundo plano conserva el nombre del navegador",
  "docs.limits.backgroundTabBody":
    "Solo la pestaña en primer plano da título a la ventana, así que una reproducción que suena en una pestaña en segundo plano se informa como el navegador. Una app empaquetada se identifica por su propio id en su lugar.",
  "docs.limits.elevatedTitle":
    "SendInput no llega a las ventanas con privilegios elevados",
  "docs.limits.elevatedBody":
    "Una ventana con privilegios elevados, una solicitud de UAC o el escritorio seguro rechazan en silencio la entrada inyectada. Eso es Windows protegiéndolos. Los rechazos se cuentan y se registran una vez por sesión.",
  "docs.limits.unsignedExeTitle": "Edgepad.exe no está firmado",
  "docs.limits.unsignedExeBody":
    "SmartScreen avisa en cada descarga. Es aceptable para una audiencia pequeña; es el punto de mayor abandono si alguna vez se dirige tráfico hacia la descarga.",
  "docs.limits.macAdHocTitle": "La app del Mac está firmada ad hoc y sin notarizar",
  "docs.limits.macAdHocBody":
    "El proyecto no tiene un Apple Developer ID, así que macOS rechaza la app en el primer arranque hasta que eliges «Abrir de todos modos», y trata cada versión nueva como una app distinta, así que el permiso de entrada hay que concederlo otra vez después de cada actualización. Comprueba el archivo zip con SHA256SUMS.txt.",
  "docs.limits.macHardwareTitle": "La app del Mac no se ha ejecutado en un Mac real",
  "docs.limits.macHardwareBody":
    "Se ha compilado y probado con pruebas unitarias en CI. Nada de lo que toca Bluetooth, la inyección de entrada, el audio o la pantalla se ha ejercitado en hardware, y todavía no tiene En reproducción, lectura de nivel ni controlador virtual.",
  "docs.limits.linuxHardwareTitle":
    "La app de Linux no se ha visto funcionando en una laptop Linux",
  "docs.limits.linuxHardwareBody":
    "Se ha compilado y probado con pruebas unitarias en CI. Nada de lo que toca BlueZ, uinput, el servidor de sonido, el área de notificaciones o la superposición de anotación se ha visto funcionando en una laptop Linux. Los atajos de vista de tareas, mostrar el escritorio, búsqueda, notificaciones y cambiar de escritorio se eligen por escritorio para GNOME y KDE y se escribieron de memoria; un escritorio que no sea ninguno de los dos los descarta, y en Wayland anotar se hace lo mejor que se puede porque el compositor puede ignorar la petición de la superposición de estar siempre encima. docs/LINUX.md enumera cada elemento sin verificar.",
  "docs.limits.artifactSizesTitle": "Tamaño de los artefactos",
  "docs.limits.artifactSizesBody":
    "Edgepad.exe pesa unos 58,5 MB como archivo único comprimido, frente a unos 143 MB sin comprimir. Edgepad.apk pesa unos 2,3 MB con R8 desactivado, en su mayoría la biblioteca estándar de Kotlin. Tareas de seguimiento, no defectos.",
  "docs.limits.notGoalsTitle": "Lo que no es objetivo",
  "docs.limits.notGoalsBody":
    "Sin cuenta, sin servidor, sin telemetría y sin despliegue web: Edgepad se distribuye como apps nativas desde GitHub Releases y no hay nada que alojar. La conexión Bluetooth predeterminada no llega a otra habitación ni a internet, y no pretende hacerlo; la conexión Wi-Fi opcional se queda en la red local.",
} satisfies Record<keyof typeof en, string>;

export default limits;
