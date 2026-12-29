# Testes

## Automatizados (JVM, sem Android)

Rodam no CI com `./gradlew --no-daemon testDebugUnitTest`. Último resultado: **29 testes, 0 falhas** (run `52432392398`, GitHub Actions).

| Arquivo | Cobre |
|---|---|
| `remote/LegacyProtocolTest.kt` | Handshake e teclas contra bytes de referência (`handshake("Android Remote","","TvMaster")`, `KEY_VOLUP`, `KEY_POWEROFF`); formato `[len][0][base64]`; parser de resposta para `AccessGranted`, `AccessDenied`, `ControlAccepted`, `AuthorizationPending` (0x0a), `AuthorizationCancelled` (0x65), `Unknown` e `Malformed`; todas as teclas serializam em < 255 bytes |
| `discovery/DiscoveryAndMediaTest.kt` | Parser do XML UPnP (Samsung com namespace `sec:WiFiMac`, controlURLs, renderer); retorno nulo para XML irrelevante; `resolveUrl` relativo/absoluto; `buildMSearch`; `parseHeaders`; `parseRange` (normal, aberto, sufixo, inválido); `mimeTypeFor`/`isVideoMime`; DIDL-Lite com escape e classe UPnP; envelope SOAP; `extractTag`; `parseClock`/`formatClock`; `endpointsFor` (descoberto vs template) |
| `remote/WakeOnLanAndKeysTest.kt` | Magic packet (102 bytes, 6×FF + 16×MAC), normalização de MAC, unicidade de `RemoteKey` e prefixo `KEY_`, favoritos |

Esses testes não tocam rede nem TV: provam a codificação/decodificação e os parsers.

## Manual (na TV física — pendente)

Nenhum teste foi executado em uma UN32J4300 real; o aparelho não estava acessível na rede do ambiente de desenvolvimento (`No route to host` em 55000/8001/8002/8080/9197/1900). Use o roteiro em `COMPATIBILITY.md` e a tela **Diagnóstico**:

1. **Diagnóstico rápido**: rede do celular (Wi-Fi/permissões/sub-rede), portas TCP 55000/8001/8002/9197/8080, API Tizen, SSDP, descrição UPnP, MAC via ARP. Sem SSDP, **Procurar TVs** cai para varredura TCP da sub-rede.
2. **Diagnóstico completo**: inclui handshake legado (a TV mostra o pedido de autorização).
3. **Controle**: aceitar na TV e enviar VOL+, MENU, RETURN, navegação.
4. **Smart Hub**: `KEY_CONTENTS`.
5. **Mídia**: MP4 H.264/AAC e MP3 via DLNA.
6. **WOL**: com MAC salvo e TV em standby.

## Interpretando o diagnóstico

- **55000 aberta** → protocolo legado presente; se o handshake falhar, o firmware pode usar outro formato ou recusar o controle.
- **8001 aberta + API Tizen** → firmware Tizen (não esperado na J4300); controle legado pode não existir.
- **55000 fechada** → TV desligada, em outra rede/isolation, ou controle por IP desabilitado.
- **DMR=sim no XML UPnP** → DLNA provável; **DMR não** → app ainda tenta `:9197/dmr/control/`.
