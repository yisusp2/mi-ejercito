package com.miejercito.client;

import com.miejercito.criatura.dragon.*;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;

import java.util.function.Consumer;

/** Fotos del Dragon Sombrio: retratos por edades, gestos, el huevo, el nido y un vuelo con jinete de verdad. Solo para las pruebas del repositorio. */
final class DragonTour {
    private DragonTour() {}

    private static final Logger LOG = LogUtils.getLogger();
    private static final BlockPos AT = new BlockPos(8, 224, 8);
    private static DragonSombrio d;
    private static BlockPos nest;
    private static Vec3 from = Vec3.ZERO;

    private static DragonSombrio put(ServerLevel l, Vec3 at, float yaw, Stage stage, float growth, boolean ai) {
        DragonSombrio x = DragonContent.DRAGON.get().create(l);
        x.setAge(stage, growth);
        x.moveTo(at.x, at.y, at.z, yaw, 0);
        x.finalizeSpawn(l, l.getCurrentDifficultyAt(x.blockPosition()), MobSpawnType.COMMAND, null, null);
        x.setYBodyRot(yaw);
        x.setYHeadRot(yaw);
        x.setNoAi(!ai);
        l.addFreshEntity(x);
        return x;
    }

    /** Camara alrededor: angulo respecto a su frente, distancia, altura de la camara y a donde mira. */
    private static void around(ServerLevel l, double angle, double far, double up, double aim, double ahead) {
        double a = Math.toRadians(d.getYRot() + angle);
        Vec3 c = d.position().add(Vec3.directionFromRotation(0, d.getYRot()).scale(ahead));
        PhotoTour.camera(l, c.x - Math.sin(a) * far, c.y + up, c.z + Math.cos(a) * far, c.add(0, aim, 0));
    }

    private static void shot(int wait, String photo, double angle, double far, double up, double aim, double ahead, DragonAct act) {
        PhotoTour.step(wait, l -> {
            around(l, angle, far, up, aim, ahead);
            if (act != null) d.play(act);
        }, photo);
    }

    private static void mood(ServerLevel l, String mood) { d.pose(DragonSombrio.Mood.valueOf(mood)); }

