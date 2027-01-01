package com.miejercito.criatura.dragon;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Las condiciones del huevo. Necesita calor suave y oscuridad: si falta una de las dos, se para. Con buen lecho, humedad y algo de veneno
 * que absorber, va a su ritmo; sin ellos, mucho mas despacio.
 *
 * @param warmth calor que le llega (bien entre 0.55 y 1.3) @param light luz @param bed bloques oscuros y humedos que lo rodean @param damp agua cerca o lluvia
 */
public record Incubation(double warmth, int light, int bed, boolean damp, boolean venom) {
    public static final double COLD = 0.55, HOT = 1.30;
    public static final int DARK = 7, NEST = 8;

    /** Lo que mas le molesta ahora, para las pistas. */
    public enum State { THRIVING, SLOW_VENOM, SLOW_BED, SLOW_DRY, COLD, HOT, BRIGHT }

    static Incubation at(ServerLevel level, BlockPos pos, boolean venom) {
        double warm = Mth.clamp(level.getBiome(pos).value().getBaseTemperature(), -0.5F, 2F);
        // Bajo tierra, el clima de arriba apenas llega
        if (level.getBrightness(LightLayer.SKY, pos) == 0) warm = Mth.lerp(0.5, warm, 0.5);
        boolean damp = level.isRainingAt(pos.above());
        for (BlockPos p : BlockPos.betweenClosed(pos.offset(-3, -3, -3), pos.offset(3, 2, 3))) {
            BlockState s = level.getBlockState(p);
            if (s.isAir()) continue;
            double near = 1 / (1 + Math.sqrt(p.distSqr(pos)) * 0.45);
            boolean lit = !s.hasProperty(CampfireBlock.LIT) || s.getValue(CampfireBlock.LIT);
            if (s.is(DragonContent.HOT) && lit) warm += 0.50 * near;
            else if (s.is(DragonContent.WARM) && lit) warm += 0.22 * near;
            else if (s.is(DragonContent.COLD)) warm -= 0.30 * near;
            if (s.getFluidState().is(FluidTags.WATER)) damp = true;
        }
        int sky = level.canSeeSky(pos) && level.isDay() && !level.isRaining() ? level.getBrightness(LightLayer.SKY, pos) : Math.max(0, level.getBrightness(LightLayer.SKY, pos) - level.getSkyDarken() - 4);
        return new Incubation(warm, Math.max(sky, level.getBrightness(LightLayer.BLOCK, pos)), bed(level, pos), damp, venom);
    }

    /** Cuantos bloques de lecho sombrio tiene debajo y alrededor. */
    static int bed(ServerLevel level, BlockPos pos) {
        int n = 0;
        for (BlockPos p : BlockPos.betweenClosed(pos.offset(-2, -1, -2), pos.offset(2, 1, 2))) if (level.getBlockState(p).is(DragonContent.BED)) n++;
        return n;
    }

    public State state() {
        if (warmth < COLD) return State.COLD;
        if (warmth > HOT) return State.HOT;
        if (light > DARK) return State.BRIGHT;
        if (bed < NEST) return State.SLOW_BED;
        if (!venom) return State.SLOW_VENOM;
        return damp ? State.THRIVING : State.SLOW_DRY;
    }

    /** A que parte de su ritmo avanza. */
    public double rate() {
        if (warmth < COLD || warmth > HOT || light > DARK) return 0;
        return (bed >= NEST ? 1 : 0.4) * (venom ? 1 : 0.45) * (damp ? 1 : 0.7);
    }

    /** Frio o calor extremos lo debilitan. */
    boolean harsh() { return warmth < 0.15 || warmth > 2.1; }
}
