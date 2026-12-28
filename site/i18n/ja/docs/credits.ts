import type en from "../../en/docs/credits";

/** The licence and credits section on /docs. */
const credits = {
  "docs.credits.eyebrow": "リファレンス",
  "docs.credits.title": "ライセンスとクレジット",
  "docs.credits.lede": "MIT。",
  "docs.credits.icons":
    "スマホアプリのアイコンの多くは{lucide}（ISCライセンス、一部はFeather由来でMIT）を手本に描かれ、残りはEdgepad独自のものです。デスクトップアプリのアイコンは、一部がLucide本来のパス、一部がEdgepadが描いたもので、ライセンス文はアイコンのそばに、exeの中に同梱されています。APKにも`assets/licenses/Lucide-LICENSE.txt`として入っています。",
  "docs.credits.typeface":
    "書体はŁukasz Dziedzic作の{lato}（SIL Open Font License 1.1）です。両方のアプリがこれを同梱しており、そのライセンスはAPKの中に`assets/licenses/Lato-OFL.txt`として、exeの中にはフォントのそばに含まれています。本サイトも同じライセンスのもと、コードを{jetbrainsMono}で組んでいます。",
  "docs.credits.logos":
    "メディアプレーヤーのロゴ（Spotify、Netflix、YouTubeなど）は、それぞれの所有者の商標です。スマホがロゴを表示するのは、ノートPCでどのアプリが再生中かを示すためだけで、いずれかによる推奨や提携を意味するものではありません。SVGファイルはメンテナーが提供したもので、提供されたままの形で描画しています。",
  "docs.credits.deps":
    "Macアプリに外部依存はありません。WindowsアプリはNAudio（音量、MIT）、`System.Management`（WMIの明るさ）、QRCoder（ペアリング用QRコード、MIT）、{vigemClient}（仮想コントローラーのクライアント、MIT）を使います。スマホアプリは{androidSvg}（マークとロゴ）、AndroidX TransitionとCameraX、ZXing（QR読み取り）を使い、いずれもApache 2.0です。JUnitはテストのみです。",
  "docs.credits.linux":
    "Linuxアプリは{avalonia}、Avalonia.Desktop、Avalonia.Themes.Fluent（いずれも12.2.1、タスクトレイとウィンドウ用、MIT）と、Tmds.DBus.Protocol（0.95.2、BlueZが使うD-Bus用、MIT）に依存しています。AvaloniaはさらにSkiaSharp（3.119.4）とHarfBuzzSharp（8.3.1.3）をLinux用のネイティブライブラリとともに取り込み、これらはいずれもMITでアプリに同梱されます。これらのパッケージ自身のTHIRD-PARTY-NOTICES.txtには、ネイティブライブラリにコンパイルされたコード（Skia、HarfBuzz、FreeType、libpng、zlibなど）がそれぞれのライセンスのもとで記載されています。各ライセンスはパッケージ自身のnuspecから読み取りました。",
  "docs.credits.vigemBus":
    "仮想コントローラー本体はBenjamin Höglinger-Stelzer作の{vigemBus}（BSD 3-Clauseライセンス）です。これは別途インストールするもので、Edgepadには同梱されません。",
} satisfies Record<keyof typeof en, string>;

export default credits;
