package com.miejercito;

import com.miejercito.reino.Genome;

/** NPC con cuerpo y piel generados a partir de su genetica. */
public interface Identified {
    long genes();

    /** La segunda mitad de los genes: orejas, cola, cuernos, alas... */
    long traits();

    /** Como se siente: posicion en Mood. */
    int mood();

    String outfit();

    default Genome genome() { return Genome.unpack(genes(), traits()); }
}
