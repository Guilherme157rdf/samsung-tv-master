# Compatibilidade — Samsung UN32J4300AGXZD

Modelo alvo: **UN32J4300AGXZD** — J Series 2015, 1366×768, Smart Hub, Samsung Apps, Screen Mirroring (conforme o manual oficial de 2015).

> **Nada aqui foi confirmado em TV física.** As classificações vêm de: (a) manual oficial, (b) protocolo conhecido da linha, (c) testes unitários com bytes de referência. O app inclui um Diagnóstico que transforma isso em evidência na sua rede.

## Legenda

| Nível | Significado |
|---|---|
| **Confirmado** | Comprovado por teste executável neste repositório (não implica TV física) |
| **Provável** | Forte evidência documental/protocolo; ainda não visto na sua TV |
| **Experimental** | Pode funcionar; depende de configuração/firmware |
| **Inconclusivo** | Evidência insuficiente |
| **Incompatível** | Não existe no modelo ou não é acessível por API pública |

## Matriz

| Recurso | Nível | Evidência / observação | Como confirmar |
|---|---|---|---|
| Controle remoto (teclas, D-pad, volume, canais, dígitos, cores) | **Provável** | Protocolo legado TCP 55000 (formato `samsungctl`), pacotes `KEY_*`; bytes de referência cobertos por testes | Conectar, aceitar na TV e enviar teclas pelo Controle |
| Desligar (`KEY_POWEROFF`) | **Provável** | Mesma sessão legada | Tecla Desligar com a TV ligada |
| Ligar por Wake-on-LAN | **Experimental** | Magic packet UDP broadcast; exige MAC e WOL habilitado/standby com rede ativa; modelos de entrada podem não ter | Salvar MAC, desligar a TV, enviar WOL; diagnóstico mostra o MAC obtido via ARP |
| Descoberta SSDP/UPnP | **Provável** | M-SEARCH em 239.255.255.250:1900 + broadcast da sub-rede + leitura do XML de descrição; fallback de varredura TCP 55000/9197 | Dispositivos → Procurar TVs |
| Cadastro manual por IP | **Confirmado** | Não depende da TV | Adicionar IP manualmente |
| Smart Hub / Samsung Apps (abrir) | **Provável** | Tecla `KEY_CONTENTS`/`KEY_SMART_HUB` no protocolo legado | Botão Smart Hub |
| Mídia DLNA (celular → TV) | **Provável** | DMR UPnP (AVTransport/RenderingControl) + servidor HTTP local com Range; caminho padrão `:9197/dmr/control/` | Diagnóstico mostra `DMR=sim`; testar MP4 H.264/AAC |
| Diagnóstico | **Confirmado** | Testes TCP/SSDP/HTTP/ARP no próprio aparelho | Rodar no app |
| Gerenciar apps (listar/instalar/abrir individualmente) | **Incompatível** | Não há API no protocolo legado; API de apps é Tizen (2016+, porta 8001) | — |
| Tizen API (8001) / `/api/v2/` | **Incompatível** | J4300 é 2015, anterior ao Tizen; o diagnóstico testa a porta para confirmar | Diagnóstico: TCP 8001 |
| Teclado virtual / envio de texto | **Incompatível** | Protocolo só expõe `KEY_*`; não há campo de texto na TV | — |
| Screen Mirroring iniciado pelo app | **Incompatível** | Android não expõe API pública para iniciar Miracast; a TV tem o recurso, o app só abre as configurações do Android | Aba Apps → configurações de transmissão |
| DIAL | **Inconclusivo** | Descoberta testada no SSDP; nenhum uso implementado | — |
| SO da TV (Orsay vs Tizen) | **Inconclusivo** | Manual não declara; pela data espera-se Orsay/pré-Tizen. 55000 aberta sugere legado; 8001 aberta sugere Tizen | Diagnóstico |

## Decisões por falta de evidência

- **NSD/mDNS** foi removido: não é usado por TVs Samsung dessa geração para controle; ficaram apenas SSDP e manual.
- **Namespaces de UI**: recursos de apps, teclado e Screen Mirroring aparecem nas telas **Apps** e **Compatibilidade** com o nível e o motivo, em vez de botões que não funcionariam.
- Nenhum IP de TV é fixo no código; o endereço de referência `192.168.18.239` aparece só como exemplo de placeholder.

## Roteiro de validação na sua TV

1. Rode **Diagnóstico rápido**: confirme a primeira checagem de rede do celular (Wi-Fi, permissões, mesma sub-rede) e anote TCP 55000, TCP 8001/8002, 9197, SSDP e XML UPnP.
2. Se 55000 abrir, rode **Diagnóstico completo** e aceite o pedido na TV; o handshake diz se o formato legado foi aceito.
3. Conecte e envie teclas simples (VOL+, HOME/MENU, RETURN).
4. Teste Smart Hub (`KEY_CONTENTS`).
5. Teste mídia com um MP4 H.264/AAC pequeno; se falhar, tente MP3.
6. Teste WOL com o MAC salvo e a TV em standby.

Se algum passo falhar, o relatório de diagnóstico (portas + XML + handshake) é o dado que permite ajustar o app.
