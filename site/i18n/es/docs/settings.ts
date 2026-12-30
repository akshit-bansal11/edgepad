import type en from "../../en/docs/settings";

/** The settings section on /docs. */
const settings = {
  "docs.settings.eyebrow": "Empieza aquí",
  "docs.settings.title": "Configuración",
  "docs.settings.lede":
    "Un solo archivo de SharedPreferences lo guarda todo. Las posiciones de las reglas y el mapa de gestos se guardan por el nombre del enum, así que renumerar una acción nunca puede reasignar una esquina en silencio.",
  "docs.settings.intro":
    "El teléfono tiene una sola pantalla de Ajustes con buscador, y reúne todos los ajustes. El engranaje del panel táctil y de Controles la abre; el de otra pantalla abre la página propia de esa pantalla, si la tiene. Sus grupos son Conexión, Panel táctil y reglas, Pantallas y herramientas, Aspecto y tacto, y Ayuda. Superposiciones tiene su propia fila, la primera de Aspecto y tacto.",
  "docs.settings.cardSurfaceTitle": "Panel táctil y reglas",
  "docs.settings.cardSurfaceBody":
    "Gestos (qué hace un dedo quieto, el mapa de tres y cuatro dedos, Formas, velocidad del puntero y del desplazamiento, desplazamiento natural), Reglas (Esquinas y Esquinas divididas, Tacto de las reglas, Ocultar reglas, Reglas flotantes) y Perfiles por app.",
  "docs.settings.cardControlsTitle": "Pantallas y herramientas",
  "docs.settings.cardControlsBody":
    "Controles (tamaño de icono, etiquetas, mosaicos por página), Teclado, el editor de disposiciones del mando, Macros (cuántas por página, iconos y etiquetas, añadir desde las apps del portátil), Captura y anotación, y Presentador.",
  "docs.settings.cardSystemTitle": "Conexión, Aspecto y tacto, Ayuda",
  "docs.settings.cardSystemBody":
    "Conexión reúne tus portátiles y Compartir (portapapeles, notificaciones, cámara, control desde el portátil, fotogramas). Aspecto y tacto reúne Superposiciones, apariencia (tema, orientación, idioma, fondo) y accesibilidad. Ayuda reúne la guía, el Modo desarrollador y Acerca de Edgepad, con las actualizaciones.",
  "docs.settings.themeP":
    "En Android 12 y posteriores el tema se aplica con el modo noche por app del propio sistema, mediante `UiModeManager.setApplicationNightMode`; Edgepad además recuerda si elegiste Sistema, Oscuro o Claro. Las posiciones de las piezas multimedia se guardan como fracciones del ancho y alto de la superficie, así una disposición hecha en vertical conserva su forma en horizontal.",
  "docs.settings.orientationP":
    "La orientación es un interruptor (vertical u horizontal), no una rotación libre. Desde la 4.0.0 se aplica a todas las pantallas menos el teclado, el gamepad y el editor del gamepad, que van en horizontal diga lo que diga. Desde la 3.0.0 y hasta entonces solo regía para la superficie de control y los dos lienzos que la sustituyen, el editor de diseño de multimedia y el lienzo de formas; todas las demás pantallas seguían al teléfono.",
  "docs.settings.devicesHeading": "Dispositivos y conexión",
  "docs.settings.devicesP1":
    "Las laptops recordadas se conectan cuando se abre Edgepad. Desconectar lo detiene hasta que vuelvas a tocar la laptop; si no hay ninguna recordada, toca una laptop para conectarte. Puedes conectar varias laptops a la vez. La activa es la laptop a la que apuntan los controles; toca **Activar** para cambiar. Para abrir los controles, conéctate primero a una laptop.",
  "docs.settings.devicesP2":
    "**Reconectar automáticamente** conecta las laptops recordadas cuando se abre Edgepad y lo intenta otra vez cuando se cae una conexión. **Mantener la conexión en segundo plano** mantiene tus laptops conectadas mientras Edgepad está minimizada, con una notificación para desconectar; las laptops siguen conectadas cuando sales, y te desconectas desde esa notificación. Está activada de forma predeterminada. Desactivada, se desconectan poco después de que salgas de la app y las transferencias de archivos pueden fallar.",
  "docs.settings.devicesP3":
    "Cuando una laptop deja de responder, el teléfono dice que está fuera de alcance, todos los controles quedan en pausa y nada de lo que pulses se pone en cola. Muestra en qué reintento va. Cuando se rinde, comprueba que la laptop esté despierta y con Edgepad en marcha, o ve a Dispositivos.",
  "docs.settings.devicesP4":
    "Cuando hay un código de vinculación de Wi-Fi o USB en el teléfono, escríbelo en Edgepad en esa laptop; allí se abre una ventana y, si no, abre el menú de Edgepad en la laptop. Si la laptop dijo que el código era incorrecto, toca **No coinciden**: puede que otro dispositivo esté respondiendo en su lugar.",
  "docs.settings.devicesP5":
    "Actualizar la app del teléfono desde Configuración descarga la actualización y reinicia Edgepad, lo que desconecta tus laptops; Android puede pedirte que lo confirmes. En una versión principal, actualiza también Edgepad en la laptop a esa misma versión. Si Android bloquea la actualización, permite que Edgepad instale actualizaciones en la Configuración de Android y vuelve a intentarlo.",
  "docs.settings.filesHeading": "Dónde guarda las cosas la laptop",
  "docs.settings.filesTitle": "Archivos de la laptop",
  "docs.settings.filesCaption":
    "El registro también está en el menú del área de notificaciones, en Abrir registro.",
  "docs.settings.filesCode": `%LOCALAPPDATA%\\Edgepad\\trusted-phone.txt   las direcciones Bluetooth de los teléfonos de confianza, una por línea
%LOCALAPPDATA%\\Edgepad\\edgepad.log         conexiones, rechazos, tramas perdidas,
                                           y lotes de entrada que Windows rechazó
~/Library/Application Support/Edgepad/trusted-phone.txt   lo mismo, en un Mac
~/Library/Logs/Edgepad/edgepad.log                        el registro, en un Mac
~/.config/edgepad/trusted-phone.txt                       lo mismo, en Linux
~/.local/share/Edgepad/edgepad.log                        el registro, en Linux`,
} satisfies Record<keyof typeof en, string>;

export default settings;
