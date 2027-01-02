package com.miejercito.compat.xaero;

/** Los resaltadores de Xaero guardan el color como azul, verde, rojo y opacidad, del byte mas alto al mas bajo. */
final class XaeroColor {
    private XaeroColor() {}

    static int pack(int argb) { return (argb & 255) << 24 | (argb >> 8 & 255) << 16 | (argb >> 16 & 255) << 8 | argb >>> 24; }
}
