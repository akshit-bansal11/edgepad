import type en from "../../en/docs/troubleshooting";

/** The troubleshooting section on /docs. */
const troubleshooting = {
  "docs.troubleshooting.eyebrow": "ابدأ من هنا",
  "docs.troubleshooting.title": "حل المشكلات",
  "docs.troubleshooting.lede":
    "يقول الهاتف لماذا فشل الاتصال. وابحث عن رسالته أدناه؛ فالسبب والإصلاح في الصف نفسه.",
  "docs.troubleshooting.colSays": "ما يقوله الهاتف",
  "docs.troubleshooting.colFix": "ما معناه وما يلزم فعله",
  "docs.troubleshooting.hungUpSays": "قطع اللابتوب الاتصال قبل بدء الاتصال.",
  "docs.troubleshooting.hungUpFix":
    "انظر إلى اللابتوب: أجب «الوثوق» إذا سأل عن هذا الهاتف، وحدّث Edgepad هناك إذا كان أقدم من تطبيق الهاتف. وإذا تولّى هاتف آخر اللابتوب للتو، أعد المحاولة بعد 30 ثانية.",
  "docs.troubleshooting.refusedSays": "لم يأخذ اللابتوب الاتصال.",
  "docs.troubleshooting.refusedFix":
    "تحقق من أن Edgepad يعمل على اللابتوب، وأن بلوتوثه مشتغل أو اتصالات Wi-Fi وUSB فيه مشتغلة. وإذا ظل لابتوب متصل بالبلوتوث يفشل، احذف الإقران في الهاتف واللابتوب كليهما، ثم أقرنهما مرة أخرى.",
  "docs.troubleshooting.noAnswerSays": "أخذ اللابتوب الاتصال ولم يجب أبدًا.",
  "docs.troubleshooting.noAnswerFix": "تحقق من أن Edgepad يعمل هناك، ثم أعد المحاولة.",
  "docs.troubleshooting.unrecognisedSays": "لم يعرف اللابتوب هذا الهاتف.",
  "docs.troubleshooting.unrecognisedFix":
    "اختر «إعادة الإقران» في الهاتف لتقرن برمز جديد.",
  "docs.troubleshooting.unprovenSays":
    "أجاب جهاز بدلًا من هذا اللابتوب لكنه لم يقدر أن يثبت ذلك.",
  "docs.troubleshooting.unprovenFix": "تحقق من أن الهاتف على الشبكة الصحيحة.",
  "docs.troubleshooting.pairingFailedSays": "لم يكتمل الإقران.",
  "docs.troubleshooting.pairingFailedFix":
    "لم يُكتب الرمز على اللابتوب في الوقت، أو لم يُكتب صحيحًا. انقر اللابتوب لتعيد المحاولة برمز جديد.",
  "docs.troubleshooting.pairingPausedSays": "اللابتوب يقرن هاتفًا آخر، أو أوقف الإقران.",
  "docs.troubleshooting.pairingPausedFix":
    "يتوقف بعد الرموز الخاطئة. أعد المحاولة بعد دقائق قليلة.",
  "docs.troubleshooting.tooManyPinsSays": "أرقام PIN خاطئة كثيرة جدًا.",
  "docs.troubleshooting.tooManyPinsFix":
    "انتظر الوقت المعروض؛ فالقفل يبدأ من 30 ثانية ويطول. ويُعاد تعيين رقم PIN منسي في اللابتوب، في الأمان….",
  "docs.troubleshooting.unpairedSays": "ذلك اللابتوب لم يعد مقرونًا بهذا الهاتف.",
  "docs.troubleshooting.unpairedFix": "أقرنه مرة أخرى في إعدادات بلوتوث الهاتف.",
  "docs.troubleshooting.noLaptopsSays": "لم يُعثر على لابتوبات.",
  "docs.troubleshooting.noLaptopsFix":
    "افتح Edgepad على اللابتوب، على شبكة Wi-Fi نفسها، أو اتصل عبر USB وشغّل التوصيل عبر USB. أو شغّل بلوتوث وأقرنه.",
  "docs.troubleshooting.mismatchHeading": "النصفان من إصدار واحد",
  "docs.troubleshooting.mismatchP":
    "إذا كان اللابتوب أقدم، يقول الهاتف «إصدار Edgepad على LAPTOP أقدم من هذا التطبيق. حدّث Edgepad على اللابتوب.» وإذا كان الهاتف أقدم، يقول «هذا التطبيق أقدم من إصدار Edgepad على LAPTOP. حدّث هذا التطبيق في الإعدادات > حول والتحديثات.» وتسمّي قائمة اللابتوب النصف الأقدم بالطريقة نفسها. ولا بد أن يكون النصفان من الإصدار نفسه.",
  "docs.troubleshooting.gamepadHeading": "ذراع الألعاب يقول وضع لوحة المفاتيح",
  "docs.troubleshooting.gamepadP":
    "لا يملك اللابتوب ذراع تحكم افتراضية، فيرسل ذراع الألعاب مفاتيح لوحة المفاتيح بدلًا منها. وعلى Windows، ثبّت ViGEmBus (انظر Windows أعلاه)؛ وتقول شاشة ذراع الألعاب أيّ الأسباب الثلاثة كان. ولا تملك تطبيقات Mac وLinux ذراع تحكم افتراضية.",
  "docs.troubleshooting.macInputHeading": "الإدخال لا يفعل شيئًا على Mac",
  "docs.troubleshooting.macInputP":
    "اختر **اسمح لـ Edgepad بالتحكم بهذا Mac…** في قائمة شريط القوائم، وشغّل Edgepad في اللوحة التي تُفتح. وبعد كل تحديث يعامل macOS تطبيق Edgepad كتطبيق جديد، فجدّد الإذن له، ثم أنهِ Edgepad وافتحه.",
  "docs.troubleshooting.removeHeading": "إزالة Edgepad",
  "docs.troubleshooting.removeWindows":
    "على **Windows:** أوقف **التشغيل مع Windows**، واختر **إنهاء Edgepad**، ثم احذف ملف \u2066.exe\u2069. وتبقى الإعدادات في `%LOCALAPPDATA%\\Edgepad` حتى تحذف ذلك المجلد.",
  "docs.troubleshooting.removeWindowsSetup":
    "**Windows، النسخة المثبَّتة:** أزل تثبيت Edgepad من **الإعدادات > التطبيقات > التطبيقات المثبَّتة**. تبقى إعداداتك محفوظة.",
  "docs.troubleshooting.removeMac":
    "على **Mac:** أوقف **البدء عند تسجيل الدخول**، وأنهِ Edgepad من شريط القوائم، واحذف `Edgepad.app`.",
  "docs.troubleshooting.removeLinux":
    "على **Linux:** أزل Edgepad بالأمر `sudo ./install.sh --uninstall`. وتبقى الإعدادات في `~/.config/edgepad`.",
  "docs.troubleshooting.removePhone": "على **الهاتف:** أزل Edgepad كأي تطبيق آخر.",
  "docs.troubleshooting.forgetHeading": "نسيان لابتوب واحد، أو الهواتف",
  "docs.troubleshooting.forgetP":
    "في الهاتف، **نسيان** على لابتوب يزيله من القائمة ويحذف رمز إقرانه؛ ويبقى إقران بلوتوث عند Android نفسه، فاحذفه في إعدادات بلوتوث أيضًا. وفي اللابتوب، **الأمان…** يسرد الهواتف الموثوقة، ولكل منها **نسيان**، وفيه **نسيان الكل…**.",
} satisfies Record<keyof typeof en, string>;

export default troubleshooting;
