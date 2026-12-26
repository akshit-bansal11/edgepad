import type en from "../../en/docs/install";

/** The "Download and install" section on /docs. */
const install = {
  "docs.install.eyebrow": "Empieza aquí",
  "docs.install.title": "Descarga e instalación",
  "docs.install.lede":
    "Las dos mitades salen de la misma versión, {version}. Los enlaces de abajo llevan directo a cada archivo; [todas las descargas](allDownloads) están en la página de la versión en GitHub. Instala siempre las dos desde la misma versión: se rechazan entre sí en el saludo inicial cuando sus versiones difieren, y cada una dice cuál es la más antigua.",
  "docs.install.testingNoteLabel": "En pruebas",
  "docs.install.testingNoteP1":
    "**Mac y Linux siguen en pruebas. Úsalos bajo tu propia responsabilidad.**",
  "docs.install.testingNoteP2":
    "La app de Windows es la que se ha ejecutado en una laptop real. La app para Mac se ha compilado y probado con pruebas unitarias en CI, y la app para Linux aún no se ha visto funcionar en una laptop Linux. Cuenta con asperezas e informa de lo que encuentres.",
  "docs.install.tabPhone": "Teléfono",
  "docs.install.windowsVersionBadge": "Windows 10, versión 2004 o posterior",
  "docs.install.windowsArchBadge": "64 bits",
  "docs.install.windowsStep1":
    "Descarga {file}. Es un único archivo autocontenido; no hace falta instalar nada más, y la laptop no necesita .NET.",
  "docs.install.windowsStep1Setup":
    "Descarga {file} y ejecútalo: instala Edgepad para tu cuenta, sin permisos de administrador y sin necesitar .NET. Para usarlo sin instalar, descarga {portable}: la misma aplicación en un solo archivo portátil.",
  "docs.install.windowsStep2":
    "Ejecútalo. No tiene firma de código, así que SmartScreen pregunta primero: elige **Más información** y luego **Ejecutar de todos modos**.",
  "docs.install.windowsStep3":
    "Vive en el área de notificaciones. El menú, de arriba abajo: si hay un teléfono conectado, **Actualización disponible** cuando la hay, una fila para cualquier cosa que necesite tu atención (como **Permitir en el Firewall de Windows…**), luego **Conexiones Wi-Fi y USB**, **Compartir portapapeles**, **Iniciar con Windows**, **Macros…**, **Seguridad…**, **Documentación**, **Abrir registro** y **Salir de Edgepad**. También tiene **Enviar un archivo**, **Historial del portapapeles**, **Integraciones…** y **Reiniciar como administrador**, que deja que la entrada llegue a ventanas con privilegios elevados.",
  "docs.install.windowsUpdateP":
    "La app se actualiza in situ: comprueba la lista firmada de hashes de archivo de la versión y luego se reemplaza a sí misma. Si ejecutas a mano un {file} más nuevo, le pide a la copia en marcha que se cierre y ocupa su lugar. Iniciar dos veces la misma versión muestra «Edgepad ya se está ejecutando» y la segunda copia se cierra.",
  "docs.install.vigemNoteLabel": "Opcional: ViGEmBus, para el gamepad",
  "docs.install.vigemNoteP1":
    "El gamepad funciona sin él. Cada control se puede asignar a una tecla del teclado, y eso es lo que envía el gamepad cuando la laptop no tiene el controlador de gamepad, que es el estado de la mayoría de las laptops.",
  "docs.install.vigemNoteP2":
    "Instala {vigemBus} y Edgepad conecta en su lugar a Windows un controlador Xbox virtual de verdad. Los juegos que solo aceptaban un controlador ya se pueden jugar desde el teléfono, y un stick es un stick y no cuatro teclas: los sticks y los gatillos llevan todo su rango analógico. Es un controlador de kernel firmado de un tercero, que instalas tú y no Edgepad.",
  "docs.install.vigemNoteP3":
    "Nunca tienes que adivinar en cuál de los dos estás. La laptop responde a cada solicitud del controlador con un token `PAD_STATUS`, y la pantalla del gamepad dice *modo teclado* y cuál de las tres razones fue, en lugar de quedarse muda sin avisar. Un ViGEmBus instalado mientras Edgepad está en marcha se nota en la próxima reconexión.",
  "docs.install.macVersionBadge": "macOS 13 o posterior",
  "docs.install.macArchBadge": "Apple Silicon e Intel",
  "docs.install.macStep1":
    "Descarga {file}, que contiene `Edgepad.app`. Muévelo a Aplicaciones y ábrelo.",
  "docs.install.macStep2":
    "No está notarizada, así que macOS la rechaza al principio: elige **Abrir de todos modos** en Ajustes del Sistema > Privacidad y seguridad.",
  "docs.install.macStep3":
    "Vive en la barra de menús. Permite el Bluetooth cuando te lo pida y luego elige **Permitir que Edgepad controle este Mac…** en su menú para abrir el panel de control de entrada (Accesibilidad; desde macOS 27 se llama Device Control y Data Access). Sin él, macOS descarta en silencio cada movimiento del puntero y cada pulsación de tecla que envía la app.",
  "docs.install.macStep4":
    "**Abrir al iniciar sesión** en el mismo menú la mantiene en marcha. Si la entrada sigue sin hacer nada después de conceder el permiso, sal de Edgepad desde la barra de menús y vuelve a abrirlo.",
  "docs.install.macAfterUpdateLabel": "Después de una actualización",
  "docs.install.macAfterUpdateNote":
    "La firma es ad hoc, así que macOS trata cada versión nueva como una app distinta y el permiso de entrada hay que volver a concederlo después de cada actualización.",
  "docs.install.macTestingNote":
    "La app para Mac se ha compilado y probado con pruebas unitarias en CI, pero aún no se ha ejecutado en un Mac real, y no tiene controlador virtual. Muestra En reproducción y la posición para Música y Spotify. Ofrece conexiones Wi-Fi; por USB no se admite ahí. El README enumera lo que cambia.",
  "docs.install.linuxBadge": "Linux de 64 bits con BlueZ",
  "docs.install.linuxStep1": "Descarga {file} y compruébalo con {sums}.",
  "docs.install.linuxStep1WithArm":
    "Descarga {file} (o, en una máquina ARM, {armFile}) y compruébalo con {sums}.",
  "docs.install.linuxStep2":
    "Extráelo y ejecuta el instalador como root (los comandos están abajo).",
  "docs.install.linuxStep3":
    "Cierra sesión y vuelve a entrar una vez para que tu sesión tenga acceso a `/dev/uinput`, y luego abre Edgepad desde el lanzador o ejecuta `edgepad`.",
  "docs.install.linuxCodeTitle": "Instalar en Linux",
  "docs.install.linuxCodeCaption":
    "Después, cierra sesión y vuelve a entrar una vez. sudo ./install.sh /opt/edgepad instala bajo otro prefijo, y sudo ./install.sh --uninstall lo quita.",
  "docs.install.linuxInstallerLabel": "Qué hace el instalador",
  "docs.install.linuxInstallerP1":
    "`install.sh` solo copia archivos y carga un módulo; no descarga nada. Coloca `edgepad` en `/usr/local/bin`, la entrada del lanzador y el icono en `/usr/local/share`, una regla udev en `/etc/udev/rules.d` y `uinput` en `/etc/modules-load.d`, y luego ejecuta `modprobe uinput`. `--uninstall` lo quita todo y deja tu configuración en `~/.config/edgepad`.",
  "docs.install.linuxInstallerP2":
    "La app es un único archivo autocontenido, así que no hace falta instalar .NET. Necesita BlueZ para el Bluetooth, `wpctl` (PipeWire) o `pactl` para la regla de volumen, systemd-logind para Bloquear y el brillo, y `xdg-open` para las macros que abren un archivo, una carpeta o una dirección web y para Abrir registro y Documentación. `wl-copy` en Wayland o `xclip` en X11 es opcional, para escribir texto que no sea ASCII simple. GNOME necesita la extensión AppIndicator para mostrar el icono del área de notificaciones.",
  "docs.install.linuxTestingNote":
    "En Wayland, anotar se ejecuta bajo XWayland y el compositor puede ignorar su petición de estar siempre encima, así que no está garantizado: el teléfono muestra el mosaico Anotar solo cuando puede funcionar. Los atajos de la vista de tareas, mostrar el escritorio, la búsqueda, las notificaciones y cambiar de escritorio cambian según el escritorio; las tablas de GNOME y KDE se escribieron de memoria y no están verificadas, y en cualquier otro escritorio esas acciones no hacen nada. `docs/LINUX.md` en el repositorio enumera todo lo que no se ha visto funcionar.",
  "docs.install.phoneVersionBadge": "Android 10 o posterior",
  "docs.install.phoneStep1":
    "Descarga {file} en el teléfono y ábrelo. Si el navegador advierte que este tipo de archivo puede dañar tu dispositivo, toca **Descargar de todos modos**.",
  "docs.install.phoneStep2":
    "Si Android dice que el navegador (o Archivos) no puede instalar apps, toca **Configuración** y permite que instale apps desconocidas, y luego vuelve atrás. Si Play Protect pregunta, elige **Instalar de todos modos**. Los mensajes exactos cambian según la versión de Android y el fabricante.",
  "docs.install.phoneStep3":
    "En el primer arranque, permite el permiso **Dispositivos cercanos**. Edgepad lo usa para ver las laptops ya vinculadas por Bluetooth y, si activas las conexiones Wi-Fi y USB, para encontrar laptops en tu red.",
  "docs.install.phoneStep4":
    "Las versiones posteriores se instalan encima de esta y conservan tu configuración. El teléfono publica un aviso y ofrece **Más tarde** y **Omitir esta versión**; **Configuración > Acerca de y actualizaciones** y la fila **Actualización disponible** de la laptop también te avisan. Actualiza las dos mitades a la vez.",
  "docs.install.pairingHeading": "Vinculación y primera conexión",
  "docs.install.pairingStep1":
    "Para Bluetooth, vincula el teléfono con la laptop una vez en los ajustes propios de la laptop: en Windows, **Configuración > Bluetooth y dispositivos**; en macOS, **Ajustes del Sistema > Bluetooth**; o en la configuración de Bluetooth de tu escritorio Linux. Confirma el código en ambos lados cuando el sistema lo muestre. Edgepad no añade nada a ese paso. Las conexiones Wi-Fi y USB usan en cambio su propio código de vinculación de un solo uso (ver más abajo).",
  "docs.install.pairingStep2":
    "Mantén Edgepad en marcha en el área de notificaciones de la laptop o, en un Mac, en la barra de menús. Ya tiene que estar en marcha antes de que el teléfono intente conectarse: en el lado de la laptop no hay descubrimiento ni reintentos.",
  "docs.install.pairingStep3":
    "Abre Edgepad en el teléfono y toca la laptop. La primera vez, la laptop pregunta **¿Confiar en NOMBRE?** (NOMBRE es el teléfono); elige ahí **Confiar**. A cada teléfono vinculado se le pregunta una vez, y cada uno en el que confías queda recordado. Para olvidar teléfonos, abre **Seguridad…** en el menú del área de notificaciones o de la barra de menús: lista los teléfonos de confianza, cada uno con **Olvidar**, y tiene **Olvidar todos…**. Un teléfono maneja la laptop a la vez: un teléfono de confianza que se conecta toma el relevo del que está conectado, y al teléfono al que reemplazó se le rechaza durante 30 segundos antes de que pueda reconectar con Reintentar.",
  "docs.install.pairingStep4":
    "El teléfono recuerda la laptop y se reconecta cuando se abre la app. Si la conexión se cae después de un saludo inicial completo, el teléfono reintenta hasta diez veces, con dos segundos de diferencia, y lo dice; un botón **Dejar de intentar** lo termina antes. Desconectar a propósito no reintenta. El teléfono sigue conectado a cada laptop que conectes y tú eliges cuál controlas; con Seguir conectado activado, una notificación mantiene la conexión y sigue reintentando con «Reconectando con NOMBRE…» mientras Edgepad está minimizada. Compartir portapapeles empieza desactivado y Seguir conectado empieza activado; ambos se muestran en el primer arranque.",
  "docs.install.wifiHeading": "Conexiones Wi-Fi y USB",
  "docs.install.wifiIntro":
    "Opcionales, desactivadas hasta que las actives. Wi-Fi y USB se han probado con un teléfono Android y una laptop con Windows, no con una Mac ni con una laptop Linux, así que allí cuenta con asperezas.",
  "docs.install.wifiStep1":
    "En la laptop, activa **Conexiones Wi-Fi y USB** en el menú del área de notificaciones (en un Mac, **Conexiones Wi-Fi**; ahí no se admite USB). En el primer arranque, la laptop pregunta **¿Dejar que los teléfonos encuentren esta laptop?**: elige **Permitir**.",
  "docs.install.wifiStep2":
    "En Windows, permite el aviso del firewall o elige una vez **Permitir en el Firewall de Windows…** en el menú. Edgepad escucha en el puerto 47321.",
  "docs.install.wifiStep3":
    "Para Wi-Fi, pon los dos en la misma red. Para USB, conecta el cable y activa **Compartir conexión por USB** en el teléfono. Luego abre Edgepad en el teléfono, elige la laptop en Dispositivos y permite **Dispositivos cercanos** si te lo pide. Si la laptop no aparece en la lista, usa **Añadir por dirección** y escribe su dirección (`192.168.1.20`, o con un puerto si no es 47321).",
  "docs.install.wifiStep4":
    "El teléfono muestra un código de vinculación de seis dígitos. Escríbelo en la ventana de vinculación de la laptop («Escribe el código de vinculación que muestra el teléfono:») antes de que caduque. En Windows la ventana tiene una casilla por dígito, y pegar rellena todas. Luego toca **Sí, vinculado** en el teléfono si la laptop dijo que el código coincide. A partir de ahí, la laptop queda recordada.",
  "docs.install.wifiStep5":
    "O sáltate el código: elige **Vincular un teléfono** en la laptop, que muestra un código QR durante dos minutos, y escanéalo desde **Dispositivos › Escanear QR** en el teléfono. Cada código QR vincula una sola vez.",
} satisfies Record<keyof typeof en, string>;

export default install;
