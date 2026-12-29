# TV Master — Samsung UN32J4300

Controle remoto local (Android 8.0+, Kotlin + Jetpack Compose) para a Samsung **UN32J4300AGXZD** (J Series 2015, 1366×768). Sem nuvem, sem conta, sem anúncios: o celular fala direto com a TV na rede local.

> **Nenhum recurso foi testado em uma TV física durante o desenvolvimento** (o aparelho não estava acessível pela rede do ambiente de build). A classificação de compatibilidade é feita por evidência e pode ser verificada na sua rede pela tela **Diagnóstico** do app.

## Download

- APK (debug, assinado com a chave de debug): aba **Releases** → `v1.0.0` → `samsung-tv-master-1.0.0-debug.apk`
- Artifact do CI: `samsung-tv-master-debug-apk` no último workflow verde

## O que o app faz

| Área | Recursos | Nível (J4300) |
|---|---|---|
| Controle remoto | D-pad, OK, Voltar, Menu, Fonte, Guia, Ferramentas, Info, volume, mudo, canais, lista, dígitos, teclas coloridas, mídia, Smart Hub, extras, touchpad virtual | **Provável** (protocolo legado TCP 55000, formato do `samsungctl`/`Ape`, com dados de referência fixados em teste) |
| Ligar/desligar | Tecla `KEY_POWEROFF` pela sessão legada; ligar por Wake-on-LAN (magic packet UDP, precisa do MAC) | Desligar **provável**; WOL **experimental** |
| Descoberta | SSDP/UPnP na porta 1900 (+ broadcast da sub-rede), lê o XML de descrição, filtra Samsung/renderers; se o SSDP não responder, varredura TCP curta na sub-rede (55000/9197); cadastro manual por IP; MAC via XML/ARP | **Provável** |
| Mídia DLNA | Envia vídeo/áudio do celular como renderer (SOAP AVTransport/RenderingControl), servidor HTTP local com Range, play/pause/stop, volume/mudo | **Provável** (depende do DMR da TV e do codec) |
| Diagnóstico | Mostra Wi-Fi/permissões (NEARBY_WIFI_DEVICES/Localização), IP/sub-rede do celular e se a TV está na mesma sub-rede; testa TCP 55000/8001/8002/9197/8080, API Tizen, SSDP, XML UPnP, ARP/MAC e handshake legado completo (25 s); relatório salvo | **Confirmado** (testes locais no aparelho) |
| Smart Hub / Apps | Abre o Smart Hub (`KEY_CONTENTS`), Menu, Ferramentas, Voltar | Abrir **provável**; listar/instalar/abrir apps individualmente **incompatível** |
| Android → TV | Atalho para as configurações de transmissão do Android (Screen Mirroring/Miracast) | **Incompatível** iniciar pelo app (sem API pública); caminho manual |
| Texto | Teclas numéricas e direcional | **Incompatível** com teclado virtual (não existe nesta geração) |

Detalhes e evidências: [`COMPATIBILITY.md`](COMPATIBILITY.md).

## Como usar

1. Instale o APK (permita "instalar de fontes desconhecidas").
2. Deixe celular e TV no **mesmo Wi‑Fi** (sem isolamento de clientes no roteador). Aceite as permissões de Wi-Fi/localização quando o app pedir; **Bluetooth não é necessário**.
3. Aba **Dispositivos**: toque em **Procurar TVs** ou cadastre o IP manualmente (ex.: `192.168.18.239`) e, se quiser ligar por WOL, o MAC.
4. Selecione a TV e toque em **Conectar**. Na primeira vez a TV mostra um pedido de permissão para o controle `"TV Master"` — **aceite na TV** (até 25 s).
5. Use **Controle**, **Mídia** etc. O resultado de cada tecla aparece no histórico.
6. Se algo falhar, rode **Mais → Diagnóstico** e salve o relatório: ele mostra exatamente quais portas/serviços a sua TV expõe.

## Build

Requisitos: JDK 17, Android SDK 35 (`platforms;android-35`, `build-tools;35.0.0`).

```bash
./gradlew testDebugUnitTest
./gradlew assembleDebug
# APK: app/build/outputs/apk/debug/app-debug.apk
```

O CI (`.github/workflows/android.yml`) roda os dois comandos a cada push e publica o APK como artifact.

## Estrutura

```
app/src/main/java/com/guilherme/samsungtvmaster/
  core/        RemoteKey, Models
  remote/      LegacyProtocol, LegacyRemoteClient, WakeOnLan
  discovery/   SsdpDiscovery, DeviceDescriptionParser
  media/       DlnaClient, MediaHttpServer
  data/        SettingsStore (SharedPreferences + JSON)
  diag/        Diagnostics
  domain/      Capabilities (matriz de compatibilidade)
  ui/          MainViewModel, AppRoot, theme, components, screens
app/src/test/  testes JVM puros (protocolo, parser, DLNA, HTTP, WOL, teclas)
```

Arquitetura e decisões: [`ARCHITECTURE.md`](ARCHITECTURE.md). Testes: [`TESTING.md`](TESTING.md).

## Limitações conhecidas

- O protocolo legado é engenharia reversa de projetos abertos; firmware diferente pode recusar o handshake ou exigir outro formato.
- Não há controle de apps instalados, teclado virtual nem Tizen (8001): a J4300 é de 2015.
- O servidor HTTP de mídia roda dentro do processo do app; se o Android matar o app, a reprodução para.
- Sem `seek`/playlist na mídia; os botões refletem o que o renderer aceita.
- Sem validação em TV física: use o Diagnóstico para gerar evidência real.
