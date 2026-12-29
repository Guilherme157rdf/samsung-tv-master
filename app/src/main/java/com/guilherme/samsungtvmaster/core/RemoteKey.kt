package com.guilherme.samsungtvmaster.core

enum class KeyCategory(val label: String) {
    NAVIGATION("Navegação"),
    VOLUME("Volume"),
    CHANNEL("Canal"),
    MEDIA("Mídia"),
    DIGITS("Dígitos"),
    COLOR("Teclas coloridas"),
    SYSTEM("Sistema"),
    EXTRA("Extras")
}

/**
 * Teclas do protocolo legado Samsung (TCP 55000). Os nomes seguem o catálogo
 * usado por projetos abertos como o samsungctl; a TV pode ignorar teclas que
 * não existam no controle original do modelo.
 */
enum class RemoteKey(
    val legacyKey: String,
    val label: String,
    val category: KeyCategory
) {
    POWER_OFF("KEY_POWEROFF", "Desligar", KeyCategory.SYSTEM),
    POWER_ON("KEY_POWERON", "Ligar", KeyCategory.SYSTEM),

    UP("KEY_UP", "Cima", KeyCategory.NAVIGATION),
    DOWN("KEY_DOWN", "Baixo", KeyCategory.NAVIGATION),
    LEFT("KEY_LEFT", "Esquerda", KeyCategory.NAVIGATION),
    RIGHT("KEY_RIGHT", "Direita", KeyCategory.NAVIGATION),
    ENTER("KEY_ENTER", "OK", KeyCategory.NAVIGATION),
    RETURN("KEY_RETURN", "Voltar", KeyCategory.NAVIGATION),
    MENU("KEY_MENU", "Menu", KeyCategory.NAVIGATION),
    SOURCE("KEY_SOURCE", "Fonte", KeyCategory.NAVIGATION),
    GUIDE("KEY_GUIDE", "Guia", KeyCategory.NAVIGATION),
    TOOLS("KEY_TOOLS", "Ferramentas", KeyCategory.NAVIGATION),
    INFO("KEY_INFO", "Info", KeyCategory.NAVIGATION),
    EXIT("KEY_EXIT", "Sair", KeyCategory.NAVIGATION),
    CH_LIST("KEY_CH_LIST", "Lista de canais", KeyCategory.NAVIGATION),

    VOL_UP("KEY_VOLUP", "Volume +", KeyCategory.VOLUME),
    VOL_DOWN("KEY_VOLDOWN", "Volume −", KeyCategory.VOLUME),
    MUTE("KEY_MUTE", "Mudo", KeyCategory.VOLUME),

    CH_UP("KEY_CHUP", "Canal +", KeyCategory.CHANNEL),
    CH_DOWN("KEY_CHDOWN", "Canal −", KeyCategory.CHANNEL),

    PLAY("KEY_PLAY", "Play", KeyCategory.MEDIA),
    PAUSE("KEY_PAUSE", "Pause", KeyCategory.MEDIA),
    STOP("KEY_STOP", "Stop", KeyCategory.MEDIA),
    REWIND("KEY_REWIND", "Retroceder", KeyCategory.MEDIA),
    FAST_FORWARD("KEY_FF", "Avançar", KeyCategory.MEDIA),
    RECORD("KEY_REC", "Gravar", KeyCategory.MEDIA),

    NUM_0("KEY_0", "0", KeyCategory.DIGITS),
    NUM_1("KEY_1", "1", KeyCategory.DIGITS),
    NUM_2("KEY_2", "2", KeyCategory.DIGITS),
    NUM_3("KEY_3", "3", KeyCategory.DIGITS),
    NUM_4("KEY_4", "4", KeyCategory.DIGITS),
    NUM_5("KEY_5", "5", KeyCategory.DIGITS),
    NUM_6("KEY_6", "6", KeyCategory.DIGITS),
    NUM_7("KEY_7", "7", KeyCategory.DIGITS),
    NUM_8("KEY_8", "8", KeyCategory.DIGITS),
    NUM_9("KEY_9", "9", KeyCategory.DIGITS),

    RED("KEY_RED", "Vermelho", KeyCategory.COLOR),
    GREEN("KEY_GREEN", "Verde", KeyCategory.COLOR),
    YELLOW("KEY_YELLOW", "Amarelo", KeyCategory.COLOR),
    BLUE("KEY_BLUE", "Azul", KeyCategory.COLOR),

    SMART_HUB("KEY_CONTENTS", "Smart Hub", KeyCategory.SYSTEM),
    HDMI("KEY_HDMI", "HDMI", KeyCategory.SYSTEM),
    TV("KEY_DTV", "TV digital", KeyCategory.SYSTEM),
    PICTURE_SIZE("KEY_PICTURE_SIZE", "Tamanho da imagem", KeyCategory.EXTRA),
    SUBTITLE("KEY_SUBTITLE", "Legendas", KeyCategory.EXTRA),
    SLEEP("KEY_SLEEP", "Sleep", KeyCategory.EXTRA),
    FAVORITES("KEY_FAVCH", "Favoritos", KeyCategory.EXTRA),
    E_MANUAL("KEY_E-MANUAL", "Manual", KeyCategory.EXTRA);

    val id: String get() = name

    companion object {
        fun fromId(id: String): RemoteKey? = entries.firstOrNull { it.name == id }
        fun favorites(): List<RemoteKey> = listOf(
            POWER_OFF, VOL_UP, VOL_DOWN, MUTE, CH_UP, CH_DOWN, MENU, SOURCE, SMART_HUB, RETURN
        )
    }
}