    static void plan() {
        PhotoTour.step(20, l -> {
            var run = l.getServer().createCommandSourceStack();
            for (String s : new String[] {"gamerule doDaylightCycle false", "gamerule doWeatherCycle false", "gamerule doMobSpawning false", "difficulty normal"}) l.getServer().getCommands().performPrefixedCommand(run, s);
            l.setDayTime(4000);
            for (BlockPos p : BlockPos.betweenClosed(AT.offset(-26, -1, -26), AT.offset(26, -1, 26))) l.setBlock(p, ((p.getX() + p.getZ() & 7) == 0 ? Blocks.POLISHED_ANDESITE : Blocks.SMOOTH_STONE).defaultBlockState(), 2);
            PhotoTour.camera(l, AT.getX(), AT.getY() + 6, AT.getZ() + 20, Vec3.atCenterOf(AT));
        }, null);
        PhotoTour.step(160, l -> d = put(l, Vec3.atBottomCenterOf(AT), 0, Stage.ADULT, 1, false), null);
        shot(40, "10 de lado", 90, 15, 4, 3, 0, null);
        shot(20, "11 tres cuartos", 42, 13, 5, 3.6, 1, null);
        shot(20, "12 de frente", 8, 15, 4.5, 4, 0, null);
        shot(20, "13 desde atras", 150, 15, 7, 2.5, -1, null);
        shot(20, "14 cabeza", 50, 5, 6.4, 5.8, 6, null);
        shot(20, "15 cabeza de lado", 90, 4.6, 5.9, 5.7, 6, null);
        String[][] calm = {{"SLEEPING", "20 dormido"}, {"BROODING", "21 protege el huevo"}, {"LYING", "22 echado"}, {"GUARDING", "23 vigila"}, {"OBSERVING", "24 observa"}};
        for (String[] c : calm) {
            PhotoTour.step(4, l -> mood(l, c[0]), null);
            shot(40, c[1], 48, 13, 6, 1.8, 0, null);
        }
        PhotoTour.step(4, l -> mood(l, "RESTING"), null);
        Object[][] acts = {{DragonAct.ROAR, 34, "25 rugido"}, {DragonAct.THREAT, 28, "26 amenaza"}, {DragonAct.BITE, 6, "27 muerde a"}, {DragonAct.BITE, 9, "28 muerde b"}, {DragonAct.CLAW, 9, "29 zarpazo"}, {DragonAct.TAIL, 15, "30 coletazo"}, {DragonAct.WAVE, 20, "31 oscuridad"}, {DragonAct.VEIL, 18, "32 manto"},
                {DragonAct.EAT, 16, "33 come"}, {DragonAct.MOUNT, 15, "34 se agacha"}};
        for (Object[] a : acts) {
            shot((int) a[1], (String) a[2], 52, 15, 5, 3, 1, (DragonAct) a[0]);
            shot(45, null, 52, 15, 5, 3, 1, null);
        }
        PhotoTour.step(50, l -> {
            around(l, 68, 19, 5, 2.5, 7);
            d.use(Power.BREATH);
        }, "35 aliento");
        PhotoTour.step(60, l -> d.play(DragonAct.NONE), null);
        // Los cuatro tamanios juntos
        PhotoTour.step(70, l -> {
            d.discard();
            put(l, Vec3.atBottomCenterOf(AT.offset(-9, 0, 2)), 0, Stage.HATCHLING, 0.4F, false);
            put(l, Vec3.atBottomCenterOf(AT.offset(-6, 0, 0)), 0, Stage.YOUNG, 0.5F, false);
            put(l, Vec3.atBottomCenterOf(AT.offset(-1, 0, -2)), 0, Stage.SUBADULT, 0.5F, false);
            d = put(l, Vec3.atBottomCenterOf(AT.offset(6, 0, -4)), 0, Stage.ADULT, 1, false);
            PhotoTour.camera(l, AT.getX() - 5, AT.getY() + 3.5, AT.getZ() + 17, Vec3.atCenterOf(AT).add(-0.5, 1.6, 0));
        }, "40 las cuatro edades");
        for (Stage s : new Stage[] {Stage.HATCHLING, Stage.YOUNG, Stage.SUBADULT}) {
            float k = s == Stage.HATCHLING ? 1 : s == Stage.YOUNG ? 2.2F : 4.4F;
            PhotoTour.step(50, l -> {
                l.getEntities(DragonContent.DRAGON.get(), e -> true).forEach(DragonSombrio::discard);
                d = put(l, Vec3.atBottomCenterOf(AT), 0, s, 0.3F, false);
                around(l, 48, 2.6 * k, 1.2 * k, 0.5 * k, 0);
            }, "4" + (s.ordinal() + 1) + " " + s.file);
        }
        PhotoTour.step(26, l -> {
            d.discard();
            d = put(l, Vec3.atBottomCenterOf(AT), 0, Stage.HATCHLING, 0.3F, false);
            around(l, 48, 2.6, 1.2, 0.5, 0);
        }, null);
        shot(12, "44 cria juega", 48, 2.6, 1.2, 0.5, 0, DragonAct.PLAY);
        // El huevo
        PhotoTour.step(50, l -> {
            d.discard();
            l.setBlock(AT, DragonContent.EGG.get().defaultBlockState(), 3);
            PhotoTour.camera(l, AT.getX() + 2.2, AT.getY() + 1.5, AT.getZ() + 2.2, Vec3.atCenterOf(AT));
        }, "45 huevo");
        PhotoTour.step(50, l -> l.setBlock(AT, l.getBlockState(AT).setValue(ShadowEggBlock.CRACKS, 3), 3), "46 huevo agrietado");
        PhotoTour.step(105, l -> { if (l.getBlockEntity(AT) instanceof ShadowEgg e) e.setProgress(2); }, "47 se abre");
        PhotoTour.step(50, null, "48 nace");
        // Vuelo quieto, para ver las alas
        PhotoTour.step(30, l -> {
            l.getEntities(DragonContent.DRAGON.get(), e -> true).forEach(DragonSombrio::discard);
            d = put(l, Vec3.atBottomCenterOf(AT.offset(0, 8, 0)), 0, Stage.ADULT, 1, false);
            d.hover();
        }, null);
        shot(20, "49 suspendido", 30, 20, 5, 2, 0, null);
        // Un nido de verdad
        PhotoTour.step(60, l -> {
            d.discard();
            nest = l.findNearestMapStructure(TagKey.create(Registries.STRUCTURE, new ResourceLocation("miejercito", "nidos")), BlockPos.ZERO, 100, false);
            LOG.info("FOTOS nido {}", nest);
            if (nest == null) return;
            var start = l.getChunk(nest.getX() >> 4, nest.getZ() >> 4, net.minecraft.world.level.chunk.ChunkStatus.STRUCTURE_STARTS).getStartForStructure(l.registryAccess().registryOrThrow(Registries.STRUCTURE).get(new ResourceLocation("miejercito", "nido_sombrio")));
            if (start != null) nest = start.getBoundingBox().getCenter();
            PhotoTour.camera(l, nest.getX() + 24, 100, nest.getZ() + 24, new Vec3(nest.getX(), 70, nest.getZ()));
        }, null);
        PhotoTour.step(500, null, null);
        PhotoTour.step(420, l -> {
            if (nest == null) return;
            var all = l.getEntitiesOfClass(DragonSombrio.class, new AABB(nest).inflate(90, 300, 90));
            LOG.info("FOTOS dragones en el nido {}", all.size());
            if (all.isEmpty()) return;
            d = all.get(0);
            nest = d.home();
            LOG.info("FOTOS sitio {} {}", nest, d.isFemale());
            PhotoTour.camera(l, nest.getX() + 22, nest.getY() + 13, nest.getZ() + 20, Vec3.atCenterOf(nest));
        }, null);
        PhotoTour.step(60, null, "50 nido");
        PhotoTour.step(30, l -> PhotoTour.camera(l, nest.getX() - 24, nest.getY() + 9, nest.getZ() + 10, Vec3.atCenterOf(nest)), "51 nido b");
        PhotoTour.step(30, l -> PhotoTour.camera(l, nest.getX() + 4, nest.getY() + 34, nest.getZ() + 6, Vec3.atCenterOf(nest)), "52 nido desde arriba");
        PhotoTour.step(60, l -> {
            l.setDayTime(18000);
            PhotoTour.camera(l, nest.getX() + 17, nest.getY() + 7, nest.getZ() + 15, Vec3.atCenterOf(nest).add(0, 1, 0));
        }, "53 nido de noche");
        // Suelto, contra un grupo de zombis
        PhotoTour.step(40, l -> {
            l.setDayTime(5000);
            for (int i = 0; i < 4; i++) {
                int x = nest.getX() + 18 + i * 2, z = nest.getZ() + 8 - i * 3;
                var z1 = EntityType.ZOMBIE.create(l);
                z1.moveTo(x + 0.5, l.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z + 0.5, 0, 0);
                z1.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_HELMET));
                z1.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(200);
                z1.setHealth(200);
                l.addFreshEntity(z1);
            }
            d.setTarget(l.getNearestEntity(net.minecraft.world.entity.monster.Zombie.class, net.minecraft.world.entity.ai.targeting.TargetingConditions.forCombat().ignoreLineOfSight(), d, d.getX(), d.getY(), d.getZ(), d.getBoundingBox().inflate(50)));
        }, null);
        for (int i = 0; i < 8; i++) {
            int n = i;
            PhotoTour.step(38, l -> {
                Vec3 t = d.getTarget() != null ? d.getTarget().position() : d.position();
                Vec3 side = t.subtract(d.position()).cross(new Vec3(0, 1, 0)).normalize().scale(17);
                if (side.lengthSqr() < 1) side = new Vec3(17, 0, 0);
                Vec3 c = d.position().add(t).scale(0.5);
                PhotoTour.camera(l, c.x + side.x, Math.max(c.y, nest.getY()) + 8, c.z + side.z, d.position().add(0, 2.5, 0));
                LOG.info("FOTOS pelea {}: animo {}, gesto {}, volando {}, vida {}", n, d.getMood(), d.getAct(), d.isFlying(), (int) d.getHealth());
            }, String.format("6%d pelea", i));
        }
        ride();
        PhotoTour.step(75, l -> {
            l.getEntities(DragonContent.DRAGON.get(), e -> true).forEach(DragonSombrio::discard);
            d = put(l, Vec3.atBottomCenterOf(AT), 0, Stage.ADULT, 1, false);
            around(l, 60, 15, 7, 1.5, 0);
        }, null);
        PhotoTour.step(50, l -> d.hurt(l.damageSources().genericKill(), 1e6F), "90 muriendo");
        PhotoTour.step(45, null, "91 muerto");
    }

    private static void client(Consumer<Minecraft> what) { Minecraft.getInstance().execute(() -> what.accept(Minecraft.getInstance())); }

    private static void look(float yaw, float pitch) {
        client(mc -> {
            mc.player.setYRot(yaw);
            mc.player.setXRot(pitch);
        });
    }

    private static void state(String what) {
        LOG.info("FOTOS vuelo {}: montado {}, volando {}, sitio {}, recorrido {}, animacion {}, gesto {}, vida {}", what, PhotoTour.player((ServerLevel) d.level()).getVehicle() == d, d.isFlying(), d.blockPosition().toShortString(), (int) d.position().distanceTo(from), gait(), d.getAct(), (int) d.getHealth());
        from = d.position();
    }

    private static String gait() {
        var e = Minecraft.getInstance().level.getEntity(d.getId());
        return e instanceof DragonSombrio c ? c.animation.gait() + String.format(" %.2f b/t", c.animation.pace()) : "?";
    }

    /** Un jugador de verdad: sube, despega, acelera, vira, echa veneno, pica, frena y aterriza, con las teclas. */
    private static void ride() {
        PhotoTour.step(70, l -> {
            l.getEntities(DragonContent.DRAGON.get(), e -> true).forEach(DragonSombrio::discard);
            l.setDayTime(4000);
            ServerPlayer p = PhotoTour.player(l);
            p.setGameMode(GameType.SURVIVAL);
            p.getInventory().clearContent();
            d = put(l, Vec3.atBottomCenterOf(AT), 0, Stage.ADULT, 1, true);
            d.setCaretaker(p.getUUID());
            d.setTrust(1000);
            p.teleportTo(l, AT.getX() + 4.5, AT.getY(), AT.getZ() + 3.5, 0, 0);
            PhotoTour.look = d.position().add(0, 2, 0);
        }, null);
        PhotoTour.step(34, l -> {
            ServerPlayer p = PhotoTour.player(l);
            d.interact(p, net.minecraft.world.InteractionHand.MAIN_HAND);
            PhotoTour.look = null;
            client(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK));
            look(35, 12);
            from = d.position();
        }, null);
        key(20, "70 montado", mc -> {}, "en tierra");
        key(26, "71 anda", mc -> mc.options.keyUp.setDown(true), "anda");
        key(24, "72 despega", mc -> mc.options.keyJump.setDown(true), "despega");
        key(50, "73 sube", mc -> {}, "sube");
        PhotoTour.step(50, l -> { client(mc -> mc.options.keyJump.setDown(false)); look(35, 4); }, "74 crucero");
        key(1, null, mc -> {}, "crucero");
        PhotoTour.step(14, l -> look(110, 4), "75 vira");
        PhotoTour.step(14, l -> look(160, 6), "76 vira b");
        key(1, null, mc -> {}, "vira");
        key(40, "77 aliento en vuelo", mc -> DragonRider.POWERS[0].setDown(true), "aliento");
        PhotoTour.step(12, l -> { state("soplando"); client(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT)); }, "77b aliento de frente");
        PhotoTour.step(30, l -> client(mc -> { DragonRider.POWERS[0].setDown(false); mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK); }), null);
        key(23, "78 oscuridad en vuelo", mc -> DragonRider.POWERS[1].setDown(true), "oscuridad");
        PhotoTour.step(50, l -> client(mc -> { DragonRider.POWERS[1].setDown(false); mc.options.keyUp.setDown(false); }), "79 planea");
        key(1, null, mc -> {}, "planea");
        PhotoTour.step(26, l -> look(160, 62), "80 picado");
        key(1, null, mc -> {}, "picado");
        PhotoTour.step(40, l -> look(160, -10), "81 remonta");
        key(1, null, mc -> {}, "remonta");
        PhotoTour.step(70, l -> { look(160, 15); client(mc -> mc.options.keyDown.setDown(true)); }, "82 suspendido con jinete");
        key(1, null, mc -> {}, "suspendido");
        PhotoTour.step(20, l -> client(mc -> { mc.options.keyDown.setDown(false); mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON); mc.options.hideGui = false; }), "83 primera persona");
        PhotoTour.step(460, l -> { look(160, 20); client(mc -> { mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK); DragonRider.DOWN.setDown(true); }); }, "84 abajo");
        key(1, null, mc -> DragonRider.DOWN.setDown(false), "abajo");
        PhotoTour.step(20, l -> LOG.info("FOTOS aterriza {}", !d.isFlying() && PhotoTour.player(l).getVehicle() == d ? "bien" : "FALLO: volando " + d.isFlying()), "85 en el suelo");
        PhotoTour.step(20, l -> {
            PhotoTour.player(l).stopRiding();
            client(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON));
        }, null);
    }

    private static void key(int wait, String photo, Consumer<Minecraft> what, String name) {
        PhotoTour.step(wait, l -> {
            client(what);
            state(name);
        }, photo);
    }
}
