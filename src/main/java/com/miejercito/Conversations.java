package com.miejercito;

import com.miejercito.reino.*;
import com.mojang.logging.LogUtils;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** Hablar e interactuar con los NPC desde su propia ventana. */
@Mod.EventBusSubscriber(modid = MiEjercito.ID)
public final class Conversations {
    private Conversations() {}

    private static final class Session {
        final Mob npc;
        final List<AiClient.Message> history = new ArrayList<>();
        boolean waiting;

        Session(Mob npc) { this.npc = npc; }
    }

    private static final Map<UUID, Session> SESSIONS = new ConcurrentHashMap<>();
    /** Cuando se volvio a ganar afinidad con cada gesto, para no repetirlo sin fin. */
    private static final Map<String, Long> COOLDOWNS = new HashMap<>();
    private static final Random RANDOM = new Random();

    /** Agachado y con la mano vacia sirve con cualquier NPC, tambien soldados y aldeanos. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onInteract(PlayerInteractEvent.EntityInteract event) {
        Entity target = event.getTarget();
        if (event.getHand() != InteractionHand.MAIN_HAND || !event.getEntity().isShiftKeyDown()
                || !event.getEntity().getMainHandItem().isEmpty()
                || !(target instanceof Identified || target instanceof AbstractVillager)) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
        if (event.getEntity() instanceof ServerPlayer player) open(player, (Mob) target);
    }

    static void open(ServerPlayer player, Mob npc) {
        Person person = person(player, npc);
        if (person == null || npc instanceof SoldierEntity s && s.isRaider()) return;
        SESSIONS.put(player.getUUID(), new Session(npc));
        refresh(player, npc, person);
        speak(player, npc, person, Persona.of(person).trait().greeting);
    }

    private static Person person(ServerPlayer player, Entity npc) {
        return Census.get(player.server).find(People.idOf(npc));
    }

    private static int affinity(ServerPlayer player, Person person) {
        return person.bonds.getOrDefault(player.getUUID(), 0);
    }

    /** Envia a la ventana los datos y los botones que corresponden a este NPC. */
    private static void refresh(ServerPlayer player, Mob npc, Person person) {
        List<TalkAction> actions = new ArrayList<>(List.of(TalkAction.CHAT, TalkAction.STORY, TalkAction.FAMILY,
                TalkAction.WORK, TalkAction.COMPLIMENT, TalkAction.JOKE, TalkAction.GIFT));
        if (npc instanceof CitizenEntity c) {
            if (!c.isBaby() && c.getJob() != CitizenEntity.Job.NONE) actions.add(TalkAction.TRADE);
            if (c.isSubjectOf(player)) {
                actions.add(c.isFollowing() ? TalkAction.STAY : TalkAction.FOLLOW);
                actions.add(TalkAction.HOME);
                if (!c.isBaby() && c.getJob() != CitizenEntity.Job.NONE) actions.add(TalkAction.JOB);
            }
        } else if (npc instanceof SoldierEntity s && s.isOwnedBy(player)) {
            actions.addAll(List.of(TalkAction.FOLLOW, TalkAction.STAY, TalkAction.GUARD, TalkAction.REST,
                    TalkAction.INVENTORY, TalkAction.CHEER, TalkAction.REPORT));
        }
        NationData nations = NationData.get(player.server);
        boolean ruler = nations.ruledBy(person.id) != null;
        NationData.Nation nation = ruler ? nations.ruledBy(person.id) : nations.lordedBy(person.id);
        if (nation != null) {
            actions.addAll(List.of(TalkAction.NATION, TalkAction.PRESENT, TalkAction.PACT));
            // Las alianzas y las guerras solo las decide la casa real
            if (ruler) {
                Kingdom k = Realm.get(player.server).of(player.getUUID());
                boolean war = k != null && k.relation(nation.id).stance == Kingdom.Stance.WAR;
                if (war) actions.add(TalkAction.PEACE);
                else actions.addAll(List.of(TalkAction.ALLY, TalkAction.WAR));
            }
        }
        long age = person.age(Census.today(player.server));
        Net.send(player, new Net.Open(npc.getId(), person.fullName(),
                race(person) + " · " + job(npc) + ", " + age + " años · " + Persona.of(person).trait().label,
                affinity(player, person), actions.stream().mapToInt(Enum::ordinal).toArray()));
    }

