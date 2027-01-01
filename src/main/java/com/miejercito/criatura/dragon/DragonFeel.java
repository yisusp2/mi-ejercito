package com.miejercito.criatura.dragon;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Humo, niebla y pavesas. Cada efecto nace en el cliente, solo mientras dura lo que lo provoca: un dragon tranquilo casi no suelta nada. */
final class DragonFeel {
    private DragonFeel() {}

    private static double spread(RandomSource r, double s) { return (r.nextDouble() - 0.5) * 2 * s; }

    static void tick(DragonSombrio d) {
        Level level = d.level();
        RandomSource r = d.getRandom();
        DragonAct act = d.getAct();
        int time = d.getActTime();
        float k = d.size();
        switch (act) {
            case BREATH_IN -> {
                Vec3 m = d.mouth();
                for (int i = 0; i < 2; i++) {
                    Vec3 o = new Vec3(spread(r, 1.6), spread(r, 1.2), spread(r, 1.6)).scale(k);
                    level.addParticle(DragonContent.VENOM.get(), m.x + o.x, m.y + o.y, m.z + o.z, -o.x * 0.12, -o.y * 0.12, -o.z * 0.12);
                }
            }
            case BREATH -> {
                Vec3 m = d.mouth(), a = d.aimed(), own = d.getDeltaMovement();
                double reach = DragonConfig.get(DragonConfig.BREATH_RANGE) * (0.35 + 0.65 * d.bulk()), speed = reach * 0.072;
                int n = d.bulk() > 0.6 ? 7 : 4;
                for (int i = 0; i < n; i++) {
                    double s = speed * (0.75 + r.nextDouble() * 0.5);
                    Vec3 p = m.add(a.scale(r.nextDouble() * 1.2));
                    level.addParticle(DragonContent.VENOM.get(), true, p.x, p.y, p.z, a.x * s + spread(r, 0.10) + own.x, a.y * s + spread(r, 0.10) + own.y, a.z * s + spread(r, 0.10) + own.z);
                }
                if (r.nextInt(3) == 0) level.addParticle(DragonContent.SMOKE.get(), m.x, m.y + 0.3, m.z, a.x * 0.1, 0.05, a.z * 0.1);
            }
            case WAVE -> wave(d, level, r, time, k);
            case ROAR, THREAT -> { if (time > 10 && time < 48 && time % 2 == 0) shroud(d, level, r, k, 1); }
            case VEIL -> { if (time > 6 && time < 26) for (int i = 0; i < 5; i++) shroud(d, level, r, k, 1); }
            case DEATH -> { if (d.deathTime > 60 && d.deathTime % 2 == 0) shroud(d, level, r, k, 2); }
            default -> { }
        }
        if (d.isVeiled()) for (int i = 0; i < 2; i++) shroud(d, level, r, k, 1);
        // Un hilo de sombra alrededor de la cabeza, muy de vez en cuando; algo mas si esta furioso
        boolean angry = d.getMood() == DragonSombrio.Mood.FIGHTING || d.getMood() == DragonSombrio.Mood.THREATENING;
        if (r.nextInt(angry ? 7 : 55) == 0 && !d.isDeadOrDying() && d.bulk() > 0.3F) {
            Vec3 h = d.head.centre();
            level.addParticle(DragonContent.SMOKE.get(), h.x + spread(r, 0.7 * k), h.y + spread(r, 0.5 * k), h.z + spread(r, 0.7 * k), spread(r, 0.01), 0.02, spread(r, 0.01));
        }
        if (r.nextInt(angry ? 12 : 90) == 0 && !d.isBaby() && !d.isDeadOrDying()) level.addParticle(DragonContent.SPARK.get(), d.getRandomX(0.5), d.getY() + d.getBbHeight() * (0.3 + 0.6 * r.nextDouble()), d.getRandomZ(0.5), 0, 0.01, 0);
    }

