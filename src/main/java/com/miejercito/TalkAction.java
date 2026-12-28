package com.miejercito;

/** Botones de la ventana de conversacion. */
public enum TalkAction {
    CHAT("¿Qué tal?"), STORY("Tu historia"), FAMILY("Tu familia"), WORK("Tu trabajo"),
    COMPLIMENT("Halagar"), JOKE("Chiste"), GIFT("Regalar"), TRADE("Comerciar"),
    FOLLOW("Sígueme"), STAY("Quédate"), GUARD("Vigila"), REST("Descansa"), INVENTORY("Equipo"), CHEER("Arengar"), REPORT("Informe"),
    NATION("Tu reino"), PRESENT("Obsequio"), PACT("Pacto comercial"), ALLY("Alianza"), WAR("Declarar guerra"),
    PEACE("Paz (32)");

    public final String label;

    TalkAction(String label) { this.label = label; }
}
