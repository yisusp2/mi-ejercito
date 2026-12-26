package com.miejercito.reino;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

/** Los tres reinos vecinos. */
public enum Foreign {
    NORTH("Reino de Hielmar", "Rey Orvar el Cauto"),
    EAST("Sultanato de Qasir", "Sultana Zahira la Sabia"),
    WEST("Ducado de Brumaval", "Duque Aimar el Ambicioso");

    public final String label, ruler;
    public final UUID id;

    Foreign(String label, String ruler) {
        this.label = label;
        this.ruler = ruler;
        this.id = UUID.nameUUIDFromBytes(("miejercito:" + name()).getBytes(StandardCharsets.UTF_8));
    }
}
