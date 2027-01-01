package com.miejercito;

import com.miejercito.charla.Chat;
import com.miejercito.charla.Tie;
import com.miejercito.charla.Words;
import com.miejercito.reino.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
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
        final Chat chat;

        Session(Mob npc, Chat chat) {
            this.npc = npc;
            this.chat = chat;
        }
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

    /** Si esta hablando con algun jugador. */
    static boolean occupied(Entity npc) {
        for (Session s : SESSIONS.values()) if (s.npc == npc) return true;
        return false;
    }

    static void open(ServerPlayer player, Mob npc) {
        Person person = person(player, npc);
        if (person == null || npc instanceof SoldierEntity s && s.isRaider()) return;
        // Deja lo que estuviera hablando con el vecino
        Talks.stop(npc);
        leave(player);
        Session session = new Session(npc, new Chat(TalkLibrary.get(), RANDOM));
        SESSIONS.put(player.getUUID(), session);
        refresh(player, npc, person);
        long today = Census.today(player.server);
        Chat.Reply reply = session.chat.open(moment(player, npc, person));
        answer(player, session, person, reply);
        person.mind.forget("visto", player.getUUID());
        person.mind.remember("visto", "", player.getUUID(), today);
        Census.get(player.server).setDirty();
    }

    private static Person person(ServerPlayer player, Entity npc) {
        return Census.get(player.server).find(People.idOf(npc));
    }

    private static int affinity(ServerPlayer player, Person person) {
        return person.bonds.getOrDefault(player.getUUID(), 0);
    }

    private static Chat.Moment moment(ServerPlayer player, Mob npc, Person person) {
        long today = Census.today(player.server);
        ServerLevel level = (ServerLevel) npc.level();
        Set<String> scene = Profiles.scene(level, npc, person);
        Map<String, String> data = new HashMap<>();
        // La noticia mas fresca que sepa y que no le haya contado ya
        Chronicle.News news = null;
        for (Chronicle.News n : Chronicle.get(player.server).all()) {
            boolean own = person.id.equals(n.first()) || person.id.equals(n.second());
            if (today - n.day() <= 12 && person.mind.knows(n.id()) && !own && person.mind.recall("conto" + n.id(), player.getUUID()) == null) news = n;
        }
        if (news != null) Profiles.news(news, today, scene, data, "hay_noticia");
        Mind.Memory plan = person.mind.recall("plan", player.getUUID()), food = person.mind.recall("comida", player.getUUID());
        boolean commands = npc instanceof SoldierEntity s && s.isOwnedBy(player);
        Tie tie = Profiles.tie(person, player, commands, today), back = new Tie(tie.affinity(), "", Set.of());
        if (plan != null) data.put("plan", Words.turned(plan.text(), tie.affinity() < 25 && commands));
        if (food != null) data.put("comida", food.text());
        if (npc instanceof SoldierEntity s) {
            data.put("vida", Words.number((long) s.getHealth(), false) + " de " + Words.number((long) s.getMaxHealth(), false));
            data.put("bajas", s.getKills() == 0 ? "ninguna" : Words.number(s.getKills(), false));
            data.put("escuadron", s.getSquad() == Squad.NONE ? "la reserva" : s.getSquad().key);
        }
        return new Chat.Moment(Profiles.of(player.server, person, npc), Profiles.of(player), tie, back, scene, data, news != null && news.female(), person.mind.words(), Profiles.AROUND);
    }

    /** Envia a la ventana los datos y los botones que corresponden a este NPC. */
    private static void refresh(ServerPlayer player, Mob npc, Person person) {
        List<TalkAction> actions = new ArrayList<>(List.of(TalkAction.CHAT, TalkAction.STORY, TalkAction.FAMILY,
                TalkAction.WORK, TalkAction.COMPLIMENT, TalkAction.JOKE, TalkAction.GIFT));
        if (npc instanceof CitizenEntity c) {
            if (!c.isBaby() && c.getJob() != CitizenEntity.Job.NONE) actions.add(TalkAction.TRADE);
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
                boolean war = Embassy.get(player.server).stance(player.getUUID(), nation.id) == Embassy.Stance.WAR;
                if (war) actions.add(TalkAction.PEACE);
                else actions.addAll(List.of(TalkAction.ALLY, TalkAction.WAR));
            }
        }
        long age = person.age(Census.today(player.server));
        Mood mood = person.mind.mood(npc.level().getGameTime());
        Net.send(player, new Net.Open(npc.getId(), person.fullName(),
                race(person) + " · " + job(npc) + ", " + age + " años · " + Persona.of(person).trait().label + (mood == Mood.CALM ? "" : " · " + mood.label(person.genome.female())),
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
        if (session != null && session.npc.getId() == entity) leave(player);
    }

    /** Acaba la conversacion y corta lo que estuviera diciendo. */
    private static void leave(ServerPlayer player) {
        Session session = SESSIONS.remove(player.getUUID());
        if (session != null && !occupied(session.npc)) Talks.hush(session.npc);
    }

    static void say(ServerPlayer player, int entity, String text) {
        Session session = session(player, entity);
        if (session == null || text.isBlank()) return;
        Person person = person(player, session.npc);
        if (person == null) return;
        mine(player, session, person, text);
        answer(player, session, person, session.chat.hear(moment(player, session.npc, person), text));
    }

    /** El jugador elige una de las frases que se le ofrecen. */
    static void choose(ServerPlayer player, int entity, int index) {
        Session session = session(player, entity);
        if (session == null || session.chat.label(index).isEmpty()) return;
        Person person = person(player, session.npc);
        if (person == null) return;
        mine(player, session, person, session.chat.label(index));
        answer(player, session, person, session.chat.pick(moment(player, session.npc, person), index));
    }

    private static void mine(ServerPlayer player, Session session, Person person, String text) {
        Net.send(player, new Net.Line(session.npc.getId(), "Tú", text, affinity(player, person)));
    }

    /** Lo que contesta el vecino: se oye, cambia la relacion y deja recuerdo. */
    private static void answer(ServerPlayer player, Session session, Person person, Chat.Reply reply) {
        UUID id = player.getUUID();
        long today = Census.today(player.server), now = session.npc.level().getGameTime();
        if (reply.affinity() != 0) {
            // Hablar acerca, pero no se hace un amigo intimo en una tarde
            int gain = reply.affinity() > 0 && !ready(player, person, session.npc, "charla" + RANDOM.nextInt(3)) ? 0 : reply.affinity();
            person.bonds.put(id, Math.max(-100, Math.min(100, affinity(player, person) + gain)));
        }
        if (!reply.keep().isEmpty()) keep(player, person, reply.keep(), today);
        switch (reply.mood()) {
            case ANGRY, SAD, HAPPY, LOVING, SHY -> {
                if (reply.mood() != person.mind.mood(now)) person.mind.feel(reply.mood(), now, reply.mood() == Mood.ANGRY ? 2400 : 600);
            }
            default -> {}
        }
        // Si acaba de contarle una noticia, no se la repite otro dia
        for (Chronicle.News n : Chronicle.get(player.server).all()) {
            if (person.mind.knows(n.id()) && !n.a().isEmpty() && reply.text().contains(n.a()) && person.mind.recall("conto" + n.id(), id) == null) person.mind.remember("conto" + n.id(), "", id, today);
        }
        Census.get(player.server).setDirty();
        speak(player, session, person, reply);
        if (SESSIONS.get(id) == session) refresh(player, session.npc, person);
    }

    private static void keep(ServerPlayer player, Person person, String keep, long today) {
        int colon = keep.indexOf(':');
        String kind = keep.substring(0, colon), text = keep.substring(colon + 1);
        UUID id = player.getUUID();
        switch (kind) {
            case "genero" -> Chronicle.get(player.server).woman(id, text.equals("f"));
            case "plan_hecho" -> person.mind.forget("plan", id);
            case "plan_sigue" -> {
                // Volvera a preguntar otro dia
                Mind.Memory plan = person.mind.recall("plan", id);
                person.mind.forget("plan", id);
                if (plan != null) person.mind.remember("plan", plan.text(), id, today);
            }
            case "pareja" -> {
                person.mind.forget("pareja", id);
                person.mind.remember("pareja", text, id, today);
                if (text.equals("si")) person.history.add("Día " + today + ": le abrió el corazón a " + player.getGameProfile().getName() + ".");
            }
            default -> {
                person.mind.forget(kind, id);
                person.mind.remember(kind, text, id, today);
            }
        }
    }

    static void act(ServerPlayer player, int entity, int ordinal) {
        Session session = session(player, entity);
        if (session == null || ordinal < 0 || ordinal >= TalkAction.values().length) return;
        Mob npc = session.npc;
        Person person = person(player, npc);
        if (person == null) return;
        Persona persona = Persona.of(person);
        SoldierEntity soldier = npc instanceof SoldierEntity s && s.isOwnedBy(player) ? s : null;
        TalkAction action = TalkAction.values()[ordinal];
        switch (action) {
            case CHAT -> about(player, session, person, "¿Qué tal?", "que_tal");
            case STORY -> about(player, session, person, "Cuéntame tu historia.", "historia");
            case FAMILY -> about(player, session, person, "¿Cómo está tu familia?", "familia");
            case WORK -> about(player, session, person, "¿Qué tal tu trabajo?", "trabajo");
            case COMPLIMENT -> {
                int gain = persona.trait() == Persona.Trait.GRUMPY ? 1 : persona.trait() == Persona.Trait.SHY ? 5 : 3;
                boolean fresh = bond(player, person, npc, "halago", gain);
                line(player, session, person, fresh ? "<halago.responde>" : "<accion.halago.repetido>", fresh ? persona.trait() == Persona.Trait.SHY ? "cohibido" : "feliz" : "");
            }
            case JOKE -> {
                boolean laughs = RANDOM.nextInt(10) < (persona.trait() == Persona.Trait.GRUMPY ? 3 : 7);
                boolean fresh = bond(player, person, npc, "chiste", laughs ? 4 : -2);
                line(player, session, person, !fresh ? "<accion.chiste.repetido>" : laughs ? "<accion.chiste.rie>" : "<accion.chiste.no>", fresh && laughs ? "broma" : "");
            }
            case GIFT -> gift(player, session, person, npc, persona);
            case TRADE -> {
                if (npc instanceof CitizenEntity trader && trader.canTrade()) {
                    Embassy.Stance stance = Embassy.get(player.server).stance(player.getUUID(), trader.getRealmId());
                    if (stance == Embassy.Stance.WAR) {
                        line(player, session, person, "<accion.comercio.enemigo>", "enfadado");
                    } else {
                        SESSIONS.remove(player.getUUID());
                        // Con pacto o alianza se consiguen precios de amigo
                        boolean pact = stance != Embassy.Stance.PEACE;
                        trader.trade(player, pact ? Math.max(40, affinity(player, person)) : affinity(player, person));
                    }
                }
            }
            case NATION -> diplomacy(player, session, person, null);
            case PRESENT -> diplomacy(player, session, person, "regalo");
            case PACT -> diplomacy(player, session, person, "comercio");
            case ALLY -> diplomacy(player, session, person, "alianza");
            case WAR -> diplomacy(player, session, person, "guerra");
            case PEACE -> diplomacy(player, session, person, "paz");
            case FOLLOW -> {
                if (soldier == null) return;
                soldier.follow();
                line(player, session, person, "<orden.sigue>", "orden");
            }
            case STAY -> {
                if (soldier == null) return;
                soldier.stay();
                line(player, session, person, "<orden.quieto>", "orden");
            }
            case GUARD -> {
                if (soldier == null) return;
                soldier.guard(soldier.blockPosition());
                line(player, session, person, "<orden.vigila>", "orden");
            }
            case REST -> {
                if (soldier == null) return;
                soldier.free(soldier.blockPosition());
                line(player, session, person, "<orden.descansa>", "feliz");
            }
            case INVENTORY -> {
                if (soldier == null) return;
                leave(player);
                soldier.openInventory(player);
                return;
            }
            case CHEER -> {
                if (soldier == null) return;
                if (affinity(player, person) < 10) {
                    line(player, session, person, "<orden.arenga.frio>", "");
                } else if (ready(player, person, npc, "arenga")) {
                    soldier.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 1200, 0));
                    line(player, session, person, "<orden.arenga>", "orden");
                } else {
                    line(player, session, person, "<orden.arenga.ya>", "orden");
                }
            }
            case REPORT -> {
                if (soldier == null) return;
                line(player, session, person, "<orden.informe>", "orden");
            }
        }
        if (SESSIONS.get(player.getUUID()) == session) refresh(player, npc, person);
    }

    private static void about(ServerPlayer player, Session session, Person person, String question, String intent) {
        mine(player, session, person, question);
        answer(player, session, person, session.chat.about(moment(player, session.npc, person), intent));
    }

    private static void line(ServerPlayer player, Session session, Person person, String text, String tone) {
        speak(player, session, person, session.chat.line(moment(player, session.npc, person), text, tone));
    }

    /** Trato con el rey, la reina o un cacique de un reino del mundo. */
    private static void diplomacy(ServerPlayer player, Session session, Person person, String action) {
        NationData nations = NationData.get(player.server);
        NationData.Nation ruled = nations.ruledBy(person.id);
        NationData.Nation nation = ruled != null ? ruled : nations.lordedBy(person.id);
        if (nation == null) return;
        if (action == null) {
            line(player, session, person, "Esto es " + nation.name + ", bajo la casa " + nation.house + ". Gobierna "
                    + (nation.rulerName.isEmpty() ? "la corona" : nation.rulerName) + " y conocerás "
                    + Words.number(nation.cities.size(), true) + " de nuestras ciudades.", "formal");
            return;
        }
        if (ruled == null && (action.equals("alianza") || action.equals("guerra") || action.equals("paz"))) return;
        Diplomacy.act(player, nation, action);
        Embassy.Relation r = Embassy.get(player.server).of(player.getUUID()).relation(nation.id);
        line(player, session, person, "Entre nosotros: " + Diplomacy.stance(r.stance) + ". Confianza: " + Words.number(r.score, false) + " sobre cien.", "formal");
    }

    /** Se regala una unidad de lo que se lleve en la mano secundaria. */
    private static void gift(ServerPlayer player, Session session, Person person, Mob npc, Persona persona) {
        ItemStack stack = player.getOffhandItem();
        if (stack.isEmpty()) {
            note(player, npc, person, "(Pon el regalo en la mano secundaria, tecla F)");
            return;
        }
        boolean favourite = stack.is(Items.BREAD) && persona.likes().contains("pan")
                || (stack.is(Items.CAKE) || stack.is(Items.PUMPKIN_PIE)) && persona.likes().contains("tartas")
                || (stack.is(Items.COD) || stack.is(Items.SALMON)) && persona.likes().contains("pescar")
                || (stack.is(Items.SADDLE) || stack.is(Items.LEATHER)) && persona.likes().contains("caballos")
                || stack.is(net.minecraft.tags.ItemTags.LOGS) && persona.likes().contains("madera");
        boolean precious = stack.is(Items.EMERALD) || stack.is(Items.DIAMOND) || stack.is(Items.GOLD_INGOT);
        int gain = favourite ? 12 : precious ? 8 : stack.isEdible() ? 5 : 2;
        boolean fresh = bond(player, person, npc, "regalo", gain);
        if (!fresh) {
            line(player, session, person, "<accion.regalo.repetido>", "");
            return;
        }
        if (!player.getAbilities().instabuild) stack.shrink(1);
        person.mind.feel(Mood.HAPPY, npc.level().getGameTime(), favourite ? 12000 : 3000);
        person.mind.forget("ofensa", player.getUUID());
        line(player, session, person, favourite ? "<accion.regalo.favorito>" : precious ? "<accion.regalo.valioso>" : stack.isEdible() ? "<accion.regalo.comida>" : "<accion.regalo.normal>", "feliz");
    }

    private static boolean ready(ServerPlayer player, Person person, Mob npc, String gesture) {
        long now = npc.level().getGameTime();
        String key = player.getUUID() + ":" + person.id + ":" + gesture;
        if (now - COOLDOWNS.getOrDefault(key, -10000L) < 1200) return false;
        if (COOLDOWNS.size() > 2000) COOLDOWNS.values().removeIf(t -> now - t >= 1200);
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
        int tails = person.genome.traits().tails();
        return person.genome.race().label(person.genome.female())
                + (person.genome.race() == Race.KITSUNE ? tails == 1 ? " de una cola" : " de " + Words.number(tails, true) + " colas" : "");
    }

    private static String job(Mob npc) {
        if (npc instanceof SoldierEntity s) return "soldado de " + (s.getSquad() == Squad.NONE ? "reserva" : s.getSquad().key);
        if (npc instanceof CitizenEntity c) {
            return c.isBaby() ? "niñez" : c.getJob().label(c.genome().female()).toLowerCase();
        }
        return "aldeano";
    }

    /** Mientras habla, el NPC se queda quieto mirando al jugador. */
    @SubscribeEvent
    public static void onTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) return;
        Session session = SESSIONS.get(player.getUUID());
        if (session == null) return;
        Mob npc = session.npc;
        if (!npc.isAlive() || npc.level() != player.level() || npc.distanceToSqr(player) > 100.0D) {
            leave(player);
        } else if (npc.getTarget() == null) {
            npc.getNavigation().stop();
            npc.getLookControl().setLookAt(player, 30.0F, 30.0F);
        }
    }

    @SubscribeEvent
    public static void gone(net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) leave(player);
    }

    @SubscribeEvent
    public static void stopped(ServerStoppedEvent event) {
        SESSIONS.clear();
        COOLDOWNS.clear();
    }

    private static void speak(ServerPlayer player, Session session, Person who, Chat.Reply reply) {
        Mob npc = session.npc;
        if (reply.text().isEmpty()) return;
        Net.send(player, new Net.Line(npc.getId(), who.name, reply.text(), affinity(player, who)));
        Net.send(player, new Net.Options(npc.getId(), session.chat.options.stream().map(Chat.Option::label).toArray(String[]::new)));
        Talks.utter(npc, player, reply.text(), reply.mood(), reply.tone(), Voices.of(who, Census.today(player.server)), player);
    }

    private static void note(ServerPlayer player, Mob npc, Person who, String text) {
        Net.send(player, new Net.Line(npc.getId(), "", text, affinity(player, who)));
    }

    /** Aviso en voz alta de quien no esta en ninguna conversacion: se oye con su voz. */
    static void shout(LivingEntity npc, Person who, String text, Mood mood) {
        if (npc.level() instanceof ServerLevel level && !Talks.busy(npc) && !occupied(npc)) {
            Talks.utter(npc, null, text, mood, mood.tone, Voices.of(who, Census.today(level.getServer())), null);
        }
    }

    /** Solo para las pruebas: la conversacion abierta de ese jugador. */
    static Chat chat(UUID player) {
        Session s = SESSIONS.get(player);
        return s == null ? null : s.chat;
    }
}
