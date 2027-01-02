package com.miejercito;

import com.miejercito.mundo.atlas.*;
import com.miejercito.mundo.urbe.District;
import com.miejercito.mundo.urbe.Town;
import com.miejercito.reino.Census;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.*;

/** La historia de los reinos en la partida: guarda lo que cambia, hace pasar los dias y dice a cada jugador donde esta. */
@Mod.EventBusSubscriber(modid = MiEjercito.ID)
public final class Realms {
    private Realms() {}

    private static final class Store extends SavedData {
        final Politics politics;

        Store(Politics politics) { this.politics = politics; }

        @Override
        public CompoundTag save(CompoundTag tag) {
            ListTag list = new ListTag();
            for (String line : politics.dump()) list.add(StringTag.valueOf(line));
            tag.put("Lines", list);
            return tag;
        }
    }

    private static volatile Store store;

    /** La politica de este mundo, o null si es de antes de los reinos del atlas. */
    @Nullable
    public static Politics politics(MinecraftServer server) {
        Store known = store;
        if (known != null) return known.politics;
        WorldAtlas atlas = WorldAtlas.of(server.overworld());
        if (atlas == null) return null;
        store = known = server.overworld().getDataStorage().computeIfAbsent(tag -> {
            Politics p = new Politics(atlas.atlas);
            List<String> lines = new ArrayList<>();
            for (Tag t : tag.getList("Lines", Tag.TAG_STRING)) lines.add(t.getAsString());
            p.restore(lines);
            return new Store(p);
        }, () -> new Store(new Politics(atlas.atlas)), "miejercito_politica");
        return known.politics;
    }

    /** Da a conocer un reino aunque nadie haya pisado sus ciudades. */
    static void discover(MinecraftServer server, CompoundTag origin) { NationData.get(server).discover(origin); }

    static void changed() { if (store != null) store.setDirty(); }

    /** Si dos naciones estan en guerra entre si. */
    static boolean atWar(UUID a, UUID b) {
        Store known = store;
        return known != null && known.politics.atWar(a, b);
    }

    static void forget() {
        store = null;
        LAST.clear();
        VERSIONS.clear();
        WARMING.clear();
        Fronts.forget();
        Danger.forget();
    }

    // ---------- El paso del tiempo ----------

    private record Spot(String zone, int version) {}

    private static final Map<UUID, Spot> LAST = new HashMap<>();
    private static final Map<UUID, Integer> VERSIONS = new HashMap<>();

