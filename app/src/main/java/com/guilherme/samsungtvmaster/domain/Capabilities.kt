package com.guilherme.samsungtvmaster.domain

import com.guilherme.samsungtvmaster.core.Capability
import com.guilherme.samsungtvmaster.core.SupportLevel

/**
 * Matriz de compatibilidade da UN32J4300 (J Series 2015).
 * Nenhum item foi confirmado em uma TV física durante o desenvolvimento:
 * o aparelho não estava acessível pela rede do ambiente de build.
 */
object Capabilities {

    const val TARGET_MODEL = "UN32J4300AGXZD (J Series 2015, 1366x768)"

    val items: List<Capability> = listOf(
        Capability(
            id = "legacy_remote",
            title = "Controle remoto (protocolo legado TCP 55000)",
            level = SupportLevel.PROVAVEL,
            summary = "Handshake e teclas KEY_* no formato usado por TVs Samsung pré-2016 (samsungctl).",
            evidence = "O manual oficial de 2015 confirma Smart Hub/Apps, mas não cita o protocolo. O samsungctl usa a porta 55000 em TVs até 2015 e 8001 (WebSocket) a partir de 2016. A TV não estava acessível na rede de desenvolvimento (sem rota).",
            nextStep = "Ligue a TV, conecte o celular no mesmo Wi-Fi, aceite o pedido de acesso na tela e use o Diagnóstico para confirmar a porta 55000 e o handshake."
        ),
        Capability(
            id = "power_off",
            title = "Desligar pelo controle (KEY_POWEROFF)",
            level = SupportLevel.PROVAVEL,
            summary = "Envia a tecla KEY_POWEROFF pela conexão legada.",
            evidence = "Mesma incerteza do controle legado; a tecla existe no catálogo do samsungctl, mas não foi testada neste modelo.",
            nextStep = "Testar com a TV ligada. Se a TV ignorar, o protocolo legado não está ativo neste firmware."
        ),
        Capability(
            id = "wol",
            title = "Ligar pela rede (Wake-on-LAN)",
            level = SupportLevel.EXPERIMENTAL,
            summary = "Magic packet UDP em broadcast; exige MAC e suporte da TV em standby.",
            evidence = "O manual não documenta WOL. Modelos de entrada de 2015 podem não manter a rede ativa em standby. O MAC precisa ser informado manualmente (SSDP nem sempre expõe).",
            nextStep = "Cadastre o MAC em Dispositivos, deixe a TV em standby e teste. Se não ligar, WOL não está disponível neste aparelho."
        ),
        Capability(
            id = "dlna_discovery",
            title = "Descoberta SSDP/UPnP",
            level = SupportLevel.PROVAVEL,
            summary = "M-SEARCH em 239.255.255.250:1900 e leitura do XML de descrição (friendlyName, modelo, UDN, DMR).",
            evidence = "TVs Samsung com Smart Hub tipicamente anunciam MediaRenderer (DMR) via UPnP. O manual não detalha DLNA. Multicast pode ser bloqueado por roteadores.",
            nextStep = "Usar 'Procurar TVs' em Dispositivos; se não achar, cadastrar o IP manualmente e rodar o Diagnóstico."
        ),
        Capability(
            id = "dlna_cast",
            title = "Enviar vídeo/áudio do celular para a TV (DLNA DMR)",
            level = SupportLevel.PROVAVEL,
            summary = "Servidor HTTP local com Range + SOAP AVTransport/RenderingControl (SetAVTransportURI, Play, Pause, Stop, Volume/Mute).",
            evidence = "Depende de a TV expor o renderer DMR em 9197 (ou no controlURL do XML UPnP) e de aceitar o protocolInfo/container enviado. Codecs suportados variam (MP4/H.264 e MP3 são os mais seguros).",
            nextStep = "Testar com um MP4 H.264/AAC pequeno. O app mostra o erro SOAP retornado pela TV; formatos como MKV/HEVC podem ser recusados."
        ),
        Capability(
            id = "smart_hub",
            title = "Atalho para o Smart Hub (KEY_CONTENTS)",
            level = SupportLevel.PROVAVEL,
            summary = "Abre o Smart Hub enviando KEY_CONTENTS.",
            evidence = "O manual confirma o Smart Hub; a tecla é a usada por projetos abertos, sem confirmação neste firmware.",
            nextStep = "Testar com a TV conectada."
        ),
        Capability(
            id = "legacy_websocket_8002",
            title = "WebSocket alternativo na porta 8002",
            level = SupportLevel.INCONCLUSIVO,
            summary = "Apenas diagnosticado (porta aberta ou não); não é usado para comandos.",
            evidence = "Alguns apps antigos usam 8002 em TVs 2014/2015, mas o protocolo não é documentado oficialmente e varia por firmware.",
            nextStep = "O Diagnóstico informa se a porta está aberta; não há implementação de comandos por ela."
        ),
        Capability(
            id = "tizen_ws_api",
            title = "API moderna WebSocket/REST (Tizen 2016+)",
            level = SupportLevel.INCOMPATIVEL,
            summary = "Porta 8001 /ws e REST http://IP:8001/api/v2/ (apps, launch, instalação, texto).",
            evidence = "Surgiu nas TVs Tizen a partir de 2016; a J4300 é de 2015 (manual oficial). O Diagnóstico verifica a porta apenas para detectar se o firmware é outro.",
            nextStep = "Nenhuma: em J4300 esse caminho não existe. Se o diagnóstico achar 8001 com API Tizen, a TV é outro modelo/firmware."
        ),
        Capability(
            id = "app_management",
            title = "Listar/instalar/abrir apps da TV",
            level = SupportLevel.INCOMPATIVEL,
            summary = "Sem API legada documentada para listar, instalar, desinstalar ou iniciar aplicativos individualmente.",
            evidence = "A API de aplicativos só existe no ecossistema Tizen 2016+. O Smart Hub/Apps é acessado apenas como menu (KEY_CONTENTS).",
            nextStep = "Usar o atalho do Smart Hub. Não há botões de apps individuais porque seriam decorativos."
        ),
        Capability(
            id = "text_input",
            title = "Envio de texto / teclado virtual na TV",
            level = SupportLevel.INCOMPATIVEL,
            summary = "Não implementado: a API de texto é Tizen 2016+.",
            evidence = "O protocolo legado conhecido só expõe teclas KEY_*; não há comando de texto documentado.",
            nextStep = "Digitar usando as teclas numéricas e direcionais."
        ),
        Capability(
            id = "screen_mirroring",
            title = "Espelhamento de tela (Screen Mirroring) dentro do app",
            level = SupportLevel.INCOMPATIVEL,
            summary = "O app não transmite a tela do celular; apenas explica e abre as configurações do sistema.",
            evidence = "O manual confirma Screen Mirroring na TV, mas o Android não oferece API pública para um app iniciar Miracast/Wi-Fi Display. O caminho é o menu de transmissão do sistema.",
            nextStep = "Usar o botão que abre as configurações de transmissão do Android."
        ),
        Capability(
            id = "dial",
            title = "DIAL (abrir apps por deep link)",
            level = SupportLevel.INCONCLUSIVO,
            summary = "Não implementado; o Diagnóstico consulta SSDP mas não confirma DIAL.",
            evidence = "Não há evidência para a J4300 e o manual não menciona DIAL/YouTube casting.",
            nextStep = "Sem ação no momento."
        ),
        Capability(
            id = "platform_os",
            title = "Sistema operacional da TV",
            level = SupportLevel.INCONCLUSIVO,
            summary = "Orsay ou Tizen anterior: o manual não declara o SO.",
            evidence = "O manual de 2015 cita Smart Hub, Samsung Apps e Screen Mirroring, sem nomear a plataforma. Pela data (2015), espera-se família Orsay/pré-Tizen, mas isso não está documentado.",
            nextStep = "O Diagnóstico pode indicar indiretamente: 55000 aberta sugere protocolo legado; 8001/API Tizen sugere Tizen."
        )
    )

    val byId: Map<String, Capability> = items.associateBy { it.id }
}
