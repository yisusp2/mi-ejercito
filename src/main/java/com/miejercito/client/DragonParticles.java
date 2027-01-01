package com.miejercito.client;

import com.miejercito.MiEjercito;
import com.miejercito.criatura.dragon.DragonContent;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterParticleProvidersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Las tres particulas del dragon: niebla de veneno, humo de sombra y pavesa violeta. */
@Mod.EventBusSubscriber(modid = MiEjercito.ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class DragonParticles {
    private DragonParticles() {}

    @SubscribeEvent
    public static void providers(RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(DragonContent.VENOM.get(), sprites -> (type, level, x, y, z, vx, vy, vz) -> {
            Puff p = new Puff(level, x, y, z, vx, vy, vz, sprites, 20, 12, 0.30F, 1.25F, 0.62F, 0.94F, -0.0012F);
            float t = p.random();
            p.setColor(0.36F + 0.26F * t, 0.78F + 0.20F * t, 0.14F + 0.10F * t);
            return p;
        });
        event.registerSpriteSet(DragonContent.SMOKE.get(), sprites -> (type, level, x, y, z, vx, vy, vz) -> {
            Puff p = new Puff(level, x, y, z, vx, vy, vz, sprites, 26, 18, 0.35F, 1.05F, 0.55F, 0.90F, 0.0022F);
            float t = p.random();
            p.setColor(0.07F + 0.06F * t, 0.07F + 0.05F * t, 0.13F + 0.10F * t);
            return p;
        });
        event.registerSpriteSet(DragonContent.SPARK.get(), sprites -> (type, level, x, y, z, vx, vy, vz) -> new Spark(level, x, y, z, vx, vy, vz, sprites));
    }

    /** Una nube que crece mientras se deshace. */
    private static final class Puff extends TextureSheetParticle {
        private final float from, to, most, turn;

        Puff(ClientLevel level, double x, double y, double z, double vx, double vy, double vz, SpriteSet sprites, int life, int more, float from, float to, float alpha, float friction, float rise) {
            super(level, x, y, z, 0, 0, 0);
            this.from = from * (0.8F + random.nextFloat() * 0.4F);
            this.to = to * (0.75F + random.nextFloat() * 0.5F);
            this.most = alpha;
            this.friction = friction;
            xd = vx;
            yd = vy;
            zd = vz;
            gravity = -rise * 25;
            lifetime = life + random.nextInt(more);
            hasPhysics = true;
            setSize(0.3F, 0.3F);
            roll = oRoll = random.nextFloat() * Mth.TWO_PI;
            turn = (random.nextFloat() - 0.5F) * 0.07F;
            quadSize = this.from;
            pickSprite(sprites);
            setAlpha(0);
        }

        float random() { return random.nextFloat(); }

        @Override
        public void tick() {
            super.tick();
            float t = age / (float) lifetime;
            oRoll = roll;
            roll += turn;
            quadSize = Mth.lerp(1 - (1 - t) * (1 - t), from, to);
            setAlpha(most * (t < 0.15F ? t / 0.15F : 1 - (t - 0.15F) / 0.85F));
        }

        /** Pegada a la camara se desvanece: volando, no tapa la vista al jinete. */
        @Override
        public void render(com.mojang.blaze3d.vertex.VertexConsumer buffer, net.minecraft.client.Camera camera, float partial) {
            double near = camera.getPosition().distanceTo(new net.minecraft.world.phys.Vec3(x, y, z));
            if (near < 2.5) return;
            float whole = alpha;
            alpha *= (float) Mth.clamp((near - 2.5) / 4, 0, 1);
            super.render(buffer, camera, partial);
            alpha = whole;
        }

        @Override
        public ParticleRenderType getRenderType() { return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT; }
    }

    private static final class Spark extends TextureSheetParticle {
        Spark(ClientLevel level, double x, double y, double z, double vx, double vy, double vz, SpriteSet sprites) {
            super(level, x, y, z, 0, 0, 0);
            friction = 0.93F;
            xd = vx;
            yd = vy;
            zd = vz;
            gravity = -0.01F;
            lifetime = 16 + random.nextInt(18);
            quadSize = 0.05F + random.nextFloat() * 0.06F;
            float t = random.nextFloat();
            setColor(0.62F + 0.25F * t, 0.25F + 0.3F * t, 1);
            hasPhysics = false;
            pickSprite(sprites);
        }

        @Override
        public void tick() {
            super.tick();
            setAlpha(1 - age / (float) lifetime);
        }

        @Override
        protected int getLightColor(float partial) { return 0xF000F0; }

        @Override
        public ParticleRenderType getRenderType() { return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT; }
    }
}
