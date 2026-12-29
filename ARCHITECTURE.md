# Arquitetura

App Android único (`:app`), Kotlin 2.0, Jetpack Compose (Material 3), Hilt, MVVM com `StateFlow`. Sem bibliotecas de banco de dados ou mídia pesadas: SharedPreferences + `org.json`, `OkHttp`, sockets Java.

## Camadas

```
ui/ (Compose)  ──>  ui/MainViewModel  ──>  remote/  discovery/  media/  diag/  data/
                         │                    │         │          │       │
                         └──────────── StateFlow<UiState> ─────────────────┘
```

- **`core/`**: modelos imutáveis (`TvDevice`, `AppSettings`, `ConnectionState`, `DiagnosticReport`, `MediaStatus`, `Capability`) e o catálogo `RemoteKey` (nome lógico → `KEY_*` legado).
- **`remote/LegacyProtocol`**: codificação pura (sem I/O) do protocolo TCP 55000: `serializeString`, `handshake`, `key` e `LegacyResponseParser`. Funções puras = testáveis com bytes de referência.
- **`remote/LegacyRemoteClient`**: socket TCP, mutex de escrita, intervalo de 0,2 s entre teclas, handshake com espera de autorização (até 25 s), `closeNow()` para limpeza.
- **`remote/WakeOnLan`**: magic packet e envio broadcast UDP para portas 9 e 7.
- **`discovery/SsdpDiscovery`**: envia M-SEARCH (multicast e unicast), lê respostas e o XML de descrição via OkHttp; filtra Samsung/renderers e deduplica por UDN. `buildMSearch`/`parseHeaders` são helpers puros no companion.
- **`discovery/DeviceDescriptionParser`**: parser de XML UPnP por regex (tolerante a namespaces), extrai UDN, nome, modelo, MAC (`sec:WiFiMac`/`MACAddress`), controlURLs de AVTransport/RenderingControl e flag de renderer.
- **`media/DlnaClient`**: SOAP sobres HTTP para AVTransport/RenderingControl; helpers puros (`escapeXml`, `buildEnvelope`, `buildDidlMetadata`, `endpointsFor`, `extractTag`, `parseClock`, `formatClock`).
- **`media/MediaHttpServer`**: `ServerSocket` mínimo com `GET`/`HEAD`, `Range` (bytes/prefixo/sufixo), `Content-Range`, MIME e cabeçalhos DLNA. `parseRange` e `mimeTypeFor` puros no companion.
- **`data/SettingsStore`**: persistência em SharedPreferences (JSON): dispositivos, selecionado por UDN, histórico (limitado), configurações e último relatório.
- **`diag/Diagnostics`**: testes TCP (55000, 8001, 8002, 9197, 8080), HTTP Tizen, SSDP, descrição UPnP, ARP/MAC e handshake legado opcional; devolve `DiagnosticReport` com `CheckStatus`.
- **`domain/Capabilities`**: matriz de compatibilidade exibida em Compatibilidade/Apps e usada nos textos de limitação.
- **`ui/MainViewModel`**: única fonte de estado; orquestra clientes, persistência, descoberta, mídia e diagnóstico; expõe `UiState` e eventos de toast.
- **`ui/AppRoot` + `ui/screens/*`**: navegação Compose (`home`, `control`, `media`, `devices`, `more`, `compat`, `apps`, `diagnostics`, `settings`) e telas.

## Fluxos principais

- **Conexão**: `connect()` → `LegacyRemoteClient.connect()` (TCP 55000 + handshake) → `AccessGranted` vira `Connected`; `AuthorizationPending` mantém `AwaitingAuthorization`; o usuário aceita na TV.
- **Tecla**: `sendKey(RemoteKey)` → cliente → resposta `ControlAccepted` registra histórico OK; erro/`AccessDenied` registra falha e atualiza `ConnectionState`.
- **Descoberta**: `discover()` → SSDP → XML → mescla por UDN com dispositivos manuais; IP é atualizado, MAC preenchido quando ausente.
- **Mídia**: escolher arquivo (SAF, `OpenDocument`) → cópia para cache → `MediaHttpServer.start` com Range → `DlnaClient.setAvTransportUri` + `play` → controles e volume via SOAP.
- **Diagnóstico**: `runDiagnostics(includeLegacyHandshake)` → testes sequenciais com progresso → relatório salvo e interpretado na UI.

## Decisões

- **Sem Room/DataStore/Media3**: o estado cabe em SharedPreferences e o streaming é só um servidor HTTP de arquivo; menos dependências e build mais rápido.
- **Sem IP fixo**: dispositivos são chaveados por UDN; `TvDevice.manual` usa UDN sintético e é atualizado quando a descoberta encontra o mesmo IP.
- **Sem NSD/mDNS**: removido por não ser usado nessa geração; SSDP cobre descoberta.
- **UI honesta**: recursos incompatíveis são exibidos com nível e motivo em vez de botões decorativos.
- **Diagnóstico como validação**: como não houve TV física no desenvolvimento, o app coleta portas/XML/handshake e mostra a leitura em linguagem clara.
- **Segurança**: tráfego só na LAN, HTTP em texto claro permitido explicitamente (`usesCleartextTraffic`), sem credenciais armazenadas além do MAC/IP.
