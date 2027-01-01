package com.miejercito.client;

import com.miejercito.CitizenEntity;
import com.miejercito.SocialTest;
import com.miejercito.reino.Mood;
import com.miejercito.reino.Race;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.List;

/** Fotos y voces de verdad: las razas en fila, sus gestos, una charla que se oye y la ventana de conversacion. Solo para las pruebas del repositorio. */
final class SocietyTour {
    private SocietyTour() {}

    private static final Logger LOG = LogUtils.getLogger();
    private static final BlockPos AT = new BlockPos(8, 200, 8);
    private static final List<CitizenEntity> ROW = new ArrayList<>();
    private static final CitizenEntity.Job[] JOBS = {CitizenEntity.Job.FARMER, CitizenEntity.Job.CARTOGRAPHER, CitizenEntity.Job.LIBRARIAN, CitizenEntity.Job.MASON, CitizenEntity.Job.CLERIC, CitizenEntity.Job.FLETCHER};

    private static void clear() {
        ROW.forEach(CitizenEntity::discard);
        ROW.clear();
    }

    private static CitizenEntity put(ServerLevel l, double x, int z, Race race, boolean female, int age, int tails, long looks, float yaw) {
        CitizenEntity c = SocialTest.citizen(l, AT.offset((int) Math.floor(x), 0, z), race, female, age, tails, JOBS[(int) Math.floorMod(looks, 6L)], "citizen", looks);
        c.setNoAi(true);
        c.setPos(AT.getX() + x + 0.5, AT.getY(), AT.getZ() + z + 0.5);
        face(c, yaw);
        ROW.add(c);
        return c;
    }

    private static void face(CitizenEntity c, float yaw) {
        c.moveTo(c.getX(), c.getY(), c.getZ(), yaw, 0);
        c.setYBodyRot(yaw);
        c.setYHeadRot(yaw);
    }

    /** Seis en fila: de frente y de espaldas, tranquilos y con animo. */
    private static void row(String name, Race[] races, int[] tails, int seed, Mood[] moods) {
        PhotoTour.step(70, l -> {
            clear();
            for (int i = 0; i < 6; i++) put(l, i * 1.7 - 3.75, 0, races[i % races.length], i % 2 == 0, 25, tails == null ? 0 : tails[i], seed + i, 180);
            PhotoTour.camera(l, AT.getX() + 0.5, AT.getY() + 1.9, AT.getZ() - 4.3, new Vec3(AT.getX() + 0.5, AT.getY() + 1.05, AT.getZ() + 0.5));
        }, name + " a frente");
        PhotoTour.step(50, l -> ROW.forEach(c -> face(c, 20)), name + " b espalda");
        PhotoTour.step(60, l -> {
            for (int i = 0; i < 6; i++) SocialTest.mood(ROW.get(i), moods[i % moods.length], 100000);
        }, name + " c animo espalda");
        PhotoTour.step(50, l -> ROW.forEach(c -> face(c, 160)), name + " d animo frente");
    }