    /** La sesion del jugador, si sigue hablando con ese NPC y esta cerca. */
    private static Session session(ServerPlayer player, int entity) {
        Session session = SESSIONS.get(player.getUUID());
        if (session == null || session.npc.getId() != entity || !session.npc.isAlive()
                || session.npc.level() != player.level() || session.npc.distanceToSqr(player) > 100.0D) return null;
        return session;
    }

    static void close(ServerPlayer player, int entity) {
        Session session = SESSIONS.get(player.getUUID());
        if (session != null && session.npc.getId() == entity) SESSIONS.remove(player.getUUID());
    }

    static void say(ServerPlayer player, int entity, String text) {
        Session session = session(player, entity);
        if (session == null || text.isBlank()) return;
        Person person = person(player, session.npc);
        if (person == null) return;
        Net.send(player, new Net.Line(entity, "Tú", text, affinity(player, person)));
        answer(player, session, person, text);
    }

    private static void answer(ServerPlayer player, Session session, Person person, String text) {
        Census census = Census.get(player.server);
        String job = job(session.npc);
        Properties config = AiClient.config();
        if (!AiClient.enabled(config)) {
            speak(player, session.npc, person, Dialogue.reply(person, census, job, text));
            return;
        }
        if (session.waiting) {
            note(player, session.npc, person, person.name + " todavía está pensando...");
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
                        note(player, session.npc, person, "(La IA no responde; mira logs/latest.log)");
                        speak(player, session.npc, person, Dialogue.reply(person, census, job, text));
                    } else {
                        session.history.add(new AiClient.Message("assistant", answer));
                        speak(player, session.npc, person, answer.strip());
                    }
                }));
    }

    static void act(ServerPlayer player, int entity, int ordinal) {
        Session session = session(player, entity);
        if (session == null || ordinal < 0 || ordinal >= TalkAction.values().length) return;
        Mob npc = session.npc;
        Person person = person(player, npc);
        if (person == null) return;
        Persona persona = Persona.of(person);
        SoldierEntity soldier = npc instanceof SoldierEntity s && s.isOwnedBy(player) ? s : null;
        CitizenEntity citizen = npc instanceof CitizenEntity c && c.isSubjectOf(player) ? c : null;
        TalkAction action = TalkAction.values()[ordinal];
        switch (action) {
            case CHAT -> ask(player, session, person, "¿Qué tal estás?");
            case STORY -> ask(player, session, person, "Cuéntame tu historia");
            case FAMILY -> ask(player, session, person, "¿Cómo está tu familia?");
            case WORK -> ask(player, session, person, "¿Qué tal tu trabajo?");
            case COMPLIMENT -> {
                int gain = persona.trait() == Persona.Trait.GRUMPY ? 1 : persona.trait() == Persona.Trait.SHY ? 5 : 3;
                boolean fresh = bond(player, person, npc, "halago", gain);
                speak(player, npc, person, !fresh ? "Ya basta, que me lo voy a creer."
                        : persona.trait() == Persona.Trait.GRUMPY ? "Hum. Algo querrás." : "¡Gracias! Qué amable.");
            }
            case JOKE -> {
                boolean laughs = RANDOM.nextInt(10) < (persona.trait() == Persona.Trait.GRUMPY ? 3 : 7);
                boolean fresh = bond(player, person, npc, "chiste", laughs ? 4 : -2);
                speak(player, npc, person, !fresh ? "Ese ya me lo has contado."
                        : laughs ? "¡Ja, ja! Muy bueno." : "...No le veo la gracia.");
            }
            case GIFT -> gift(player, person, npc, persona);
            case TRADE -> {
                if (npc instanceof CitizenEntity trader && trader.canTrade()) {
                    Kingdom k = Realm.get(player.server).of(player.getUUID());
                    Kingdom.Relation r = k == null || trader.getRealmId() == null ? null
                            : k.relations.get(trader.getRealmId());
                    if (r != null && r.stance == Kingdom.Stance.WAR) {
                        speak(player, npc, person, "No comercio con el enemigo.");
                    } else {
                        SESSIONS.remove(player.getUUID());
                        // Con pacto o alianza se consiguen precios de amigo
                        boolean pact = r != null && r.stance != Kingdom.Stance.PEACE;
                        trader.trade(player, pact ? Math.max(40, affinity(player, person)) : affinity(player, person));
                    }
                }
            }
            case NATION -> diplomacy(player, npc, person, null);
            case PRESENT -> diplomacy(player, npc, person, "regalo");
            case PACT -> diplomacy(player, npc, person, "comercio");
            case ALLY -> diplomacy(player, npc, person, "alianza");
            case WAR -> diplomacy(player, npc, person, "guerra");
            case PEACE -> diplomacy(player, npc, person, "paz");
            case FOLLOW -> {
                if (soldier != null) soldier.follow();
                else if (citizen != null) citizen.follow(player);
                else return;
                speak(player, npc, person, "Voy contigo.");
            }
            case STAY -> {
                if (soldier != null) soldier.stay();
                else if (citizen != null) citizen.follow(null);
                else return;
                speak(player, npc, person, "Aquí me quedo.");
            }
            case HOME -> {
                if (citizen == null) return;
                citizen.follow(null);
                citizen.restrictTo(citizen.blockPosition(), 16);
                speak(player, npc, person, "Este será mi sitio.");
            }
            case JOB -> {
                if (citizen == null || citizen.isBaby() || citizen.getJob() == CitizenEntity.Job.NONE) return;
                citizen.quitJob();
                speak(player, npc, person, "Dejo mi mesa. Buscaré otra cosa.");
            }
            case GUARD -> {
                if (soldier == null) return;
                soldier.guard(soldier.blockPosition());
                speak(player, npc, person, "Nadie pasará por aquí.");
            }
            case REST -> {
                if (soldier == null) return;
                soldier.free(soldier.blockPosition());
                speak(player, npc, person, "A sus órdenes... y a descansar.");
            }
            case INVENTORY -> {
                if (soldier == null) return;
                SESSIONS.remove(player.getUUID());
                soldier.openInventory(player);
                return;
            }
            case CHEER -> {
                if (soldier == null) return;
                if (affinity(player, person) < 10) {
                    speak(player, npc, person, "Con respeto: aún casi no te conozco.");
                } else if (ready(player, person, npc, "arenga")) {
                    soldier.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 1200, 0));
                    speak(player, npc, person, "¡Por el reino!");
                } else {
                    speak(player, npc, person, "Ya estoy con la sangre caliente.");
                }
            }
            case REPORT -> {
                if (soldier == null) return;
                speak(player, npc, person, "Salud " + (int) soldier.getHealth() + "/" + (int) soldier.getMaxHealth()
                        + ", bajas " + soldier.getKills() + ", escuadrón: " + soldier.getSquad().key + ".");
            }
        }
        if (SESSIONS.get(player.getUUID()) == session) refresh(player, npc, person);
    }

    private static void ask(ServerPlayer player, Session session, Person person, String question) {
        Net.send(player, new Net.Line(session.npc.getId(), "Tú", question, affinity(player, person)));
        answer(player, session, person, question);
    }

    /** Trato con el rey, la reina o un cacique de un reino del mundo. */
    private static void diplomacy(ServerPlayer player, Mob npc, Person person, String action) {
        NationData nations = NationData.get(player.server);
        NationData.Nation ruled = nations.ruledBy(person.id);
        NationData.Nation nation = ruled != null ? ruled : nations.lordedBy(person.id);
        if (nation == null) return;
        if (action == null) {
            speak(player, npc, person, "Esto es " + nation.name + ", bajo la casa " + nation.house + ". Gobierna "
                    + (nation.rulerName.isEmpty() ? "la corona" : nation.rulerName) + " y conocerás "
                    + nation.cities.size() + " de nuestras ciudades.");
            return;
        }
        if (ruled == null && (action.equals("alianza") || action.equals("guerra") || action.equals("paz"))) return;
        Kingdom k = Realm.get(player.server).of(player.getUUID());
        if (k == null) {
            note(player, npc, person, "(Funda tu reino con la corona para tratar con otros)");
            return;
        }
        Diplomacy.act(player, k, nation, action);
        Kingdom.Relation r = k.relation(nation.id);
        speak(player, npc, person, "Entre nosotros: " + Diplomacy.stance(r.stance) + ", relación " + r.score + ".");
    }

    /** Se regala una unidad de lo que se lleve en la mano secundaria. */
    private static void gift(ServerPlayer player, Person person, Mob npc, Persona persona) {
        ItemStack stack = player.getOffhandItem();
        if (stack.isEmpty()) {
            note(player, npc, person, "(Pon el regalo en la mano secundaria, tecla F)");
            return;
        }
        boolean favourite = stack.is(ModContent.BREAD.get()) && persona.likes().contains("pan")
                || stack.is(ModContent.CHEESE.get()) && persona.likes().contains("tartas")
                || stack.is(ModContent.FISH.get()) && persona.likes().contains("pescar")
                || stack.is(ModContent.HIDES.get()) && persona.likes().contains("caballos")
                || stack.is(ModContent.WOOD.get()) && persona.likes().contains("madera");
        boolean precious = stack.is(MiEjercito.COIN.get()) || stack.is(ModContent.ELIXIR.get());
        int gain = favourite ? 12 : precious ? 8 : stack.isEdible() ? 5 : 2;
        String what = stack.getHoverName().getString();
        boolean fresh = bond(player, person, npc, "regalo", gain);
        if (!fresh) {
            speak(player, npc, person, "Hoy ya me has regalado algo. Guárdalo.");
            return;
        }
        if (!player.getAbilities().instabuild) stack.shrink(1);
        speak(player, npc, person, favourite ? "¡" + what + "! ¿Cómo sabías que me encanta?"
                : precious ? "¡Esto vale una fortuna! Gracias." : "Gracias por el detalle: " + what + ".");
    }

    private static boolean ready(ServerPlayer player, Person person, Mob npc, String gesture) {
        long now = npc.level().getGameTime();
        String key = player.getUUID() + ":" + person.id + ":" + gesture;
        if (now - COOLDOWNS.getOrDefault(key, -10000L) < 1200) return false;
        COOLDOWNS.put(key, now);
        return true;
    }

    private static boolean bond(ServerPlayer player, Person person, Mob npc, String gesture, int gain) {
        if (!ready(player, person, npc, gesture)) return false;
        person.bonds.put(player.getUUID(), Math.max(-100, Math.min(100, affinity(player, person) + gain)));
        Census.get(player.server).setDirty();
        ((ServerLevel) npc.level()).sendParticles(gain > 0 ? ParticleTypes.HEART : ParticleTypes.ANGRY_VILLAGER,
                npc.getX(), npc.getEyeY() + 0.6D, npc.getZ(), 1, 0.1D, 0.1D, 0.1D, 0.0D);
        return true;
    }

    private static String race(Person person) {
        return person.genome.race().label(person.genome.female());
    }

    private static String job(Mob npc) {
        if (npc instanceof SoldierEntity s) return "soldado de " + (s.getSquad() == Squad.NONE ? "reserva" : s.getSquad().key);
        if (npc instanceof CitizenEntity c) {
            return c.isBaby() ? "niñez" : c.getJob().label.toLowerCase();
        }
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
                .append(" de ").append(age).append(" años, ").append(job).append(". Tu raza: ").append(race(p)).append(". ");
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
        s.append("Tu confianza con quien te habla es ").append(affinity(player, p)).append(" sobre 100. ");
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
        if (!npc.isAlive() || npc.level() != player.level() || npc.distanceToSqr(player) > 100.0D) {
            SESSIONS.remove(player.getUUID());
        } else if (npc.getTarget() == null) {
            npc.getNavigation().stop();
            npc.getLookControl().setLookAt(player, 30.0F, 30.0F);
        }
    }

    private static void speak(ServerPlayer player, Mob npc, Person who, String text) {
        Net.send(player, new Net.Line(npc.getId(), who.name, text, affinity(player, who)));
        Net.send(player, new Net.Bubble(npc.getId(), text.length() > 90 ? text.substring(0, 87) + "..." : text, 0));
    }

    private static void note(ServerPlayer player, Mob npc, Person who, String text) {
        Net.send(player, new Net.Line(npc.getId(), "", text, affinity(player, who)));
    }
}
