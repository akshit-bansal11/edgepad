import type en from "../../en/docs/using";

/** The "Using it" section on /docs. */
const using = {
  "docs.using.eyebrow": "Empieza aquí",
  "docs.using.title": "Cómo se usa",
  "docs.using.lede":
    "Toda la pantalla del teléfono es la superficie de control. Un toque se clasifica donde empieza: dentro de la zona de una esquina pertenece a esa regla durante toda su vida, sobre una pieza multimedia o un botón de arriba al centro es una pulsación de botón, y en cualquier otro sitio es el panel táctil.",
  "docs.using.surfaceHeading": "La superficie de control",
  "docs.using.colWhere": "Dónde",
  "docs.using.colTouch": "Toque",
  "docs.using.colLaptopDoes": "La laptop hace",
  "docs.using.surfaceCornerWhere": "Una regla de la esquina",
  "docs.using.surfaceCornerSlideTouch": "deslizamiento",
  "docs.using.surfaceCornerSlideLaptop": "Gira esa regla. En sentido horario sube.",
  "docs.using.surfaceCornerTapTouch": "toque",
  "docs.using.surfaceCornerTapLaptop":
    "La acción de la regla: silenciar, reproducir/pausar, vista de tareas, restablecer el zoom.",
  "docs.using.surfaceOneFingerWhere": "En cualquier otro sitio, un dedo",
  "docs.using.surfaceOneFingerTouch": "mover / tocar / mantener quieto, luego mover",
  "docs.using.surfaceOneFingerLaptop": "Puntero / clic izquierdo / arrastre.",
  "docs.using.surfaceTwoWhere": "Dos dedos",
  "docs.using.surfaceTwoDragTouch": "arrastre",
  "docs.using.surfaceTwoDragLaptop": "Desplazamiento, en ambos ejes.",
  "docs.using.surfaceTwoPinchTouch": "pellizco",
  "docs.using.surfaceTwoPinchLaptop": "Zoom (Ctrl+rueda).",
  "docs.using.surfaceTwoTapTouch": "toque",
  "docs.using.surfaceTwoTapLaptop": "Clic derecho.",
  "docs.using.surfaceMultiWhere": "Tres o cuatro dedos",
  "docs.using.surfaceMultiTouch": "toque, deslizar arriba, abajo, izquierda, derecha",
  "docs.using.surfaceMultiLaptop":
    "Lo que asignes en Configuración. Diez ranuras en total.",
  "docs.using.surfaceShapeWhere": "En cualquier otro sitio, dos dedos",
  "docs.using.surfaceShapeTouch": "mantener quieto hasta que vibre, luego dibujar",
  "docs.using.surfaceShapeLaptop":
    "La acción o macro asignada a la forma dibujada. Un trazo no reconocido no hace nada.",
  "docs.using.surfaceTopWhere": "Arriba al centro",
  "docs.using.surfaceTopTouch": "tocar uno de los cuatro botones",
  "docs.using.surfaceTopLaptop":
    "Configuración, Escribir texto, el bloqueo y Controles (teclado, gamepad, macros, anotar, captura), de izquierda a derecha. El bloqueo se queda en el teléfono.",
  "docs.using.surfaceBackWhere": "Atrás",
  "docs.using.surfaceBackLaptop": "Sale de la superficie. La conexión sigue activa.",
  "docs.using.twoFingerNoteLabel": "Uno y dos dedos son fijos",
  "docs.using.twoFingerNote":
    "Un dedo: mover, tocar para hacer clic, mantener quieto y luego mover para arrastrar. Dos dedos: arrastrar para desplazar, pellizcar para hacer zoom, tocar para hacer clic derecho. Desde la 2.0.0 ya no se pueden asignar: son lo que una mano ya espera de un panel táctil, y un teléfono que responde de otra forma se lee como averiado y no como configurado. Los de tres y cuatro dedos se siguen pudiendo asignar.",
  "docs.using.gesturesHeading": "Gestos predeterminados de tres y cuatro dedos",
  "docs.using.gesturesIntro":
    "Cambiados a propósito respecto a los valores predeterminados de Windows. Todos se cambian en **Configuración de la superficie > Gestos**.",
  "docs.using.colFingers": "Dedos",
  "docs.using.colGesture": "Gesto",
  "docs.using.fingersThree": "Tres",
  "docs.using.fingersFour": "Cuatro",
  "docs.using.gestureLeftRight": "izquierda / derecha",
  "docs.using.gestureUp": "arriba",
  "docs.using.gestureDown": "abajo",
  "docs.using.gestureTap": "toque",
  "docs.using.gestureThreeLeftRight": "Escritorio virtual anterior / siguiente",
  "docs.using.gestureThreeUp": "Vista de tareas",
  "docs.using.gestureThreeDown": "Mostrar el escritorio",
  "docs.using.gestureThreeTap": "Búsqueda",
  "docs.using.gestureFourLeftRight":
    "Recorrer el cambio de app. Alt se mantiene pulsado mientras los dedos están apoyados",
  "docs.using.gestureFourTap": "Notificaciones",
  "docs.using.dialsHeading": "Las reglas de las esquinas",
  "docs.using.dialsP1":
    "Una regla es una cinta graduada que se tiende a lo largo del borde de la pantalla, doblando por la esquina según el redondeo propio de la pantalla. El dedo desliza la regla bajo un indicador fijo; en sentido horario sube el valor en todas, como girar un mando. Deslizar más allá de un pequeño margen la arma; no hace falta mantener pulsado. Las marcas se alargan mientras está armada, y se dispara un toque háptico por cada muesca que pasa. Un toque sin deslizamiento ejecuta en su lugar la acción de la regla.",
  "docs.using.dialsP2":
    "Once tipos compiten por cuatro sitios: volumen, brillo, avance de reproducción, zoom, cambiar de app, frecuencia de actualización, desplazamiento, desplazamiento horizontal, escritorios, pestañas del navegador y la regla de Dispositivos. Una esquina también puede no tener nada. Con **Esquinas divididas** activado, en **Configuración de la superficie > Esquinas**, cada esquina recibe una regla en cada uno de los dos bordes que une, ocho sitios en total. La regla que ya tenía una esquina se queda en su borde lateral, cualquier sitio puede recibir cualquier regla, y al desactivarlo vuelven las cuatro reglas simples como estaban. Una regla muestra el valor real de la laptop a partir de tramas `STATE`, y arrastrarla envía tramas `SET` absolutas.",
  "docs.using.focusHeading": "Enfocar y bloquear el panel",
  "docs.using.focusP1":
    "El tercero de los cuatro botones superiores es el bloqueo. Un toque oculta las reglas y la multimedia y deja el panel táctil. Un segundo toque dentro de la ventana de doble toque bloquea en cambio el panel táctil y devuelve las reglas y la multimedia, así que el teléfono puede quedarse en un bolsillo o bajo una palma y responder solo con sus reglas. Cualquier toque posterior devuelve toda la superficie. Un panel bloqueado mantiene el botón de bloqueo dibujado con la tinta completa, porque una superficie que se traga en silencio cada toque se lee como un cuelgue y no como un modo.",
  "docs.using.focusP2":
    "El modo vive en la vista: no se guarda ni se ofrece en la Configuración, porque un teléfono que volviera a arrancar bloqueado en silencio se leería como averiado.",
  "docs.using.shapesHeading": "Formas",
  "docs.using.shapesP1":
    "Mantén dos dedos quietos en el panel táctil hasta que la línea se vuelva sólida (también notas un toque si la respuesta háptica está activada), luego levanta uno y dibuja con el otro. En Configuración de la superficie > Formas, dibuja una y dale algo que ejecutar. Al levantarlo, el trazo se compara con las formas dibujadas en **Configuración de la superficie > Formas**, y la que coincide se ejecuta: una acción de la laptop, una ranura de macro, o el enfoque o el bloqueo del propio panel. Un trazo que no coincide con nada no hace nada, que es la respuesta correcta: la alternativa es que la asignación más cercana se ejecute con un garabato.",
  "docs.using.shapesP2":
    "El modo Formas no se arma mientras arrastras, y se detiene en el momento en que un segundo dedo se apoya, así que el desplazamiento, el pellizco y los gestos de tres y cuatro dedos no se tocan. Un teléfono sin formas dibujadas se comporta exactamente como antes de que hubiera ninguna.",
  "docs.using.shapesP3":
    "Una forma nueva que está demasiado cerca de una que ya tienes, o demasiado pequeña para distinguirla, se rechaza: dibuja una más distinta o más grande. Borrar una forma hace que dibujarla ya no ejecute lo que tenía asignado.",
  "docs.using.macrosHeading": "Botones de macro",
  "docs.using.macrosP1":
    "Hasta 1 000 macros, con nombre desde el menú del área de notificaciones o de la barra de menús de la laptop, o en Linux desde un archivo de texto. Un teléfono en la 5.5 o posterior las carga página a página. Un teléfono anterior recibe las primeras 15, que es lo que una trama puede nombrar: quince nombres de dieciséis bytes con catorce separadores son 254 de los 255 bytes que lleva una trama `TEXT`. Una macro guardada en el editor de Windows o del Mac mientras el teléfono está conectado aparece al instante. Hasta que la laptop ha enviado su lista, la pantalla está vacía: añade macros desde el menú «Macros…» de Edgepad en el área de notificaciones de la laptop (en la barra de menús en un Mac), y aparecen en cuanto envía la lista.",
  "docs.using.macrosP2":
    "La pantalla muestra de 2 a 10 macros a la vez, fijado con **Macros en pantalla** en la configuración de las macros (10 de forma predeterminada). Las demás macros de la laptop, hasta 1 000, siguen en páginas posteriores a las que llegas deslizando un dedo hacia un lado; todas las páginas tienen la misma cuadrícula, y unos puntos debajo muestran en qué página estás. Un cuadro de búsqueda encuentra una macro por su nombre. Las macros viven en Controles. Con una laptop que no está en la 5.5, el teléfono muestra las primeras 15.",
  "docs.using.macrosP3":
    "Mantén pulsado un botón para levantarlo, y los demás se apartan de su camino mientras lo arrastras a un sitio nuevo dentro de su propia página; suéltalo y se asienta. Un toque lo ejecuta igual, no hay un modo de edición aparte, y TalkBack ofrece Mover antes y Mover después en cada uno. El orden se guarda en el teléfono, y un botón ejecuta la misma macro dondequiera que esté colocado. Los botones se apoyan directamente en el fondo y conservan la respuesta al pulsar y al enfocar, y una última fila con menos botones que las demás queda bajo el centro de ellos.",
  "docs.using.macrosP4":
    "La configuración de las macros puede enumerar las apps de la laptop para elegir entre ellas, en Windows, Linux y el Mac, así que se puede añadir una macro desde el teléfono. Elegir una app crea una macro que la abre en la laptop. En Windows, una app que no está en la lista hay que añadirla primero al menú Inicio de la laptop; luego actualiza la lista. Una app que ya es una macro aparece como añadida, y una laptop que ya tiene su conjunto completo de macros te pide que borres una antes de añadir otra.",
  "docs.using.clipboardHeading": "Compartir portapapeles",
  "docs.using.clipboardP1":
    "El texto y las imágenes que copias en la laptop llegan al teléfono de inmediato. Android solo deja que Edgepad lea el portapapeles mientras está en pantalla, así que para enviar algo copiado desde el teléfono, vuelve a Edgepad después de copiar y se envía entonces; tocar la notificación de Edgepad hace lo mismo. Copiar en el teléfono y pegar en la laptop sin volver a Edgepad no puede funcionar.",
  "docs.using.clipboardP2":
    "Desde Android 10 solo la app que está en pantalla puede leer el portapapeles, así que algo copiado en otra app llega a la laptop cuando vuelves a Edgepad. Una opción **Compartir con Edgepad** en el menú de compartir envía texto o una imagen directo a la laptop activa.",
  "docs.using.clipboardP3":
    "Una foto grande se envía más pequeña, y lo que copia un gestor de contraseñas nunca se envía. Solo comparte la laptop que estás controlando, y el teléfono y la laptop tienen cada uno su interruptor.",
  "docs.using.securityHeading": "Niveles de seguridad y el PIN",
  "docs.using.securityP1":
    "Se configura desde el menú del área de notificaciones o de la barra de menús de la laptop, en **Seguridad…**, nunca desde el teléfono. El nivel 1, el predeterminado, es la pregunta ¿Confiar en NOMBRE? y nada más. El nivel 2 también pide a cada teléfono un PIN de seis dígitos la primera vez que se conecta, y el nivel 3 lo pide en cada conexión.",
  "docs.using.securityP2":
    "El teléfono pregunta en su propio teclado numérico, así que ninguna app de teclado ve los dígitos. Nunca guarda el PIN, y la pantalla no se puede capturar. Una respuesta incorrecta muestra los intentos que quedan; tras cinco respuestas incorrectas la laptop rechaza ese teléfono durante 30 segundos, el doble con cada cinco más, hasta una hora. Los contadores se guardan en memoria, así que salir de la app de la laptop los reinicia, y cambiar el PIN o el nivel hace que cada teléfono vuelva a introducir el PIN.",
  "docs.using.securityP3":
    "Un PIN olvidado solo se puede restablecer en la laptop, con Restablecer PIN y olvidar teléfonos…, que quita el PIN, vuelve al nivel 1 y olvida todos los teléfonos de confianza, así que a cada uno se le pregunta ¿Confiar en NOMBRE? otra vez. Un PIN de seis dígitos son solo un millón de valores, así que lo que detiene los intentos de adivinar es el bloqueo. No protege frente a alguien que pueda copiar el archivo de configuración de la laptop, y la laptop guarda solo un hash con sal del PIN.",
  "docs.using.controlsHeading": "Controles, anotar, firmar y captura",
  "docs.using.controlsP1":
    "**Controles** en la superficie abre una ventana emergente titulada Controles, con el lápiz de edición al lado. Su fila superior es Controles, Escribir, Bloquear y Configuración. Los mosaicos llenan la ventana emergente: Teclado, Gamepad, Macros, Anotar, Captura, Portapapeles, Presentador, Enviar un archivo y Estadísticas, y Desarrollador (la página de IA) cuando el modo Desarrollador está activado y hay una herramienta conectada. Una laptop muestra solo lo que puede hacer, así que un teléfono no muestra el mosaico Anotar cuando la laptop no lo ofrece, ni el mosaico Captura cuando no puede capturar. Debajo de los mosaicos, una fila de chips tiene Ocultar reglas, Ocultar multimedia, Pantalla en negro cuando está inactiva, Ratón aéreo y Diales flotantes. Un mosaico Energía contiene Bloquear, Suspender, Hibernar, Reiniciar y Apagar. El chip Editar muestra todos los mosaicos; toca uno para ocultarlo o mostrarlo, y mantenlo pulsado y arrástralo para moverlo. Atrás, desde el teclado, el gamepad y Captura, vuelve a Controles.",
  "docs.using.controlsP2":
    "Anotar dibuja en la pantalla principal de la laptop, con el teléfono como un lápiz absoluto: un toque cae en el mismo sitio en la laptop, y funciona solo por toque. Tiene un lápiz, un rotulador, una línea, una flecha, un rectángulo y una elipse en ocho colores o en cualquier color que elijas, con el grosor y la opacidad que fijes, además de Deshacer y Borrar. El interruptor Firmar convierte el mismo panel en una firma: en la laptop no se muestra nada, solo se ofrece el lápiz, y Guardar firma copia un PNG transparente al portapapeles y lo guarda como `signature-yyyyMMdd-HHmmss.png` en una carpeta `Edgepad` dentro de Imágenes, nunca sobre una anterior. Borrar quita todos los trazos de la pantalla de la laptop y no se puede deshacer. Cambiar a Firmar descarta el dibujo hecho hasta ahora y la laptop empieza una página nueva; volver atrás descarta una firma que no se guardó. Anotar funciona en Windows, en el Mac y en Linux; en Linux funciona en la medida de lo posible.",
  "docs.using.controlsP3":
    "Captura pulsa el atajo de captura de pantalla o de grabación propio de la laptop. Para una región, apunta a una esquina, toca Región y luego arrastra en el panel táctil que está debajo de los botones hasta la esquina opuesta; no hace falta mantener pulsado. Hasta ese arrastre, los toques no envían nada en Windows y Mac, y en Windows Grabar empieza de la misma forma. Con Guardar en: Teléfono, la laptop envía al teléfono lo que acaba de capturar, sin verificar en laptops reales.",
  "docs.using.colLaptop": "Laptop",
  "docs.using.colRegion": "Región",
  "docs.using.colWholeScreen": "Pantalla entera",
  "docs.using.colRecording": "Grabación",
  "docs.using.captureWindowsRegion": "Win+Mayús+S",
  "docs.using.captureWindowsScreen": "PrtScn",
  "docs.using.captureWindowsRecord":
    "Win+Mayús+R (necesita una Herramienta de recortes reciente; no verificado)",
  "docs.using.captureMacRegion": "Cmd+Mayús+4",
  "docs.using.captureMacScreen": "Cmd+Mayús+3",
  "docs.using.captureMacRecord": "Cmd+Mayús+5",
  "docs.using.captureLinuxRegion": "Print",
  "docs.using.captureLinuxScreen": "Print",
  "docs.using.captureLinuxRecord":
    "Ctrl+Mayús+Alt+R en GNOME, Meta+Alt+R en KDE (no verificado)",
  "docs.using.sendFileHeading": "Enviar un archivo",
  "docs.using.sendFileP1":
    "Un archivo se mueve en cualquier dirección, sin límite de tamaño por Wi-Fi y USB y de 2 GB por Bluetooth. Una carpeta va con sus subcarpetas. En el teléfono, elige **Controles > Enviar un archivo** o usa Compartir de Android. En una laptop, usa la fila Enviar un archivo del área de notificaciones o de la barra de menús; Windows también tiene Enviar a del Explorador, el Mac tiene Abrir con y arrastrar sobre su icono, y Linux tiene `edgepad --send` y una entrada Enviar al teléfono. Varios archivos van uno tras otro. El teléfono muestra el nombre del archivo, “2 de 5”, una barra con el porcentaje y la velocidad, y Cancelar, y luego “Se enviaron N archivos” o qué archivos fallaron, con Reintentar para esos. Los nombres se vuelven seguros, se comprueba el SHA-256, una transferencia interrumpida se reanuda, y un archivo se mueve a la vez por dirección. Por Wi-Fi o USB los bytes usan un segundo socket que solo puede conectarse a un teléfono que ya está conectado.",
  "docs.using.presenterHeading": "Presentador y puntero láser",
  "docs.using.presenterP1":
    "**Controles > Presentador** tiene Siguiente y Diapositiva anterior, y las teclas de volumen pasan de diapositiva mientras la pantalla está abierta. El panel del láser se muestra siempre. El puntero láser dibuja un punto rojo brillante con un halo en la laptop (Windows, Mac, Linux); no deja nada atrás, y la laptop borra el punto si la conexión se cae. **Configuración > Presentador** tiene Tamaño del láser (tres pasos) y Mostrar estela, una cola que se estrecha a lo largo de 250 ms.",
  "docs.using.historyStatsHeading": "Historial del portapapeles y Estadísticas",
  "docs.using.historyStatsP1":
    "**Controles > Portapapeles** enumera las últimas copias de la laptop y del teléfono, cada una con su origen y cuánto tiempo hace. Toca una para enviarla de nuevo; una lista vacía dice Aún no se ha copiado nada. En Windows, **Win+Alt+V** (o Historial del portapapeles en el área de notificaciones) abre un panel de copias recientes, la más nueva primero: Clic o Intro pega en la app en la que estabas, Ctrl+Intro la envía al teléfono y Esc lo cierra. Solo guarda texto, 25 elementos, en memoria, y solo mientras Compartir portapapeles está activado.",
  "docs.using.historyStatsP2":
    "**Controles > Estadísticas** es una sola página, con un desplegable de dispositivo para tus laptops y este teléfono. Muestra la información del dispositivo, el procesador, los gráficos, la memoria, los discos, la batería y las velocidades de descarga y subida. Probar velocidad, al lado de las velocidades, hace una prueba de velocidad, con un tope de 25 MB de bajada y 10 MB de subida, solo cuando lo tocas, y muestra el resultado debajo de ellas. Activa Estadísticas del sistema en la ventana Integraciones de la laptop. Una lectura que una laptop no puede dar muestra un guion, y ninguna página muestra un nombre de Wi-Fi.",
  "docs.using.overlaysHeading": "Superposiciones, ratón aéreo y más",
  "docs.using.overlaysP1":
    "**Superposiciones** (el reloj, las estadísticas, la red, En reproducción, los botones multimedia y el uso de IA una vez conectada) se apoyan detrás del panel táctil y nunca reciben un toque: Configuración de la superficie > Pantalla > Superposiciones. En el diseño Superposiciones, mantén una pulsada y suéltala para su tamaño, su estilo (64 en total) y las partes que muestra. **Ratón aéreo** mueve el puntero al inclinar el teléfono mientras un dedo descansa en el panel táctil, en cualquier postura, y se detiene cuando el dedo se levanta. **Diales flotantes** dibuja las reglas sobre otras apps y necesita el permiso de dibujar sobre otras apps de Android y Seguir conectado. **Perfiles de apps** cambian las reglas y los gestos con la app que está en primer plano en la laptop; están activados de forma predeterminada y funcionan en Windows, Mac y Linux en X11. Los perfiles **Automático** siguen el tipo de app que está en primer plano (multimedia, línea de tiempo o navegador), y tus propios perfiles tienen prioridad. La laptop envía solo el tipo, nunca el título de una ventana. Controles tiene su propia configuración para el tamaño de los iconos, las etiquetas y los controles por página. El **Mosaico de Ajustes rápidos** y los botones de reproducir/pausar y de volumen de la notificación de Seguir conectado están en el teléfono. **Notificaciones del portátil** están desactivadas hasta que ambos lados las activan, y funcionan solo en Linux.",
  "docs.using.aiHeading": "Para desarrolladores: pantalla de IA",
  "docs.using.aiP1":
    "Está desactivada hasta que conectes una herramienta de IA en la ventana **Integraciones…** de la laptop (el área de notificaciones o, en el Mac, el elemento de la barra de menús), que tiene pasos numerados para Claude Code, Codex, Gemini CLI y OpenCode. Su mosaico aparece entonces en Controles. La pantalla de IA enumera los límites de uso (Claude Code y Codex), el gasto de hoy, de 7 días y de 30 días, y el uso de contexto de cada sesión abierta de Claude Code, Codex, Gemini CLI o OpenCode. Las solicitudes de aprobación se pueden responder desde una hoja que se abre sobre cualquier pantalla; si no hay respuesta en 30 segundos, o ante cualquier fallo, la pregunta se queda en la terminal.",
  "docs.using.dataHeading": "Lo que usa Edgepad",
  "docs.using.dataP1":
    "Una página que enumera todos los permisos que piden las apps y todos los destinos de red, con para qué sirve cada uno. El teléfono la enlaza al abrirse por primera vez y desde **Configuración > Acerca de y actualizaciones**; el mismo contenido está en `docs/DATA-AND-PERMISSIONS.md`. Novedad en la 5.5.0: las notificaciones del teléfono llegan a la laptop solo cuando ambos lados tienen su interruptor activado, se muestran en vivo y nunca se guardan ni se registran, y usan el Acceso a notificaciones de Android. La dirección de hardware de la laptop llega al teléfono solo por Wi-Fi o USB, solo mientras está activada la opción de despertar de la laptop, y se borra cuando olvidas la laptop. El bloqueo automático envía un solo valor de activado o desactivado. El dictado por voz usa el reconocedor propio de tu teléfono, que puede enviar audio a su proveedor; Edgepad no tiene permiso de micrófono. El modo teclado Bluetooth pide Dispositivos cercanos (visible), y lo que escribes va solo al dispositivo que vinculaste. La versión de la tienda no tiene actualizador ni permiso de instalación. Novedad en 6.0.0: los clics y el texto en la ventana que muestra la pantalla del teléfono en una laptop con Windows solo llegan al teléfono mientras «Control desde el portátil» está activado, y nunca se registran. **Controlar desde el portátil** necesita además el interruptor de Accesibilidad de Android, y está desactivado hasta que lo actives. Toca, desplaza y escribe solo mientras el portátil muestra la pantalla del teléfono. En Android 10 a 12 puede leer el contenido de las ventanas, del que solo lee el campo de texto en el que escribes, y allí no se puede escribir en campos de contraseña; desde Android 13 no lee el contenido de las ventanas.",
} satisfies Record<keyof typeof en, string>;

export default using;
