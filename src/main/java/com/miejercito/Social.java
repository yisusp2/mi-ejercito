package com.miejercito;

import com.miejercito.reino.Census;
import com.miejercito.reino.People;
import com.miejercito.reino.Persona;
import com.miejercito.reino.Person;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

import java.util.Random;
import java.util.UUID;

/** Lo que pasa cuando dos NPC se paran a charlar. */
final class Social {
    private Social() {}

    private static final Random RANDOM = new Random();
    static void meet(LivingEntity first, LivingEntity second) {
        if (!(first.level() instanceof ServerLevel level)) return;
        Census census = Census.get(level.getServer());
        UUID firstId = People.idOf(first), secondId = People.idOf(second);
        Person a = census.find(firstId), b = census.find(secondId);
        if (a == null || b == null) return;
        Persona pa = Persona.of(a), pb = Persona.of(b);
        boolean family = census.closeKin(a, b) || b.id.equals(a.spouse);
        int change = Persona.compatibility(pa.trait(), pb.trait()) + RANDOM.nextInt(7) - 3 + (family ? 2 : 0);
        int before = a.bonds.getOrDefault(b.id, 0);
        int after = Math.max(-100, Math.min(100, before + change));
        a.bonds.put(b.id, after);
        b.bonds.put(a.id, after);
        long today = Census.today(level.getServer());
        if (before < 40 && after >= 40) remember(a, b, today, "se hizo amigo de");
        if (before > -40 && after <= -40) remember(a, b, today, "se enemistó con");
        census.setDirty();

        level.sendParticles(change >= 0 ? ParticleTypes.HEART : ParticleTypes.ANGRY_VILLAGER,
                first.getX(), first.getEyeY() + 0.6D, first.getZ(), 1, 0.1D, 0.1D, 0.1D, 0.0D);
        String[] lines = lines(a, b, pa, pb, change >= 0, family);
        for (ServerPlayer player : level.players()) {
            if (player.distanceToSqr(first) > 256.0D) continue;
            Net.send(player, new Net.Bubble(first.getId(), lines[0], 0));
            Net.send(player, new Net.Bubble(second.getId(), lines[1], 45));
        }
    }

    private static void remember(Person a, Person b, long today, String what) {
        a.history.add("Día " + today + ": " + what + " " + b.fullName() + ".");
        b.history.add("Día " + today + ": " + what + " " + a.fullName() + ".");
    }

    private static String[] lines(Person a, Person b, Persona pa, Persona pb, boolean good, boolean family) {
        if (!good) {
            String[][] quarrels = {
                    {"Otra vez tú, " + b.name + ".", "El sentimiento es mutuo."},
                    {"Ayer me dejaste todo el trabajo.", "Exagerando, como siempre."},
                    {"No me mires así.", "Miro donde quiero."}};
            return quarrels[RANDOM.nextInt(quarrels.length)];
        }
        String[][] talks = {
                {"¿Te he contado que me crié en " + pa.village() + "?", "Unas tres veces. Cuéntalo otra vez."},
                {"Algún día quiero " + pa.dream() + ".", "Pues yo, " + pb.dream() + "."},
                {pa.trait().remark, pb.trait().remark},
                {"No hay nada como " + pa.likes() + ".", "Yo prefiero " + pb.likes() + "."},
                {"Anoche soñé con " + pa.fear() + ".", "Tranquilo, para eso estamos."},
                family ? new String[]{"Madre siempre decía que te cuidara.", "Y no has parado de recordármelo."}
                        : new String[]{"Me alegra tenerte cerca, " + b.name + ".", "Y a mí, " + a.name + "."}};
        return talks[RANDOM.nextInt(talks.length)];
    }
}