    private static void shroud(DragonSombrio d, Level level, RandomSource r, float k, int kind) {
        double a = r.nextDouble() * Math.PI * 2, far = (1.2 + r.nextDouble() * 1.8) * k;
        level.addParticle(DragonContent.SMOKE.get(), d.getX() + Math.cos(a) * far, d.getY() + (0.3 + r.nextDouble() * 4) * k * (kind == 2 ? 0.4 : 1), d.getZ() + Math.sin(a) * far, -Math.sin(a) * 0.05, 0.015, Math.cos(a) * 0.05);
    }

    /** El frente de oscuridad, que recorre el mismo camino que el golpe del servidor. */
    private static void wave(DragonSombrio d, Level level, RandomSource r, int time, float k) {
        if (time < 14) {
            Vec3 c = d.centre().add(d.forward().scale(2 * k));
            for (int i = 0; i < 3; i++) {
                Vec3 o = new Vec3(spread(r, 3), spread(r, 2.4), spread(r, 3)).scale(k);
                level.addParticle(DragonContent.SPARK.get(), c.x + o.x, c.y + o.y, c.z + o.z, -o.x * 0.1, -o.y * 0.1, -o.z * 0.1);
            }
            return;
        }
        int step = time - DragonAct.WAVE.from;
        if (step < 0 || step > 11) return;
        Vec3 along = d.isFlying() || d.ridden() ? d.aimed() : Vec3.directionFromRotation(Mth.clamp(d.aim(), -20, 20), d.yHeadRot);
        double reach = DragonConfig.get(DragonConfig.WAVE_RANGE) * (0.5 + 0.5 * d.bulk()), far = reach * step / 11.0, wide = (2.4 + far * 0.10) * (0.5 + 0.5 * d.bulk());
        Vec3 at = d.centre().add(Vec3.directionFromRotation(0, d.getYRot()).scale(2.2 * k)).add(along.scale(far)), side = new Vec3(-along.z, 0, along.x).normalize(), up = side.cross(along).normalize();
        for (int i = 0; i < 16; i++) {
            double a = r.nextDouble() * Math.PI * 2, q = wide * Math.sqrt(r.nextDouble());
            Vec3 o = at.add(side.scale(Math.cos(a) * q)).add(up.scale(Math.sin(a) * q * 0.8));
            level.addParticle(i % 4 == 0 ? DragonContent.SPARK.get() : DragonContent.SMOKE.get(), true, o.x, o.y, o.z, along.x * 0.22, along.y * 0.22 + 0.01, along.z * 0.22);
        }
    }

    /** El aire que levantan las alas cerca del suelo. */
    static void gust(DragonSombrio d) {
        if (d.bulk() < 0.3 || d.clearance(6) >= 6) return;
        RandomSource r = d.getRandom();
        BlockPos.MutableBlockPos at = d.blockPosition().mutable();
        for (int i = 0; i < 7 && d.level().getBlockState(at).isAir(); i++) at.move(0, -1, 0);
        BlockState floor = d.level().getBlockState(at);
        if (floor.isAir()) return;
        for (int i = 0; i < 14; i++) {
            double a = r.nextDouble() * Math.PI * 2, far = 1.5 + r.nextDouble() * 3.5 * d.bulk();
            double x = d.getX() + Math.cos(a) * far, z = d.getZ() + Math.sin(a) * far, y = at.getY() + 1.1;
            if (floor.getFluidState().isEmpty()) d.level().addParticle(new BlockParticleOption(ParticleTypes.BLOCK, floor), x, y, z, Math.cos(a) * 2, 0.4, Math.sin(a) * 2);
            else d.level().addParticle(ParticleTypes.SPLASH, x, y, z, Math.cos(a), 0.3, Math.sin(a));
        }
        for (int i = 0; i < 4; i++) d.level().addParticle(ParticleTypes.POOF, d.getX() + spread(r, 3), at.getY() + 1.2, d.getZ() + spread(r, 3), spread(r, 0.12), 0.01, spread(r, 0.12));
    }
}