    static void plan() {
        PhotoTour.step(60, l -> {
            var commands = l.getServer().getCommands();
            for (String c : new String[] {"gamerule doDaylightCycle false", "gamerule doWeatherCycle false", "gamerule doMobSpawning false", "weather clear", "difficulty peaceful"}) {
                commands.performPrefixedCommand(l.getServer().createCommandSourceStack(), c);
            }
            l.setDayTime(l.getDayTime() / 24000 * 24000 + 24000 + 5000);
            SocialTest.stage(l);
            PhotoTour.camera(l, AT.getX(), AT.getY() + 3, AT.getZ() - 7, Vec3.atCenterOf(AT));
        }, null);
        Mood[] all = {Mood.HAPPY, Mood.ANGRY, Mood.AFRAID, Mood.SAD, Mood.SURPRISED, Mood.PROUD};
        row("1 angeles", new Race[] {Race.ANGEL}, null, 300, all);
        row("2 demonios", new Race[] {Race.DEMON}, null, 320, all);
        row("3 kitsune", new Race[] {Race.KITSUNE}, new int[] {1, 2, 3, 5, 7, 8}, 340, all);
        row("4 bestias", new Race[] {Race.CAT, Race.DOG, Race.WOLF}, null, 360, all);
        row("5 elfos y enanos", new Race[] {Race.ELF, Race.DWARF, Race.HUMAN}, null, 380, all);

        // Una charla que se oye: la grabacion de esta prueba se comprueba despues con un reconocedor de voz
        PhotoTour.step(60, l -> {
            clear();
            CitizenEntity a = put(l, 0, 0, Race.ANGEL, true, 30, 0, 305, 90), b = put(l, 2, 0, Race.DEMON, false, 32, 0, 325, -90);
            face(a, -90);
            face(b, 90);
            SocialTest.bond(a, b, 60);
            PhotoTour.camera(l, AT.getX() + 1.5, AT.getY() + 1.8, AT.getZ() - 2.6, new Vec3(AT.getX() + 1.5, AT.getY() + 1.5, AT.getZ() + 0.5));
        }, null);
        PhotoTour.step(70, l -> SocialTest.talk(ROW.get(0), ROW.get(1), "gran_guerra"), "6 a charla");
        PhotoTour.step(90, null, "6 b charla");
        PhotoTour.step(420, null, null);
        PhotoTour.step(420, l -> SocialTest.talk(ROW.get(1), ROW.get(0), "anecdota"), null);
        PhotoTour.step(300, null, null);

        // La ventana, con un jugador de verdad
        PhotoTour.step(70, l -> {
            clear();
            CitizenEntity k = put(l, 0, 0, Race.KITSUNE, true, 24, 4, 343, 180);
            SocialTest.bond(k, PhotoTour.player(l), 45);
            PhotoTour.camera(l, AT.getX() + 0.5, AT.getY() + 1.7, AT.getZ() - 2.5, new Vec3(AT.getX() + 0.5, AT.getY() + 1.4, AT.getZ() + 0.5));
            PhotoTour.windows = true;
            SocialTest.open(PhotoTour.player(l), k);
        }, "7 a ventana");
        PhotoTour.step(120, l -> choose(0), "7 b ventana contesta");
        PhotoTour.step(140, l -> choose(1), "7 c ventana sigue");
        PhotoTour.step(40, l -> Minecraft.getInstance().execute(() -> {
            if (Minecraft.getInstance().screen instanceof TalkScreen t) t.acting();
        }), "7 d acciones");
        PhotoTour.step(30, l -> {
            // Se cierra a media frase: la voz tiene que cortarse
            Minecraft.getInstance().execute(() -> {
                if (Minecraft.getInstance().screen instanceof TalkScreen t) com.miejercito.Net.toServer(new com.miejercito.Net.Say(t.entity(), "Cuéntame tu historia"));
            });
        }, null);
        PhotoTour.step(20, l -> {
            LOG.info("FOTOS voces sonando antes de cerrar: {}", NpcVoices.playing());
            PhotoTour.windows = false;
        }, null);
        PhotoTour.step(10, l -> LOG.info("FOTOS voces sonando despues de cerrar: {}", NpcVoices.playing()), null);

        // Familia de dos razas, con los ninios, y gente de todas las edades hablando a la vez
        PhotoTour.step(70, l -> {
            clear();
            put(l, -2, 0, Race.ANGEL, true, 32, 0, 300, 180);
            put(l, 0, 1, Race.DEMON, false, 33, 0, 321, 180);
            put(l, -1, -1, Race.DEMON, true, 7, 0, 322, 180);
            put(l, 2, 0, Race.KITSUNE, false, 30, 3, 347, 180);
            put(l, 3, -1, Race.KITSUNE, true, 8, 2, 348, 180);
            put(l, 5, 0, Race.DWARF, false, 60, 0, 381, 180);
            for (CitizenEntity c : ROW) SocialTest.mood(c, Mood.HAPPY, 100000);
            PhotoTour.camera(l, AT.getX() + 1.5, AT.getY() + 2, AT.getZ() - 5, new Vec3(AT.getX() + 1.5, AT.getY() + 0.9, AT.getZ() + 0.5));
        }, "8 a familias");
        PhotoTour.step(200, l -> {
            SocialTest.talk(ROW.get(2), ROW.get(4), "juego");
            SocialTest.talk(ROW.get(1), ROW.get(3), "tiempo_sol");
        }, "8 b dos charlas");
        PhotoTour.step(5, l -> LOG.info("FOTOS voces: {} frases, {} s de voz, {} cortadas, {} calladas por no pisarse; {} vecinos en movimiento", NpcVoices.spoken, Math.round(NpcVoices.seconds), NpcVoices.cut,
                NpcVoices.skipped, Motions.size()), null);
    }

    private static void choose(int i) {
        Minecraft.getInstance().execute(() -> {
            if (Minecraft.getInstance().screen instanceof TalkScreen t) com.miejercito.Net.toServer(new com.miejercito.Net.Choose(t.entity(), i));
        });
    }
}
