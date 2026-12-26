import type en from "../../en/docs/troubleshooting";

/** The troubleshooting section on /docs. */
const troubleshooting = {
  "docs.troubleshooting.eyebrow": "Empieza aquí",
  "docs.troubleshooting.title": "Solución de problemas",
  "docs.troubleshooting.lede":
    "El teléfono dice por qué falló una conexión. Busca su mensaje abajo; la causa y la solución están en la misma fila.",
  "docs.troubleshooting.colSays": "El teléfono dice",
  "docs.troubleshooting.colFix": "Qué significa y qué hacer",
  "docs.troubleshooting.hungUpSays": "La laptop colgó antes del saludo inicial.",
  "docs.troubleshooting.hungUpFix":
    "Mira la laptop: responde Confiar si pregunta por este teléfono, y actualiza Edgepad allí si es más antiguo que la app del teléfono. Si otro teléfono acaba de hacerse con la laptop, vuelve a intentarlo en 30 segundos.",
  "docs.troubleshooting.refusedSays": "La laptop no aceptó la conexión.",
  "docs.troubleshooting.refusedFix":
    "Comprueba que Edgepad se esté ejecutando en la laptop y que su Bluetooth, o sus Conexiones Wi-Fi y USB, estén activados. Si una laptop por Bluetooth sigue fallando, quita la vinculación en el teléfono y en la laptop, y vuelve a vincularlos.",
  "docs.troubleshooting.noAnswerSays": "La laptop tomó la conexión y nunca respondió.",
  "docs.troubleshooting.noAnswerFix":
    "Comprueba que Edgepad se esté ejecutando allí y vuelve a intentarlo.",
  "docs.troubleshooting.unrecognisedSays": "La laptop no reconoció este teléfono.",
  "docs.troubleshooting.unrecognisedFix":
    "Elige Vincular de nuevo en el teléfono para vincularla con un código nuevo.",
  "docs.troubleshooting.unprovenSays":
    "Un dispositivo respondió como esta laptop, pero no pudo demostrarlo.",
  "docs.troubleshooting.unprovenFix":
    "Comprueba que el teléfono esté en la red correcta.",
  "docs.troubleshooting.pairingFailedSays": "La vinculación no se completó.",
  "docs.troubleshooting.pairingFailedFix":
    "El código no se escribió en la laptop a tiempo, o no se escribió bien. Toca la laptop para volver a intentarlo con un código nuevo.",
  "docs.troubleshooting.pairingPausedSays":
    "La laptop está vinculando otro teléfono, o ha pausado la vinculación.",
  "docs.troubleshooting.pairingPausedFix":
    "Se pausa después de varios códigos incorrectos. Vuelve a intentarlo en unos minutos.",
  "docs.troubleshooting.tooManyPinsSays": "Demasiados PIN incorrectos.",
  "docs.troubleshooting.tooManyPinsFix":
    "Espera el tiempo que se muestra; el bloqueo empieza en 30 segundos y va creciendo. Un PIN olvidado se restablece en la laptop, en Seguridad….",
  "docs.troubleshooting.unpairedSays":
    "Esa laptop ya no está vinculada con este teléfono.",
  "docs.troubleshooting.unpairedFix":
    "Vuelve a vincularla en la configuración de Bluetooth del teléfono.",
  "docs.troubleshooting.noLaptopsSays": "No se encontraron laptops.",
  "docs.troubleshooting.noLaptopsFix":
    "Abre Edgepad en la laptop, en la misma Wi-Fi, o conéctate por USB y activa Compartir conexión por USB. O activa el Bluetooth y vincúlala.",
  "docs.troubleshooting.mismatchHeading": "Las dos mitades, de la misma versión",
  "docs.troubleshooting.mismatchP":
    "Si la laptop es más antigua, el teléfono dice «Edgepad en LAPTOP es más antiguo que esta app. Actualiza Edgepad en la laptop». Si el teléfono es más antiguo, dice «Esta app es más antigua que Edgepad en LAPTOP. Actualiza esta app en Configuración > Acerca de y actualizaciones». El menú de la laptop nombra la mitad más antigua de la misma forma. Las dos mitades deben venir de la misma versión.",
  "docs.troubleshooting.gamepadHeading": "El gamepad dice modo teclado",
  "docs.troubleshooting.gamepadP":
    "La laptop no tiene controlador virtual, así que el gamepad envía teclas del teclado en su lugar. En Windows, instala ViGEmBus (ver Windows más arriba); la pantalla del gamepad dice cuál de las tres razones fue. Las apps de Mac y Linux no tienen controlador virtual.",
  "docs.troubleshooting.macInputHeading": "La entrada no hace nada en un Mac",
  "docs.troubleshooting.macInputP":
    "Elige **Permitir que Edgepad controle este Mac…** en el menú de la barra de menús y activa Edgepad en el panel que se abre. Después de cada actualización, macOS trata Edgepad como una app nueva, así que vuelve a concederlo, y luego sal de Edgepad y vuelve a abrirlo.",
  "docs.troubleshooting.removeHeading": "Quitar Edgepad",
  "docs.troubleshooting.removeWindows":
    "**Windows:** desactiva **Iniciar con Windows**, elige **Salir de Edgepad** y luego borra el .exe. La configuración se queda en `%LOCALAPPDATA%\\Edgepad` hasta que borres esa carpeta.",
  "docs.troubleshooting.removeWindowsSetup":
    "**Windows, instalado:** desinstala Edgepad en **Configuración > Aplicaciones > Aplicaciones instaladas**. Tus ajustes se conservan.",
  "docs.troubleshooting.removeMac":
    "**Mac:** desactiva **Abrir al iniciar sesión**, sal de Edgepad desde la barra de menús y borra `Edgepad.app`.",
  "docs.troubleshooting.removeLinux":
    "**Linux:** `sudo ./install.sh --uninstall`. La configuración se queda en `~/.config/edgepad`.",
  "docs.troubleshooting.removePhone":
    "**Teléfono:** desinstala Edgepad como cualquier app.",
  "docs.troubleshooting.forgetHeading": "Olvidar una laptop, o teléfonos",
  "docs.troubleshooting.forgetP":
    "En el teléfono, **Olvidar** en una laptop la quita de la lista y borra su código de vinculación; la vinculación Bluetooth de Android se queda, así que quítala también en la configuración de Bluetooth. En la laptop, **Seguridad…** muestra los teléfonos de confianza, cada uno con **Olvidar**, y tiene **Olvidar todos…**.",
} satisfies Record<keyof typeof en, string>;

export default troubleshooting;
