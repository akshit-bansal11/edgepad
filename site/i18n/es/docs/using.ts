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
    "De izquierda a derecha: Controles (teclado, mando de juego, macros, anotar, captura), Escribir texto, Ajustes y el bloqueo. El bloqueo se queda en el teléfono.",
  "docs.using.surfaceBackWhere": "Atrás",
  "docs.using.surfaceBackLaptop": "Sale de la superficie. La conexión sigue activa.",
  "docs.using.twoFingerNoteLabel": "Uno y dos dedos son fijos",
  "docs.using.twoFingerNote":
    "Un dedo: mover, tocar para hacer clic, mantener quieto y luego mover para arrastrar. Dos dedos: arrastrar para desplazar, pellizcar para hacer zoom, tocar para hacer clic derecho. Desde la 2.0.0 ya no se pueden asignar: son lo que una mano ya espera de un panel táctil, y un teléfono que responde de otra forma se lee como averiado y no como configurado. Los de tres y cuatro dedos se siguen pudiendo asignar.",
  "docs.using.gesturesHeading": "Gestos predeterminados de tres y cuatro dedos",
  "docs.using.gesturesIntro":
    "Cambiados a propósito respecto a los de Windows. Todos se modifican en **Ajustes > Gestos**.",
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
    "Once tipos compiten por cuatro sitios: volumen, brillo, posición multimedia, zoom, cambio de app, frecuencia de refresco, desplazamiento, desplazamiento horizontal, escritorios, pestañas del navegador y la regla Dispositivos. Una esquina también puede quedar vacía. Con **Esquinas divididas** activadas en **Ajustes > Esquinas**, cada esquina admite una regla en cada uno de sus dos bordes, ocho sitios en total. La regla que ya tenía se queda en su borde lateral, cualquier sitio admite cualquier regla, y al desactivarlo vuelven las cuatro reglas simples como estaban. Una regla muestra el valor real del portátil a partir de tramas `STATE`, y al arrastrar envía tramas `SET` absolutas.",
  "docs.using.focusHeading": "Enfocar y bloquear el panel",
  "docs.using.focusP1":
    "El último de los cuatro botones superiores es el bloqueo. Un toque oculta las reglas y lo multimedia y deja el panel táctil. Un segundo toque dentro del margen de doble toque bloquea en cambio el panel y devuelve las reglas y lo multimedia, para que el teléfono pueda ir en un bolsillo o bajo la palma y responder solo a las reglas. Cualquier toque posterior devuelve toda la superficie. Un panel bloqueado dibuja el botón de bloqueo en tinta plena, porque una superficie que se traga los toques en silencio parece un fallo.",
  "docs.using.focusP2":
    "El modo vive en la vista: no se guarda ni se ofrece en la Configuración, porque un teléfono que volviera a arrancar bloqueado en silencio se leería como averiado.",
  "docs.using.shapesHeading": "Formas",
  "docs.using.shapesP1":
    "Mantén dos dedos quietos en el panel táctil hasta que la línea se vuelva continua (también notarás un toque si la vibración está activada), levanta uno y dibuja con el otro. En **Ajustes > Formas**, dibuja una y asígnale algo. Al levantar, el trazo se compara con las formas que dibujaste y se ejecuta la que coincida: una acción del portátil, una macro, o el enfoque o bloqueo del propio panel. Un trazo que no coincide con nada no hace nada, y es lo correcto: la alternativa sería que un garabato disparase la asignación más parecida.",
  "docs.using.shapesP2":
    "El modo Formas no se arma mientras arrastras, y se detiene en el momento en que un segundo dedo se apoya, así que el desplazamiento, el pellizco y los gestos de tres y cuatro dedos no se tocan. Un teléfono sin formas dibujadas se comporta exactamente como antes de que hubiera ninguna.",
  "docs.using.shapesP3":
    "Una forma nueva que está demasiado cerca de una que ya tienes, o demasiado pequeña para distinguirla, se rechaza: dibuja una más distinta o más grande. Borrar una forma hace que dibujarla ya no ejecute lo que tenía asignado.",
  "docs.using.macrosHeading": "Botones de macro",
  "docs.using.macrosP1":
    "Hasta 1 000 macros, con nombre desde el menú del área de notificaciones o de la barra de menús de la laptop, o en Linux desde un archivo de texto. Un teléfono en la 5.5 o posterior las carga página a página. Un teléfono anterior recibe las primeras 15, que es lo que una trama puede nombrar: quince nombres de dieciséis bytes con catorce separadores son 254 de los 255 bytes que lleva una trama `TEXT`. Una macro guardada en el editor de Windows o del Mac mientras el teléfono está conectado aparece al instante. Hasta que la laptop ha enviado su lista, la pantalla está vacía: añade macros desde el menú «Macros…» de Edgepad en el área de notificaciones de la laptop (en la barra de menús en un Mac), y aparecen en cuanto envía la lista.",
  "docs.using.macrosP2":
    "La pantalla muestra hasta 15 macros a la vez, según **Macros en pantalla** en **Ajustes > Macros** (15 por defecto). Las demás macros del portátil, hasta 1000, siguen en otras páginas a las que llegas deslizando de lado; todas tienen la misma cuadrícula y unos puntos indican la página. Un cuadro de búsqueda encuentra una macro por nombre. Las macros están en Controles. Con un portátil anterior a 5.5, el teléfono muestra las 15 primeras.",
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
    "**Controles** en la superficie abre una ventana titulada Controles, con el lápiz de edición al lado. Su fila superior es Controles, Escribir, Bloqueo y Ajustes. Los mosaicos llenan la ventana: Teclado, Mando, Macros, Anotar, Captura, Portapapeles, Presentador, Enviar, Duplicar pantalla, Cámara, Usar como pantalla y Estadísticas, y Desarrollador cuando el Modo desarrollador está activo y hay una herramienta conectada. Un portátil solo muestra lo que puede hacer: sin anotación no hay mosaico Anotar, y sin capacidad de captura no hay mosaico Captura. Bajo los mosaicos, una fila de botones reúne Ocultar reglas, Ocultar multimedia, Apagar pantalla en reposo, Air mouse y Reglas flotantes. Un mosaico Energía contiene Bloquear, Suspender, Hibernar, Reiniciar y Apagar. Editar muestra todos los mosaicos; toca uno para ocultarlo o mostrarlo, y mantén y arrastra para moverlo. Atrás desde el teclado, el mando y la captura vuelve a Controles.",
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
  "docs.using.screensP1":
    "**Duplicar pantalla** muestra la pantalla del portátil en el teléfono. **Cámara** muestra la cámara del portátil con Windows, con Foto y Grabar; las fotos y grabaciones (sin sonido) se guardan en el teléfono en Pictures/Edgepad y Movies/Edgepad. **Usar como pantalla** convierte el teléfono en una segunda pantalla de un portátil con Windows, por Wi-Fi o USB. Ampliar y Solo teléfono son solo para Windows y necesitan el controlador de pantalla de Edgepad, que aún no está en todos los portátiles: no está firmado, así que ninguna versión lo incluye. Duplicar funciona sin él.",
  "docs.using.screensP2":
    "En un portátil con Windows, **Mostrar la pantalla del teléfono** y **Mostrar la cámara del teléfono** en el menú de la bandeja abren el teléfono en una ventana. Una barra sobre la pantalla del teléfono tiene Atrás, Inicio, Apps recientes, Notificaciones, el volumen y el brillo del teléfono, Captura de pantalla, pantalla completa y, mientras el teléfono ofrece su sonido, el botón del altavoz; para la cámara tiene Foto, Grabar y pantalla completa. De Atrás a brillo necesitan **Controlar desde el portátil** en el teléfono, y el brillo necesita además el permiso de Android para modificar los ajustes del sistema, que el teléfono pide con una notificación. F11 entra o sale de pantalla completa, donde la barra vuelve cuando el ratón llega al borde superior. Sin Controlar desde el portátil, Escape también sale de pantalla completa; con él, Escape es Atrás en el teléfono. Las capturas y las fotos se guardan en el portátil en Pictures\\Edgepad, las grabaciones (sin sonido) en Videos\\Edgepad.",

  "docs.using.sendFileHeading": "Enviar archivos",
  "docs.using.sendFileP1":
    "Un archivo se mueve en ambos sentidos, sin límite de tamaño por Wi-Fi y USB y hasta 2 GB por Bluetooth. Una carpeta va con sus subcarpetas. En el teléfono, elige **Controles > Enviar** o usa Compartir de Android. En un portátil, usa **Enviar** en el menú de bandeja o de la barra de menús; Windows tiene además «Enviar a» del Explorador, Mac tiene «Abrir con» y soltar sobre el icono, y Linux tiene `edgepad --send` y una entrada Enviar al teléfono. Varios archivos van uno tras otro. Una tarjeta muestra nombre, progreso y velocidad, y después el resultado, con «Reintentar» para los que fallen. Los nombres se sanean, se comprueba el SHA-256, una transferencia cortada se reanuda y se mueve un archivo a la vez en cada sentido. Por Wi-Fi o USB los datos usan un segundo socket que solo puede unirse a un teléfono ya conectado.",
  "docs.using.presenterHeading": "Presentador y puntero láser",
  "docs.using.presenterP1":
    "**Controles > Presentador** tiene Diapositiva siguiente y anterior, y las teclas de volumen pasan diapositivas mientras la pantalla está abierta. El panel del láser siempre se muestra. El puntero láser dibuja un punto rojo brillante con resplandor en el portátil (Windows, Mac, Linux); no deja nada, y el portátil borra el punto si se corta el enlace. **Ajustes > Presentador** tiene el tamaño del láser (cinco pasos) y Mostrar estela, una cola que se desvanece en 250 ms.",
  "docs.using.historyStatsHeading": "Historial del portapapeles y Estadísticas",
  "docs.using.historyStatsP1":
    "**Controles > Portapapeles** enumera las últimas copias de la laptop y del teléfono, cada una con su origen y cuánto tiempo hace. Toca una para enviarla de nuevo; una lista vacía dice Aún no se ha copiado nada. En Windows, **Win+Alt+V** (o Historial del portapapeles en el área de notificaciones) abre un panel de copias recientes, la más nueva primero: Clic o Intro pega en la app en la que estabas, Ctrl+Intro la envía al teléfono y Esc lo cierra. Solo guarda texto, 25 elementos, en memoria, y solo mientras Compartir portapapeles está activado.",
  "docs.using.historyStatsP2":
    "**Controles > Estadísticas** es una sola página, con un desplegable de dispositivo para tus laptops y este teléfono. Muestra la información del dispositivo, el procesador, los gráficos, la memoria, los discos, la batería y las velocidades de descarga y subida. Probar velocidad, al lado de las velocidades, hace una prueba de velocidad, con un tope de 25 MB de bajada y 10 MB de subida, solo cuando lo tocas, y muestra el resultado debajo de ellas. Activa Estadísticas del sistema en la ventana Integraciones de la laptop. Una lectura que una laptop no puede dar muestra un guion, y ninguna página muestra un nombre de Wi-Fi.",
  "docs.using.overlaysHeading": "Superposiciones, ratón aéreo y más",
  "docs.using.overlaysP1":
    "**Superposiciones** (reloj, estadísticas, red, reproducción actual, botones multimedia y, con una herramienta conectada, uso de IA) quedan detrás del panel táctil y nunca reciben toques: **Ajustes > Aspecto y tacto > Superposiciones**. En la disposición de superposiciones, toca dos veces una para ver su tamaño, su estilo (64 en total) y las partes que muestra. **Air mouse** mueve el puntero al inclinar el teléfono mientras un dedo descansa en el panel, con cualquier agarre, y se detiene al levantarlo. **Reglas flotantes** dibuja las reglas sobre otras apps y necesita el permiso de Android para mostrar sobre otras apps y Mantener la conexión. Los **perfiles por app** cambian reglas y gestos con la app en primer plano del portátil; los automáticos vienen activados y funcionan en Windows, Mac y Linux con X11. Los perfiles **automáticos** siguen el tipo de app (multimedia, línea de tiempo o navegador), y tus propios perfiles tienen prioridad. El portátil envía solo el tipo, nunca un título de ventana. Controles tiene sus propios ajustes de tamaño de icono, etiquetas y mosaicos por página. El **mosaico de ajustes rápidos** y los botones de reproducir/pausa y volumen de la notificación de conexión están en el teléfono. Las **notificaciones del portátil** están desactivadas hasta que ambos lados las activen, y llegan de portátiles Windows y Linux.",
  "docs.using.aiHeading": "Para desarrolladores: pantalla Desarrollador",
  "docs.using.aiP1":
    "Está desactivada hasta que el Modo desarrollador esté activo y conectes una herramienta de IA en Edgepad en el portátil, que tiene pasos numerados para Claude Code, Codex, Gemini CLI y OpenCode. Entonces aparece el mosaico Desarrollador en Controles. La pantalla lista límites de uso (Claude Code y Codex), gasto de hoy, 7 días y 30 días, y el uso de contexto de cada sesión abierta. Las solicitudes de aprobación se responden desde un panel sobre cualquier pantalla; sin respuesta en 30 segundos, o ante cualquier fallo, la pregunta queda en la terminal.",
  "docs.using.dataHeading": "Lo que usa Edgepad",
  "docs.using.dataP1":
    "Una página que enumera todos los permisos que piden las apps y todos los destinos de red, con para qué sirve cada uno. El teléfono la enlaza al abrirse por primera vez y desde **Configuración > Acerca de y actualizaciones**; el mismo contenido está en `docs/DATA-AND-PERMISSIONS.md`. Novedad en la 5.5.0: las notificaciones del teléfono llegan a la laptop solo cuando ambos lados tienen su interruptor activado, se muestran en vivo y nunca se guardan ni se registran, y usan el Acceso a notificaciones de Android. La dirección de hardware de la laptop llega al teléfono solo por Wi-Fi o USB, solo mientras está activada la opción de despertar de la laptop, y se borra cuando olvidas la laptop. El bloqueo automático envía un solo valor de activado o desactivado. El dictado por voz usa el reconocedor propio de tu teléfono, que puede enviar audio a su proveedor; Edgepad no tiene permiso de micrófono. El modo teclado Bluetooth pide Dispositivos cercanos (visible), y lo que escribes va solo al dispositivo que vinculaste. La versión de la tienda no tiene actualizador ni permiso de instalación. Novedad en 6.0.0: los clics y el texto en la ventana que muestra la pantalla del teléfono en una laptop con Windows solo llegan al teléfono mientras «Control desde el portátil» está activado, y nunca se registran. **Controlar desde el portátil** necesita además el interruptor de Accesibilidad de Android, y está desactivado hasta que lo actives. Toca, desplaza y escribe solo mientras el portátil muestra la pantalla del teléfono. En Android 10 a 12 puede leer el contenido de las ventanas, del que solo lee el campo de texto en el que escribes, y allí no se puede escribir en campos de contraseña; desde Android 13 no lee el contenido de las ventanas.",
} satisfies Record<keyof typeof en, string>;

export default using;
