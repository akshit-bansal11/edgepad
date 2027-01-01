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
  "docs.signing.title": "コード署名ポリシー",
  "docs.signing.status":
    "Windows アプリのリリースにはまだコード署名がないため、初回起動時に Windows が警告します。各リリースには、各ダウンロードのチェックサムを記した `SHA256SUMS.txt` と、そのリストを Edgepad 独自の更新用の鍵で署名した `SHA256SUMS.txt.sig` が付きます。",
  "docs.signing.applying":
    "Edgepad は SignPath Foundation に無料の証明書を申請中です。承認後: 無料のコード署名は [SignPath.io](signpathIo) の提供、証明書は [SignPath Foundation](signpath) の発行です。",
  "docs.signing.scope":
    "署名の対象: Edgepad の[公開リポジトリ](repo)から GitHub Actions がビルドした Windows 用ファイル。第三者のファイルはこの証明書で署名しません。",
  "docs.signing.roles":
    "コミッター、レビュアー、承認者: [akshit-bansal11](maintainer)。署名は毎回手作業で承認します。",
  "docs.signing.privacy":
    "プライバシー: [Edgepad が使うもの](data)。Edgepad が自分からインターネットに接続するのは、github.com に最新版を問い合わせるとき(オフにできます)と、Web アドレスを開くマクロに独自のアイコンがない場合にサイトのアイコンを取得するときだけです。",
  "docs.signing.report":
    "署名されたファイルの問題を報告するには、GitHub で[セキュリティアドバイザリ](advisory)を作成してください。GitHub を使えない場合は {email} にメールしてください。",
} satisfies Record<keyof typeof en, string>;

export default credits;
