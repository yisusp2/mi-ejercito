package com.miejercito.reino;

import com.miejercito.charla.Recent;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;

import javax.annotation.Nullable;
import java.util.*;

/** Lo que alguien lleva dentro: como se siente, lo que recuerda, las noticias que sabe y a quien quiere. Se guarda con su ficha. */
public class Mind {
    private static final int MEMORIES = 28, NEWS = 48, TOPICS = 8, WORDS = 96;

    /** Un recuerdo: de que clase, con quien y que dia. El texto depende de la clase. */
    public record Memory(String kind, String text, @Nullable UUID who, long day) {}

    /** El animo de ahora y el que habia debajo: un susto o un enfado breve no borran una pena larga. */
    private Mood mood = Mood.CALM, under = Mood.CALM;
    private long moodUntil, underUntil;
    /** Dia en que se levanto con el animo de hoy. */
    public long moodDay = -1;
    private final Deque<Memory> memories = new ArrayDeque<>();
    private final Set<Integer> news = new LinkedHashSet<>();
    public final Deque<String> topics = new ArrayDeque<>();
    private Recent words = new Recent(WORDS);
    /** Con quien sale. */
    @Nullable public UUID lover;
    public long loverSince, lastChild = -100;

    public Mood mood(long now) { return now < moodUntil ? mood : now < underUntil ? under : Mood.CALM; }

    /** Un sentimiento fuerte no lo tapa uno cualquiera: la pena por una muerte dura mas que una broma. */
    public void feel(Mood next, long now, int ticks) {
        long left = mood == Mood.SAD ? moodUntil - now : under == Mood.SAD ? underUntil - now : 0;
        if (left > 6000 && ticks < left && next != Mood.AFRAID && next != Mood.ANGRY) return;
        if (now < moodUntil && moodUntil > now + ticks && mood != next) {
            if (moodUntil > underUntil) {
                under = mood;
                underUntil = moodUntil;
            }
        } else if (underUntil <= now + ticks || under == next) underUntil = 0;
        mood = next;
        moodUntil = now + ticks;
    }

    public void calm() {
        mood = under = Mood.CALM;
        moodUntil = underUntil = 0;
    }

    public Recent words() { return words; }

    public void remember(String kind, String text, @Nullable UUID who, long day) {
        memories.addLast(new Memory(kind, text, who, day));
        while (memories.size() > MEMORIES) {
            // Se olvida antes lo menudo que lo importante
            Memory out = memories.stream().filter(m -> !LASTING.contains(m.kind())).findFirst().orElse(memories.peekFirst());
            memories.remove(out);
        }
    }

    private static final Set<String> LASTING = Set.of("nombre", "pareja", "duelo", "otro_pueblo");

    public void forget(String kind, @Nullable UUID who) { memories.removeIf(m -> m.kind.equals(kind) && Objects.equals(m.who, who)); }

    /** El ultimo recuerdo de esa clase con esa persona, o null. */
    @Nullable
    public Memory recall(String kind, @Nullable UUID who) {
        for (Iterator<Memory> it = memories.descendingIterator(); it.hasNext(); ) {
            Memory m = it.next();
            if (m.kind.equals(kind) && (who == null || who.equals(m.who))) return m;
        }
        return null;
    }

    public Collection<Memory> memories() { return memories; }

    public boolean knows(int id) { return news.contains(id); }

    public boolean learn(int id) {
        boolean fresh = news.add(id);
        while (news.size() > NEWS) news.remove(news.iterator().next());
        return fresh;
    }

    public void talked(String topic) {
        topics.addLast(topic);
        while (topics.size() > TOPICS) topics.removeFirst();
    }

    CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        if (mood != Mood.CALM) {
            tag.putInt("Mood", mood.ordinal());
            tag.putLong("MoodUntil", moodUntil);
        }
        if (under != Mood.CALM && underUntil > 0) {
            tag.putInt("Under", under.ordinal());
            tag.putLong("UnderUntil", underUntil);
        }
        tag.putLong("MoodDay", moodDay);
        ListTag list = new ListTag();
        for (Memory m : memories) {
            CompoundTag t = new CompoundTag();
            t.putString("Kind", m.kind);
            t.putString("Text", m.text);
            if (m.who != null) t.putUUID("Who", m.who);
            t.putLong("Day", m.day);
            list.add(t);
        }
        if (!list.isEmpty()) tag.put("Memories", list);
        if (!news.isEmpty()) tag.putIntArray("News", new ArrayList<>(news));
        ListTag talked = new ListTag();
        topics.forEach(t -> talked.add(StringTag.valueOf(t)));
        if (!talked.isEmpty()) tag.put("Topics", talked);
        int[] said = words.save();
        if (said.length > 0) tag.putIntArray("Words", said);
        if (lover != null) {
            tag.putUUID("Lover", lover);
            tag.putLong("LoverSince", loverSince);
        }
        if (lastChild >= 0) tag.putLong("LastChild", lastChild);
        return tag;
    }

    static Mind load(CompoundTag tag) {
        Mind m = new Mind();
        m.mood = Mood.at(tag.getInt("Mood"));
        m.moodUntil = tag.getLong("MoodUntil");
        m.under = Mood.at(tag.getInt("Under"));
        m.underUntil = tag.getLong("UnderUntil");
        m.moodDay = tag.contains("MoodDay") ? tag.getLong("MoodDay") : -1;
        for (var e : tag.getList("Memories", 10)) {
            CompoundTag t = (CompoundTag) e;
            m.memories.add(new Memory(t.getString("Kind"), t.getString("Text"), t.hasUUID("Who") ? t.getUUID("Who") : null, t.getLong("Day")));
        }
        for (int id : tag.getIntArray("News")) m.news.add(id);
        for (var e : tag.getList("Topics", 8)) m.topics.add(e.getAsString());
        m.words = Recent.of(WORDS, tag.getIntArray("Words"));
        if (tag.hasUUID("Lover")) {
            m.lover = tag.getUUID("Lover");
            m.loverSince = tag.getLong("LoverSince");
        }
        if (tag.contains("LastChild")) m.lastChild = tag.getLong("LastChild");
        return m;
    }
}
