package com.miejercito;

/** Botones de la ventana de conversacion. */
public enum TalkAction {
    CHAT("¿Qué tal?"), STORY("Tu historia"), FAMILY("Tu familia"), WORK("Tu trabajo"),
    COMPLIMENT("Halagar"), JOKE("Chiste"), GIFT("Regalar"), TRADE("Comerciar"),
    FOLLOW("Sígueme"), STAY("Quédate"), HOME("Vive aquí"), JOB("Deja tu oficio"),
    GUARD("Vigila"), REST("Descansa"), INVENTORY("Equipo"), CHEER("Arengar"), REPORT("Informe");

    public final String label;

    TalkAction(String label) { this.label = label; }
}
