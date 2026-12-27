package com.miejercito;

import com.miejercito.reino.Kingdom;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import javax.annotation.Nullable;
import java.util.EnumMap;
import java.util.Map;

/** Mercancias, armas, armaduras, mesas de oficio y la pestana del creativo. */
public final class ModContent {
    private ModContent() {}

    private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, MiEjercito.ID);
    private static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MiEjercito.ID);

    private static final Map<CitizenEntity.Job, RegistryObject<Block>> JOB_BLOCKS = new EnumMap<>(CitizenEntity.Job.class);

    public static final RegistryObject<Item> WOOD = item("fardo_madera");
    public static final RegistryObject<Item> STONE = item("sillar");
    public static final RegistryObject<Item> INGOT = item("lingote_reino");
    public static final RegistryObject<Item> GRAIN = item("saco_grano");
    public static final RegistryObject<Item> BREAD = food("pan_reino", 6, 0.7F);
    public static final RegistryObject<Item> SAUSAGE = food("embutido", 7, 0.8F);
    public static final RegistryObject<Item> FISH = food("pescado_salado", 6, 0.6F);
    public static final RegistryObject<Item> CHEESE = food("queso_reino", 5, 0.6F);
    public static final RegistryObject<Item> CLOTH = item("tela");
    public static final RegistryObject<Item> HIDES = item("pieles");
    public static final RegistryObject<Item> SCROLL = item("pergamino");
    public static final RegistryObject<Item> BANDAGE = MiEjercito.ITEMS.register("vendas",
            () -> new BandageItem(new Item.Properties()));
    public static final RegistryObject<Item> ELIXIR = MiEjercito.ITEMS.register("elixir",
            () -> new Item(new Item.Properties().stacksTo(16).food(new FoodProperties.Builder().alwaysEat()
                    .effect(() -> new MobEffectInstance(MobEffects.REGENERATION, 200, 1), 1.0F)
                    .effect(() -> new MobEffectInstance(MobEffects.DAMAGE_BOOST, 1200, 0), 1.0F).build())));

    public static final RegistryObject<Item> SWORD = MiEjercito.ITEMS.register("espada_reino",
            () -> new SwordItem(Tiers.IRON, 4, -2.4F, new Item.Properties()));
    public static final RegistryObject<Item> HELMET = armor("yelmo_reino", ArmorItem.Type.HELMET);
    public static final RegistryObject<Item> CHESTPLATE = armor("coraza_reino", ArmorItem.Type.CHESTPLATE);
    public static final RegistryObject<Item> LEGGINGS = armor("grebas_reino", ArmorItem.Type.LEGGINGS);
    public static final RegistryObject<Item> BOOTS = armor("botas_reino", ArmorItem.Type.BOOTS);

    static {
        for (CitizenEntity.Job job : CitizenEntity.Job.values()) {
            if (job == CitizenEntity.Job.NONE) continue;
            String name = blockName(job);
            RegistryObject<Block> block = BLOCKS.register(name, () -> new JobBlock(job,
                    BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(2.0F).sound(SoundType.WOOD)));
            MiEjercito.ITEMS.register(name, () -> new BlockItem(block.get(), new Item.Properties()));
            JOB_BLOCKS.put(job, block);
        }
        TABS.register("reino", () -> CreativeModeTab.builder()
                .title(Component.translatable("itemGroup.miejercito"))
                .icon(() -> new ItemStack(MiEjercito.CROWN.get()))
                .displayItems((parameters, output) ->
                        MiEjercito.ITEMS.getEntries().forEach(entry -> output.accept(entry.get())))
                .build());
    }

    private static String blockName(CitizenEntity.Job job) { return "mesa_" + job.id; }

    public static Block jobBlock(CitizenEntity.Job job) { return JOB_BLOCKS.get(job).get(); }

    private static RegistryObject<Item> item(String name) {
        return MiEjercito.ITEMS.register(name, () -> new Item(new Item.Properties()));
    }

    private static RegistryObject<Item> food(String name, int nutrition, float saturation) {
        return MiEjercito.ITEMS.register(name, () -> new Item(new Item.Properties()
                .food(new FoodProperties.Builder().nutrition(nutrition).saturationMod(saturation).build())));
    }

    private static RegistryObject<Item> armor(String name, ArmorItem.Type type) {
        return MiEjercito.ITEMS.register(name, () -> new ArmorItem(ReinoArmor.INSTANCE, type, new Item.Properties()));
    }

    /** A que almacen del reino pertenece un objeto, o null si no cuenta. */
    @Nullable
    public static Kingdom.Good goodOf(ItemStack stack) {
        if (stack.isEmpty()) return null;
        if (stack.is(GRAIN.get()) || stack.is(BREAD.get()) || stack.is(SAUSAGE.get()) || stack.is(FISH.get())
                || stack.is(CHEESE.get())) return Kingdom.Good.FOOD;
        if (stack.is(WOOD.get())) return Kingdom.Good.WOOD;
        if (stack.is(STONE.get())) return Kingdom.Good.STONE;
        if (stack.is(INGOT.get())) return Kingdom.Good.IRON;
        if (stack.is(SWORD.get())) return Kingdom.Good.WEAPONS;
        return null;
    }

    /** El objeto con el que se entrega cada mercancia. */
    public static Item itemFor(Kingdom.Good good) {
        return switch (good) {
            case FOOD -> BREAD.get();
            case WOOD -> WOOD.get();
            case STONE -> STONE.get();
            case IRON -> INGOT.get();
            case WEAPONS -> SWORD.get();
        };
    }

    static void register(IEventBus bus) {
        BLOCKS.register(bus);
        TABS.register(bus);
    }
}