    @SubscribeEvent
    public static void onTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD || level.getGameTime() % 20 != 7) return;
        WorldAtlas atlas = WorldAtlas.of(level);
        if (atlas == null) return;
        MinecraftServer server = level.getServer();
        Politics p = politics(server);
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (player.level() != level) continue;
            int x = player.getBlockX(), z = player.getBlockZ();
            // Levantar un continente entero cuesta: se espera a que lo haga quien genera el terreno
            if (!atlas.atlas.ready(x, z)) continue;
            Continent here = atlas.atlas.continentAt(x, z), sky = atlas.atlas.sky(x, z);
            // Los reinos de ultramar con los que se trata tambien hay que conocerlos, y eso se hace aparte
            if (!warm(atlas, p, here) || sky != null && !warm(atlas, p, sky)) continue;
            boolean fresh = p.activate(here);
            if (sky != null) fresh |= p.activate(sky);
            if (fresh) changed();
            tell(player, atlas, p, here, sky);
        }
        long today = Census.today(server);
        if (p.day < 0) p.day = today;
        if (today > p.day) {
            int before = p.news.size();
            p.newDay(today);
            changed();
            gazette(server, atlas, p, today);
        }
        Fronts.tick(level, atlas, p);
    }

    private static final Map<String, java.util.concurrent.CompletableFuture<Void>> WARMING = new HashMap<>();

    private static boolean warm(WorldAtlas atlas, Politics p, Continent c) {
        if (p.active.contains(Politics.tag(c))) return true;
        return WARMING.computeIfAbsent(Politics.tag(c), k -> java.util.concurrent.CompletableFuture.runAsync(() -> {
            for (Realm r : c.realms) atlas.atlas.realm(r.suzerain);
            p.borders(c);
        }, net.minecraft.Util.backgroundExecutor())).isDone();
    }

    /** Las noticias del dia, a quien este en ese continente. */
    private static void gazette(MinecraftServer server, WorldAtlas atlas, Politics p, long today) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (player.level().dimension() != Level.OVERWORLD || !atlas.atlas.ready(player.getBlockX(), player.getBlockZ())) continue;
            String tag = Politics.tag(atlas.atlas.continentAt(player.getBlockX(), player.getBlockZ()));
            int n = 0;
            for (Politics.News news : p.news) {
                if (news.day() != today || !news.continent().equals(tag) || n++ >= 4) continue;
                player.sendSystemMessage(Component.literal("✉ " + news.text()).withStyle(net.minecraft.ChatFormatting.GRAY));
            }
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        LAST.remove(event.getEntity().getUUID());
        VERSIONS.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onStop(net.minecraftforge.event.server.ServerStoppedEvent event) { forget(); }

    private static void tell(ServerPlayer player, WorldAtlas atlas, Politics p, Continent here, @Nullable Continent sky) {
        UUID id = player.getUUID();
        int version = RealmNet.version(atlas, p, player.server);
        if (!Objects.equals(VERSIONS.get(id), version * 31 + Politics.tag(here).hashCode())) {
            VERSIONS.put(id, version * 31 + Politics.tag(here).hashCode());
            RealmNet.send(player, RealmNet.labels(atlas, p, here, sky, version));
        }
        RealmNet.Zone zone = zone(atlas, p, player.level(), player.blockPosition());
        Spot now = new Spot(zone.key(), p.version);
        if (now.equals(LAST.get(id))) return;
        LAST.put(id, now);
        RealmNet.send(player, zone);
    }

    // ---------- Donde esta cada cosa ----------

    /** Por encima de esto, y bajo un archipielago, se esta en el cielo. */
    static boolean aloft(WorldAtlas atlas, BlockPos pos) {
        Continent sky = pos.getY() < 270 ? null : atlas.atlas.sky(pos.getX(), pos.getZ());
        return sky != null && atlas.atlas.atSky(pos.getX(), pos.getZ()) != null;
    }

    /** Todo lo que se sabe de un punto, en el orden en que se ensenia. */
    public static RealmNet.Zone zone(WorldAtlas atlas, Politics p, Level level, BlockPos pos) {
        int x = pos.getX(), z = pos.getZ();
        boolean high = aloft(atlas, pos);
        Atlas.Place at = high ? atlas.atlas.atSky(x, z) : atlas.atlas.at(x, z);
        Continent c = at.continent();
        List<String> out = new ArrayList<>();
        StringBuilder key = new StringBuilder(Politics.tag(c)).append(at.domain()).append('/').append(at.region());
        add(out, c.heaven != null ? "Cielo" : c.radius == 0 ? "Mar" : "Continente", c.name);
        Realm realm = null;
        String flag = "";
        int color = 0x8a8a8a;
        String occupier = null;
        if (at.domain() >= 0) {
            String owner = p.owner(c, at.domain());
            realm = atlas.atlas.realm(owner);
            occupier = p.occupier(c, at.domain());
        }
        Region region = at.regionOrNull();
        boolean dry = c.heaven != null || region != null && !region.env.water();
        Settlement town = high ? skyTown(c, x, z) : atlas.settlementAt(x, z);
        if (realm != null && (dry || town != null)) {
            Continent home = realm.sky ? atlas.atlas.heaven(realm.ci, realm.cj) : atlas.atlas.continent(realm.ci, realm.cj);
            Domain d = c.domains.get(at.domain());
            House house = c.houses.get(d.house), royal = home.houses.get(realm.house);
            Settlement seat = c.settlements.get(d.settlement);
            color = realm.color;
            flag = realm.name;
            add(out, "Reino", realm.name + (occupier == null ? "" : " (ocupado por " + p.name(occupier) + ")"));
            add(out, "Soberano", ruler(royal) + " (" + Peoples.NAMES[royal.race].toLowerCase() + ")");
            add(out, "Dominio", d.name(seat.name));
            add(out, "Familia noble", "Casa " + house.name + ", «" + house.motto + "»");
            add(out, "Gobernante", d.title == House.Title.CROWN ? "Corregidor en nombre de la Casa " + house.name : d.title.of(house.female) + " " + house.head + " de " + house.name);
            if (d.liege >= 0) {
                House lord = c.houses.get(c.domains.get(d.liege).house);
                add(out, "Señor", c.domains.get(d.liege).title.of(lord.female) + " " + lord.head + " de " + lord.name);
            }
            add(out, "Pueblo", Peoples.describe(realm.percent, 3));
        } else if (dry) add(out, "Reino", "Tierra sin dueño");
        int danger = danger(atlas, p, at, town, x, z);
        if (region != null) add(out, "Región", region.name + " (" + region.env.label.toLowerCase() + ")");
        if (!high && at.water() >= 0 && atlas.geography.column(x, z).shore() < 26) {
            add(out, "Aguas", c.waters.get(at.water()));
            key.append('w').append(at.water());
        }
        if (!high && pos.getY() < atlas.geography.column(x, z).ground() - 14) {
            add(out, "Cuevas", "Cuevas de " + (region == null ? "los Olvidados" : region.name.replaceFirst("^(\\S+ )+?(de|del) ", "")));
            key.append('c');
        } else if (!high && region != null && dry) {
            double coast = atlas.geography.column(x, z).coast();
            if (coast > -10 && coast < 46) {
                add(out, "Costa", "Costa de " + region.name.replaceFirst("^(\\S+ )+?(de|del) ", ""));
                key.append('k');
            }
        }
        add(out, "Bioma", biome(level, pos));
        add(out, "Peligro", danger + "/10");
        key.append('p').append(danger).append(biome(level, pos));
        String place = "", quarter = "";
        if (town != null && town.realm >= 0) {
            Town t = atlas.town(town);
            District q = t.district(x, z);
            int[] people = p.percent(c, town);
            place = town.name;
            quarter = q.name;
            add(out, "Asentamiento", town.name + ", " + town.describe().toLowerCase());
            add(out, "Distrito", q.name + " (" + q.kind.label.toLowerCase() + ")");
            if (!q.dive.isEmpty()) add(out, "Mala fama", q.dive);
            add(out, "Economía", q.wealth + "/10 (ciudad " + town.wealth + "/10)");
            add(out, "Población", String.format(Locale.GERMAN, "%,d habitantes", p.population(c, town)));
            add(out, "Comunidades", Peoples.describe(people, 4));
            if (q.community >= 0) add(out, "Barrio de", Peoples.NAMES[q.community]);
            key.append('t').append(town.index).append('q').append(q.index);
        }
        if (level instanceof ServerLevel server) Transit.zone(server, atlas, high ? null : town, x, high ? 1 << 28 : z, out, key);
        if (realm != null) {
            add(out, "Estado político", standing(p, realm.key()));
            add(out, "Estado militar", military(p, c, at.domain()));
        }
        return new RealmNet.Zone(key.toString(), color, flag, region == null ? "" : region.name, place, quarter, danger, high, out);
    }

    private static void add(List<String> out, String label, String value) {
        out.add(label);
        out.add(value);
    }

    private static String ruler(House h) { return h.title.of(h.female) + " " + h.head + " de " + h.name; }

    private static String biome(Level level, BlockPos pos) {
        return level.getBiome(pos).unwrapKey().map(k -> k.location().toLanguageKey("biome")).orElse("");
    }

    @Nullable
    private static Settlement skyTown(Continent c, int x, int z) {
        for (Settlement s : c.settlements) {
            var column = c.heaven.at(x, z);
            if (column != null && column.isle().town() >= 0 && column.isle().x() == s.x && column.isle().z() == s.z) return s;
        }
        return null;
    }

    /** El peligro de un punto hoy: el de su region, mas la guerra, menos la ley de las ciudades. */
    static int danger(WorldAtlas atlas, Politics p, Atlas.Place at, @Nullable Settlement town, int x, int z) {
        int base = at.region() < 0 ? 3 : at.continent().regions.get(at.region()).danger;
        int strife = p.strife(at.continent(), at.domain());
        base += strife == 3 ? 3 : strife == 2 ? 1 : 0;
        if (town != null) {
            double d = Math.hypot(x - town.x, z - town.z);
            if (town.sky || d < town.dense() * 1.15) base = Math.min(base, strife == 3 ? 5 : town.wealth <= 2 ? 3 : 2);
            else base -= 1;
        }
        return Math.max(1, Math.min(10, base));
    }

    static String standing(Politics p, String realm) {
        List<String> wars = new ArrayList<>(), friends = new ArrayList<>(), other = new ArrayList<>();
        for (Map.Entry<String, Politics.Bond> e : p.bonds.entrySet()) {
            String[] two = e.getKey().split("\\|");
            if (!two[0].equals(realm) && !two[1].equals(realm)) continue;
            String o = two[0].equals(realm) ? two[1] : two[0];
            switch (e.getValue().state) {
                case WAR -> wars.add(p.name(o));
                case ALLIANCE -> friends.add(p.name(o));
                case TRUCE -> other.add("en tregua con " + p.name(o));
                case SURRENDER -> other.add("capitulación con " + p.name(o));
                default -> {}
            }
        }
        String lord = p.suzerain(realm);
        StringBuilder out = new StringBuilder(wars.isEmpty() ? "En paz" : "En guerra con " + String.join(" y ", wars));
        if (lord != null) out.append(", vasallo de ").append(p.name(lord));
        if (!friends.isEmpty()) out.append(", aliado de ").append(friends.get(0));
        if (!other.isEmpty()) out.append(", ").append(other.get(0));
        return out.toString();
    }

    private static String military(Politics p, Continent c, int domain) {
        String occupier = p.occupier(c, domain);
        if (occupier != null) return "Territorio ocupado por " + p.name(occupier);
        return switch (p.strife(c, domain)) {
            case 3 -> "Frente de guerra";
            case 2 -> "Zona próxima a la frontera enemiga";
            case 1 -> "Retaguardia de un reino en guerra";
            default -> c.domains.get(domain).border ? "Frontera vigilada" : "Sin amenazas";
        };
    }
}
