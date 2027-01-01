package com.miejercito;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.miejercito.charla.Library;
import com.mojang.logging.LogUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;
import java.util.TreeMap;

/** Carga los textos de data/&lt;espacio&gt;/charla/*.json. Se recargan con /reload y un paquete de datos puede aniadir los suyos. */
@Mod.EventBusSubscriber(modid = MiEjercito.ID)
public final class TalkLibrary extends SimpleJsonResourceReloadListener {
    private static volatile Library library = new Library();

    private TalkLibrary() { super(new Gson(), "charla"); }

    static Library get() { return library; }

    @SubscribeEvent
    public static void register(AddReloadListenerEvent event) { event.addListener(new TalkLibrary()); }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
        Library next = new Library();
        // Siempre en el mismo orden, para que las manias de cada cual no cambien de una carga a otra
        new TreeMap<>(files).forEach((name, json) -> {
            try {
                next.read(json.getAsJsonObject());
            } catch (RuntimeException e) {
                LogUtils.getLogger().error("Textos de conversacion mal escritos en {}: {}", name, e.getMessage());
            }
        });
        next.errors().forEach(e -> LogUtils.getLogger().warn("Textos de conversacion: {}", e));
        library = next;
        LogUtils.getLogger().info("Conversaciones: {} frases, {} temas, {} preguntas y {} intenciones", next.grammar.lines(), next.topics.size(), next.questions.size(), next.intents.size());
    }
}
