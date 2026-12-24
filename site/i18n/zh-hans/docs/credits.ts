import type en from "../../en/docs/credits";

/** The licence and credits section on /docs. */
const credits = {
  "docs.credits.eyebrow": "参考",
  "docs.credits.title": "许可与致谢",
  "docs.credits.lede": "MIT。",
  "docs.credits.icons":
    "手机应用的图标由 Edgepad 自行绘制。桌面应用的图标来自 {lucide}（ISC 许可），少数来自 Feather（MIT 许可）。桌面应用直接绘制 Lucide 的路径，许可文本随图标一起内置在 exe 中。APK 也在 `assets/licenses/Lucide-LICENSE.txt` 中附带了该许可，因为应用标志中的音符仍来自 Lucide。",
  "docs.credits.typeface":
    "字体采用 Łukasz Dziedzic 设计的 {lato}，使用 SIL Open Font License 1.1 许可。两端应用均内置了该字体，许可文件随 APK 位于 `assets/licenses/Lato-OFL.txt`，在 exe 中则位于字体旁。本站的代码也使用同一许可下的 {jetbrainsMono}。",
  "docs.credits.logos":
    "媒体播放器的标志（Spotify、Netflix、YouTube 等）均为其各自所有者的商标。手机仅显示对应标志以说明电脑上正在播放哪个应用，这并不表示获得任何这些品牌的认可或与其存在关联。SVG 文件由维护者提供，并按原样绘制。",
  "docs.credits.deps":
    "Mac 应用没有第三方依赖。Windows 电脑端应用仅依赖 NAudio（用于音量控制，MIT）、`System.Management`（用于 WMI 亮度控制）和 {vigemClient}（虚拟手柄客户端，MIT）。手机应用仅依赖 {androidSvg}（用于绘制标志和图标，Apache 2.0），测试阶段依赖 JUnit。",
  "docs.credits.linux":
    "Linux 应用依赖 {avalonia}、Avalonia.Desktop 和 Avalonia.Themes.Fluent（均为 12.2.1，用于系统托盘和窗口，MIT）以及 Tmds.DBus.Protocol（0.95.2，用于 BlueZ 使用的 D-Bus 通信，MIT）。Avalonia 又引入了 SkiaSharp（3.119.4）和 HarfBuzzSharp（8.3.1.3）及其 Linux 原生库，均为 MIT 许可，并已打包进应用；这些包自带的 THIRD-PARTY-NOTICES.txt 列出了编译进原生库中的代码（Skia、HarfBuzz、FreeType、libpng、zlib 等）及其各自许可。每项许可均读取自对应包自带的 nuspec。",
  "docs.credits.vigemBus":
    "虚拟手柄本身是 {vigemBus}，采用 BSD 3-Clause 许可，作者为 Benjamin Höglinger-Stelzer。它需要单独安装，不随 Edgepad 分发。",
} satisfies Record<keyof typeof en, string>;

export default credits;
