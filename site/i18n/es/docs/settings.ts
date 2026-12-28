import type en from "../../en/docs/settings";

/** The settings section on /docs. */
const settings = {
  "docs.settings.eyebrow": "Empieza aquí",
  "docs.settings.title": "Configuración",
  "docs.settings.lede":
    "Un solo archivo de SharedPreferences lo guarda todo. Las posiciones de las reglas y el mapa de gestos se guardan por el nombre del enum, así que renumerar una acción nunca puede reasignar una esquina en silencio.",
  "docs.settings.intro":
    "Cada pantalla tiene su propia configuración detrás de su propio engranaje, y la configuración de una función vive solo ahí. Desde la 4.0.0 el antiguo centro único de configuración está dividido así. La pantalla Configuración del teléfono va por secciones, en este orden: Superficie, Teclado, Gamepad, Macros, Presentador, Captura y anotar, Portapapeles y archivos, Desarrollador, Dispositivos y conexión, Apariencia de la app, Idioma, Ayuda, y Acerca de y actualizaciones. Captura y anotar también tiene el color, el grosor y la opacidad del lápiz.",
  "docs.settings.cardSurfaceTitle": "Configuración de la superficie",
  "docs.settings.cardSurfaceBody":
    "Desde el engranaje de la superficie: Panel táctil (velocidad del puntero y del desplazamiento, desplazamiento natural, el mapa de tres y cuatro dedos y las pistas en pantalla, que están desactivadas de forma predeterminada), Formas (dibujar una, asignarla, borrarla), Mantener un dedo, Reglas (Esquinas y Esquinas divididas, Perfiles de apps, Tacto de las reglas (sensibilidad al deslizamiento, compartida o por tipo de regla, longitud y altura de la regla, muescas hápticas, ajuste a números redondos, con una vista previa en vivo), Ocultar reglas y Diales flotantes) y Pantalla (Superposiciones, y Fondo: un color de los controles, un color, degradado o imagen detrás de la superficie, y una cuadrícula, puntos o un damero encima).",
  "docs.settings.cardControlsTitle": "Teclado, gamepad y macros",
  "docs.settings.cardControlsBody":
    "Cada uno tiene su propio engranaje y guarda todo lo de su propio control: el tamaño del texto del teclado, el lienzo y la biblioteca de diseños del gamepad, cuántas macros se muestran por página, si un botón de macro muestra solo su icono o su icono y su etiqueta, y cómo añadir una macro desde las apps de la laptop.",
  "docs.settings.cardSystemTitle": "Configuración del sistema",
  "docs.settings.cardSystemBody":
    "Desde el engranaje de la pantalla Dispositivos o la última fila de la Configuración de la superficie, y solo lo que se aplica en todas partes: la laptop, el tema, vertical u horizontal, Mantener la conexión, Idioma (15 idiomas en Android 13 y posteriores), la guía y las actualizaciones. La guía se abre la primera vez y también desde aquí.",
  "docs.settings.themeP":
    "El tema es el modo nocturno por app del propio sistema, definido con `UiModeManager.setApplicationNightMode`, así que Edgepad no guarda ninguna preferencia propia para él. Las posiciones de las piezas multimedia se guardan como fracciones del ancho y el alto de la superficie, así que un diseño hecho en vertical conserva su forma en horizontal.",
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
