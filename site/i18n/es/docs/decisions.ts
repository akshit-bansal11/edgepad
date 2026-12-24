import type en from "../../en/docs/decisions";

/** The design decisions section on /docs. */
const decisions = {
  "docs.decisions.eyebrow": "Referencia",
  "docs.decisions.title": "Decisiones de diseño",
  "docs.decisions.lede":
    "Cada uno de estos tuvo una alternativa real que se consideró y se rechazó. La razón se guarda junto a la regla, porque una regla despojada de su razonamiento la vuelve a discutir la siguiente persona que la lee.",
  "docs.decisions.rejected": "Rechazado",
  "docs.decisions.transportQ": "¿Por qué Bluetooth Classic RFCOMM?",
  "docs.decisions.transportA":
    "Da un flujo de bytes ordenado y cifrado en ambos extremos entre dos dispositivos ya vinculados, sin servidor y sin descubrimiento. Bluetooth era además el requisito. Las conexiones Wi-Fi y USB son un extra opcional desde la 4.0.0.",
  "docs.decisions.transportR":
    "BLE GATT: Windows como servidor GATT es poco fiable según el adaptador, y GATT tiene forma de datagrama donde se quiere un flujo ordenado. Wi-Fi o LAN: necesita una red compartida y un paso de descubrimiento, así que es un extra opcional en lugar de lo predeterminado.",
  "docs.decisions.csharpQ": "¿Por qué C# sobre .NET para la mitad de la laptop?",
  "docs.decisions.csharpA":
    "Las API de Bluetooth (WinRT), SendInput, Core Audio y WMI de Windows son de primera clase desde .NET, y un exe autocontenido de un solo archivo no necesita nada instalado en la laptop. La app de Linux también es C#, así que comparte con la de Windows el código de protocolo, de confianza y de despacho.",
  "docs.decisions.csharpR": "Python, que se dejó como opción abierta.",
  "docs.decisions.trayQ":
    "¿Por qué una app del área de notificaciones en lugar de un servicio de Windows?",
  "docs.decisions.trayA":
    "Los servicios se ejecutan en la sesión 0 y no pueden ni inyectar entrada en el escritorio ni llegar a la sesión de audio del usuario. Edgepad es una app del área de notificaciones por usuario que se inicia al iniciar sesión mediante la clave Run de HKCU.",
  "docs.decisions.binaryQ":
    "¿Por qué tramas binarias de tamaño fijo en lugar de líneas JSON?",
  "docs.decisions.binaryA":
    "La latencia pasó a ser la prioridad, así que cada trama es un byte de tipo más una carga útil cuya longitud fija ese tipo. Un tipo desconocido cierra la conexión.",
  "docs.decisions.semanticQ":
    "¿Por qué el teléfono envía tramas semánticas en lugar de pulsaciones de teclas?",
  "docs.decisions.semanticA":
    "El teléfono reconoce los gestos; la laptop es dueña de la tabla de lo que hace cada id de acción. Eso mantiene las dos mitades versionables de forma independiente y hace que un id desconocido sea algo que descartar y no algo que ejecutar mal.",
  "docs.decisions.fixturesQ":
    "¿Por qué las tablas del protocolo son archivos de texto plano?",
  "docs.decisions.fixturesA":
    "Ambos conjuntos de pruebas leen protocol/frames.txt y protocol/actions.txt en tiempo de ejecución, así que un solo archivo impulsa las aserciones en dos bases de código y un cambio de códec en un solo lado hace fallar una prueba. Texto plano en lugar de JSON porque org.json es un sustituto que lanza una excepción en las pruebas unitarias de la JVM.",
  "docs.decisions.viewsQ":
    "¿Por qué vistas de plataforma en Android en lugar de Compose?",
  "docs.decisions.viewsA":
    "AGP 9 compila Kotlin por sí mismo y su guía de migración no dice nada sobre el complemento del compilador de Compose que lleva debajo. La superficie de control tiene que ser una View personalizada de todos modos, para recibir MotionEvents sin procesar y un despacho sin búfer. El resultado es que JUnit es la única dependencia de la app.",
  "docs.decisions.trustQ":
    "¿Por qué confiar en el primer uso en lugar de un código de vinculación?",
  "docs.decisions.trustA":
    "La vinculación Bluetooth ya ocurrió en los ajustes de Bluetooth de la propia laptop, y volver a pedir un código en cada conexión sería una segunda versión, más débil, de un paso que el sistema operativo hizo bien. A cada teléfono se le pregunta una vez y se recuerda por su dirección cuando el dueño dice que sí; la ventana «Seguridad…» los enumera, cada uno con «Olvidar», y tiene «Olvidar todos…». Desde la 4.0.0 el dueño puede elegir el nivel 2 o 3 para añadir además un PIN de seis dígitos. Son solo un millón de valores, así que lo que detiene los intentos de adivinar es el bloqueo, y la vinculación sigue siendo la puerta.",
  "docs.decisions.dropQ":
    "¿Por qué los id desconocidos se descartan en lugar de rechazarse?",
  "docs.decisions.dropA":
    "Una trama mal formada (tipo, longitud, byte mágico o indicador incorrectos) cierra la conexión. Una trama bien formada que nombra algo que este lado no conoce se descarta y se cuenta. Eso permite que un teléfono más nuevo hable con una laptop más antigua, y es por lo que los id nuevos no obligan a subir la versión del protocolo.",
  "docs.decisions.brightnessQ": "¿Por qué el brillo se ejecuta en su propio hilo?",
  "docs.decisions.brightnessA":
    "Una llamada a WMI es mucho más lenta que una trama. Poner en cola las escrituras de brillo haría que un arrastre de la regla se quedara cada vez más atrás del dedo cuanto más se moviera, así que el hilo de trabajo guarda solo el último valor.",
  "docs.decisions.releaseQ":
    "¿Por qué el inyector suelta todo cuando termina una sesión?",
  "docs.decisions.releaseA":
    "Alt se mantiene pulsado de verdad entre tramas durante un cambio de app. Una conexión que se cae a mitad de un gesto dejaría, si no, Alt (o un botón del ratón) trabado en la laptop.",
  "docs.decisions.lockQ":
    "¿Por qué «Bloquear» llama a LockWorkStation en lugar de enviar Win+L?",
  "docs.decisions.lockA": "Windows ignora un Win+L inyectado.",
  "docs.decisions.placementQ": "¿Por qué las reglas están fijas a las esquinas?",
  "docs.decisions.placementA":
    "Las reglas se podían colocar libremente a lo largo del borde durante varias versiones. Vuelven a las cuatro esquinas porque once tipos compitiendo por cuatro sitios con nombre es una elección que una pantalla de Configuración puede presentar, mientras que una posición arbitraria a lo largo de un borde es un engorro. El arco de la esquina sigue el redondeo propio de la pantalla.",
  "docs.decisions.twofingerQ":
    "¿Por qué los gestos de dos dedos ya no se pueden asignar?",
  "docs.decisions.twofingerA":
    "Arrastrar para desplazar, pellizcar para hacer zoom y tocar para hacer clic derecho son lo que una mano ya espera de un panel táctil. Un teléfono que los responde de otra forma se lee como averiado y no como configurado. Los de tres y cuatro dedos se siguen pudiendo asignar.",
  "docs.decisions.vigemQ":
    "¿Por qué el gamepad necesita un controlador que instales tú mismo?",
  "docs.decisions.vigemA":
    "Windows no tiene forma de que un programa en modo usuario presente un controlador. Un juego que lee XInput lee un dispositivo en el bus, así que producir uno implica un controlador de kernel, y ViGEmBus es el firmado que ya existe. Edgepad referencia su biblioteca cliente, habla con el controlador si está, y si no, recurre a enviar teclas del teclado, que es el estado en el que están la mayoría de las laptops, y la laptop dice en qué estado está en lugar de dejar que el gamepad falle en silencio.",
  "docs.decisions.vigemR":
    "Distribuir o instalar el controlador desde Edgepad: un exe autocontenido que instala en silencio un controlador de kernel no es algo que se le haga a la laptop de alguien, y el exe no está firmado. Escribir el nuestro: un controlador sin firmar necesita el modo de firma de prueba, que es la misma razón por la que se rechazó un panel táctil de precisión virtual. Quedarse con las teclas: un stick cuantizado a ocho sectores de la brújula no puede ser analógico, y un juego que solo lee controladores no ve nada en absoluto.",
  "docs.decisions.unistrokeQ":
    "¿Por qué una forma que no coincide con nada no hace nada?",
  "docs.decisions.unistrokeA":
    "El comparador puntúa un trazo contra cada forma que hayas dibujado y necesita tanto una puntuación suficientemente buena como un margen suficientemente amplio sobre el segundo mejor antes de dispararse. Por debajo de cualquiera de los dos, no se ejecuta nada. La alternativa es que la asignación más cercana se dispare con un garabato, lo que es peor que no dar respuesta: una macro equivocada ya ha abierto algo.",
  "docs.decisions.unistrokeR":
    "Ejecutar siempre la coincidencia más cercana. También el ajuste al cuadro por eje del $1, que hace que una I alta y una O redonda sean la misma mancha, y la normalización de rotación del $1, porque una C girada no es una C.",
  "docs.decisions.layoutnamesQ":
    "¿Por qué un nombre de diseño de gamepad que choca cuesta un número?",
  "docs.decisions.layoutnamesA":
    "Guardar un segundo diseño como Elden Ring te da Elden Ring 2. Sobrescribir tiraría una disposición que no se puede recuperar, y rechazar necesita un sitio donde imprimir un error que una ventana emergente sobre un lienzo a pantalla completa no tiene. Guardar con un nombre integrado deja en la sombra ese diseño en lugar de añadir una segunda fila con el mismo nombre, así que el Xbox propio de Edgepad siempre se puede recuperar y nunca puede desaparecer con un cambio de nombre.",
  "docs.decisions.monogramQ":
    "¿Por qué la app que reproduce es un monograma en lugar de su icono?",
  "docs.decisions.monogramA":
    "La laptop envía el nombre de la app como TEXT de tipo 1 y el teléfono dibuja su primera letra en un anillo. Enviar el mapa de bits del icono supone tramas mucho más grandes por RFCOMM, y las apps Win32 y las empaquetadas guardan sus iconos en sitios distintos. Los logotipos de reproductor que se entregan como SVG se dibujan exactamente como se entregan.",
  "docs.decisions.themeQ": "¿Por qué el tema usa el modo nocturno por app del sistema?",
  "docs.decisions.themeA":
    "El sistema recuerda UiModeManager.setApplicationNightMode, así que Edgepad no guarda ninguna preferencia propia para él. La superficie es negra sobre blanca o blanca sobre negra; no hay color de acento en el producto.",
  "docs.decisions.singleinstanceQ":
    "¿Por qué una copia nueva de la laptop le pide a la vieja que salga?",
  "docs.decisions.singleinstanceA":
    "Un mutex con nombre más un evento de salida: la copia nueva activa el evento y espera hasta diez segundos el bloqueo, y se explica si no lo consigue. Matar el otro proceso se rechazó por contundente, y además mataría una copia que querías conservar.",
  "docs.decisions.versionednamesQ":
    "¿Por qué los archivos publicados llevan el nombre de su versión?",
  "docs.decisions.versionednamesA":
    "Para poder distinguir varias descargas en un mismo teléfono o laptop: Edgepad-4.0.0.apk, no un cuarto Edgepad (3).apk. Hasta septiembre de 2026 tenían nombres estables para que releases/latest/download/Edgepad.apk siempre resolviera a la compilación más reciente, pero nada usaba ese enlace. Los artefactos de CI se rechazaron como canal de distribución porque caducan y necesitan una cuenta de GitHub.",
} satisfies Record<keyof typeof en, string>;

export default decisions;
