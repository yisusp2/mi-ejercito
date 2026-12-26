package com.miejercito;

import com.miejercito.reino.*;
import com.mojang.logging.LogUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraftforge.event.ServerChatEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** Agachado y con la mano vacia, clic sobre un NPC: lo que escribas en el chat se lo dices a el. */
@Mod.EventBusSubscriber(modid = MiEjercito.ID)
public final class Conversations {
    private Conversations() {}

    private static final class Session {
        final Mob npc;
        final List<AiClient.Message> history = new ArrayList<>();
        long lastTick;
        boolean waiting;

        Session(Mob npc) {
            this.npc = npc;
            this.lastTick = npc.level().getGameTime();
        }
    }

    private static final Map<UUID, Session> SESSIONS = new ConcurrentHashMap<>();

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onInteract(PlayerInteractEvent.EntityInteract event) {
        Entity target = event.getTarget();
        if (event.getHand() != InteractionHand.MAIN_HAND || !event.getEntity().isShiftKeyDown()
                || !event.getEntity().getMainHandItem().isEmpty()
                || !(target instanceof Identified || target instanceof AbstractVillager)) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        Person person = Census.get(player.server).find(People.idOf(target));
        if (person == null) return;
        SESSIONS.put(player.getUUID(), new Session((Mob) target));
        boolean ai = AiClient.enabled(AiClient.config());
        info(player, "Hablas con " + person.fullName() + ". Escribe en el chat; di \"adiós\" para terminar."
                + (ai ? "" : " (Diálogo básico: activa la IA en config/miejercito-ia.properties)"));
        speak(player, person, Persona.of(person).trait().greeting);
    }

    @SubscribeEvent
    public static void onChat(ServerChatEvent event) {
        ServerPlayer player = event.getPlayer();
        if (!SESSIONS.containsKey(player.getUUID())) return;
        event.setCanceled(true);
        String text = event.getRawText();
        player.server.execute(() -> talk(player, text));
    }

    private static void talk(ServerPlayer player, String text) {
        Session session = SESSIONS.get(player.getUUID());
        if (session == null) return;
        Census census = Census.get(player.server);
        Person person = census.find(People.idOf(session.npc));
        if (person == null || !session.npc.isAlive()) {
            SESSIONS.remove(player.getUUID());
            return;
        }
        player.sendSystemMessage(Component.literal("Tú: " + text).withStyle(ChatFormatting.AQUA));
        session.lastTick = session.npc.level().getGameTime();
        if (Dialogue.normalize(text).matches(".*\\b(adios|hasta luego|chao)\\b.*")) {
            speak(player, person, "¡Hasta pronto!");
            SESSIONS.remove(player.getUUID());
            return;
        }
        String job = job(session.npc);
        Properties config = AiClient.config();
        if (!AiClient.enabled(config)) {
            speak(player, person, Dialogue.reply(person, census, job, text));
            return;
        }
        if (session.waiting) {
            info(player, person.name + " todavía está pensando...");
            return;
        }
        session.waiting = true;
        session.history.add(new AiClient.Message("user", text));
        while (session.history.size() > 12) session.history.remove(0);
        // Los turnos deben empezar por el jugador
        while (!session.history.get(0).role().equals("user")) session.history.remove(0);
        MinecraftServer server = player.server;
        AiClient.ask(config, prompt(player, person, census, job), List.copyOf(session.history))
                .whenComplete((answer, error) -> server.execute(() -> {
                    session.waiting = false;
                    if (error != null) {
                        LogUtils.getLogger().warn("Error de la IA", error);
                        session.history.remove(session.history.size() - 1);
                        info(player, "La IA no responde (mira logs/latest.log). Respuesta básica:");
                        speak(player, person, Dialogue.reply(person, census, job, text));
                    } else {
                        session.history.add(new AiClient.Message("assistant", answer));
                        speak(player, person, answer.strip());
                    }
                }));
    }

    private static String job(Mob npc) {
        if (npc instanceof SoldierEntity s) {
            return "soldado, rango " + s.getRank().name().toLowerCase() + ", escuadrón de " + s.getSquad().key;
        }
        if (npc instanceof CitizenEntity c) return c.isBaby() ? "un niño" : c.getJob().label.toLowerCase();
        return "aldeano";
    }

    /** La ficha del personaje y las normas que sigue la IA. */
    private static String prompt(ServerPlayer player, Person p, Census census, String job) {
        Persona persona = Persona.of(p);
        long age = p.age(Census.today(player.server));
        Kingdom kingdom = Realm.get(player.server).byId(p.realm);
        Person spouse = census.find(p.spouse);
        StringBuilder s = new StringBuilder("Interpretas a un personaje de un mundo medieval de Minecraft. ")
                .append("Te llamas ").append(p.fullName()).append(", ").append(p.genome.female() ? "mujer" : "hombre")
                .append(" de ").append(age).append(" años, ").append(job).append(". ");
        persona.story().forEach(line -> s.append(line).append(' '));
        s.append("Tu secreto (solo lo cuentas si hay confianza): ").append(persona.secret()).append(". ");
        if (spouse != null) s.append("Tu pareja es ").append(spouse.fullName()).append(". ");
        census.siblings(p).stream().limit(4).forEach(o -> s.append("Hermano o hermana: ").append(o.fullName()).append(". "));
        census.children(p).stream().limit(4).forEach(o -> s.append("Hijo o hija: ").append(o.fullName()).append(". "));
        p.history.stream().skip(Math.max(0, p.history.size() - 6)).forEach(h -> s.append(h).append(' '));
        if (kingdom != null) {
            s.append("Vives en ").append(kingdom.name).append(" (felicidad ").append(kingdom.happiness)
                    .append("/100, impuestos ").append(kingdom.taxes).append("%). Quien te habla ")
                    .append(kingdom.monarch.equals(player.getUUID()) ? "es tu monarca. " : "es un extranjero. ");
        }
        s.append("Responde en el idioma del jugador, en primera persona, con tu carácter y en 3 frases como mucho. ")
                .append("Puedes hablar de cualquier tema desde tu punto de vista. ")
                .append("Mantén un tono apto para todos los públicos: nada sexual ni violencia gráfica. ")
                .append("Si la persona parece estar en peligro real o habla de hacerse daño, deja el personaje ")
                .append("y anímala con cariño a buscar ayuda de alguien de confianza o de emergencias (112).");
        if (!p.adult(Census.today(player.server))) {
            s.append(" Eres un niño: habla como tal y nunca trates temas de adultos ni románticos.");
        }
        return s.toString();
    }

    /** Mientras habla, el NPC se queda quieto mirando al jugador. */
    @SubscribeEvent
    public static void onTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) return;
        Session session = SESSIONS.get(player.getUUID());
        if (session == null) return;
        Mob npc = session.npc;
        boolean idle = npc.level().getGameTime() - session.lastTick > 2400;
        if (!npc.isAlive() || npc.level() != player.level() || npc.distanceToSqr(player) > 100.0D || idle) {
            SESSIONS.remove(player.getUUID());
            info(player, "La conversación ha terminado.");
        } else if (npc.getTarget() == null) {
            npc.getNavigation().stop();
            npc.getLookControl().setLookAt(player, 30.0F, 30.0F);
        }
    }

    private static void speak(ServerPlayer player, Person who, String text) {
        player.sendSystemMessage(Component.literal("<" + who.name + "> " + text).withStyle(ChatFormatting.YELLOW));
    }

    private static void info(ServerPlayer player, String text) {
        player.sendSystemMessage(Component.literal(text).withStyle(ChatFormatting.DARK_GRAY));
    }
}
