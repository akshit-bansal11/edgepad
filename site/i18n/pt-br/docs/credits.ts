import type en from "../../en/docs/credits";

/** The licence and credits section on /docs. */
const credits = {
  "docs.credits.eyebrow": "Referência",
  "docs.credits.title": "Licença e créditos",
  "docs.credits.lede": "MIT.",
  "docs.credits.icons":
    "Muitos ícones do app para celular são desenhados a partir do {lucide}, licença ISC, com partes do Feather sob MIT; os demais são do próprio Edgepad. Os ícones dos apps para desktop são em parte os próprios caminhos do Lucide e em parte desenhados pelo Edgepad, e o texto da licença vai dentro do exe ao lado dos ícones. O APK também o traz como `assets/licenses/Lucide-LICENSE.txt`.",
  "docs.credits.typeface":
    "A fonte é a {lato}, de Łukasz Dziedzic, SIL Open Font License 1.1. Os dois apps a incluem, e a licença dela vai dentro do APK como `assets/licenses/Lato-OFL.txt` e dentro do exe ao lado das fontes. Este site também compõe código em {jetbrainsMono}, sob a mesma licença.",
  "docs.credits.logos":
    "Os logotipos dos players de mídia (Spotify, Netflix, YouTube e os demais) são marcas registradas de seus proprietários. O celular mostra um só para dizer qual app está reproduzindo no notebook; isso não implica endosso nem vínculo com nenhum deles. Os arquivos SVG foram fornecidos pelo mantenedor e são desenhados como fornecidos.",
  "docs.credits.deps":
    "O app para Mac não tem dependências de terceiros. O app para Windows depende de NAudio (volume, MIT), `System.Management` (brilho por WMI), QRCoder (QR code de pareamento, MIT) e {vigemClient} (cliente do controle virtual, MIT). O app do celular depende de {androidSvg} (para a marca e os logos), AndroidX Transition e CameraX, e ZXing (leitura de QR codes), todos Apache 2.0, e de JUnit só nos testes.",
  "docs.credits.linux":
    "O app para Linux depende de {avalonia}, Avalonia.Desktop e Avalonia.Themes.Fluent (todos 12.2.1, para a bandeja e as janelas, MIT) e de Tmds.DBus.Protocol (0.95.2, para o D-Bus, que o BlueZ fala, MIT). O Avalonia, por sua vez, traz o SkiaSharp (3.119.4) e o HarfBuzzSharp (8.3.1.3) com suas bibliotecas nativas de Linux, todos MIT, que são incluídos no app; o THIRD-PARTY-NOTICES.txt dos próprios pacotes lista o código compilado nas bibliotecas nativas (Skia, HarfBuzz, FreeType, libpng, zlib e outros) sob suas próprias licenças. Cada licença foi lida do nuspec do próprio pacote.",
  "docs.credits.vigemBus":
    "O gamepad virtual em si é o {vigemBus}, licença BSD 3-Clause, de Benjamin Höglinger-Stelzer. Ele é uma instalação separada e não é distribuído com o Edgepad.",
} satisfies Record<keyof typeof en, string>;

export default credits;
