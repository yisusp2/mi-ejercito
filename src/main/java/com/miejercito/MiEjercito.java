package com.miejercito;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.extensions.IForgeMenuType;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

@Mod(MiEjercito.ID)
public class MiEjercito {
    public static final String ID = "miejercito";

    static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, ID);
    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, ID);
    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(ForgeRegistries.MENU_TYPES, ID);

    private static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, ID);

    static {
        TABS.register("reino", () -> CreativeModeTab.builder()
                .title(Component.translatable("itemGroup.miejercito"))
                .icon(() -> new ItemStack(MiEjercito.BATON.get()))
                .displayItems((parameters, output) -> ITEMS.getEntries().forEach(entry -> output.accept(entry.get())))
                .build());
    }

    public static final RegistryObject<EntityType<SoldierEntity>> SOLDIER = ENTITIES.register("soldado",
            () -> EntityType.Builder.of(SoldierEntity::new, MobCategory.MISC)
                    .sized(0.6F, 1.95F).clientTrackingRange(10).build("soldado"));

    public static final RegistryObject<Item> CONTRACT = ITEMS.register("contrato",
            () -> new ContractItem(new Item.Properties().stacksTo(16)));
    public static final RegistryObject<Item> BATON = ITEMS.register("baston_mando",
            () -> new BatonItem(new Item.Properties().stacksTo(1)));

    public static final RegistryObject<Item> WHISTLE = ITEMS.register("silbato",
            () -> new WhistleItem(new Item.Properties().stacksTo(1)));

    public static final RegistryObject<Item> CANNONBALL = ITEMS.register("bala_canion",
            () -> new Item(new Item.Properties()));
    public static final RegistryObject<Item> HAND_CANNON = ITEMS.register("canion_mano",
            () -> new ArtilleryItem(new Item.Properties().stacksTo(1), 5.0D, 28.0D, 2.5F, 60, false));
    public static final RegistryObject<Item> MORTAR = ITEMS.register("mortero",
            () -> new ArtilleryItem(new Item.Properties().stacksTo(1), 10.0D, 48.0D, 3.5F, 120, true));

    public static final RegistryObject<EntityType<CannonballEntity>> CANNONBALL_ENTITY = ENTITIES.register("bala_canion",
            () -> EntityType.Builder.<CannonballEntity>of(CannonballEntity::new, MobCategory.MISC)
                    .sized(0.25F, 0.25F).clientTrackingRange(6).updateInterval(10).build("bala_canion"));

    public static final RegistryObject<EntityType<CitizenEntity>> CITIZEN = ENTITIES.register("ciudadano",
            () -> EntityType.Builder.of(CitizenEntity::new, MobCategory.MISC)
                    .sized(0.6F, 1.95F).clientTrackingRange(10).build("ciudadano"));

    public static final RegistryObject<EntityType<VehicleEntity>> VEHICLE = ENTITIES.register("vehiculo",
            () -> EntityType.Builder.of(VehicleEntity::new, MobCategory.MISC)
                    .sized(2.5F, 2.5F).clientTrackingRange(12).updateInterval(1).noSave().noSummon().build("vehiculo"));

    public static final RegistryObject<MenuType<SoldierMenu>> SOLDIER_MENU = MENUS.register("soldado",
            () -> IForgeMenuType.create(SoldierMenu::fromNetwork));

    public MiEjercito() {
        IEventBus bus = FMLJavaModLoadingContext.get().getModEventBus();
        ModBlocks.register(bus);
        com.miejercito.criatura.Creatures.register(bus, ITEMS);
        com.miejercito.criatura.abismo.AbyssCreatures.register(bus, ITEMS);
        com.miejercito.criatura.dragon.DragonContent.register(bus, ITEMS);
        com.miejercito.criatura.voragine.VoragineContent.register(bus, ITEMS);
        VoiceSounds.register(bus);
        ITEMS.register(bus);
        ENTITIES.register(bus);
        MENUS.register(bus);
        TABS.register(bus);
        ModWorld.register(bus);
        ModLoadingContext.get().registerConfig(ModConfig.Type.SERVER, TerrainConfig.SPEC, TerrainConfig.FILE);
        ModLoadingContext.get().registerConfig(ModConfig.Type.SERVER, com.miejercito.criatura.abismo.DevourerConfig.SPEC, com.miejercito.criatura.abismo.DevourerConfig.FILE);
        ModLoadingContext.get().registerConfig(ModConfig.Type.SERVER, SocialConfig.SPEC, SocialConfig.FILE);
        ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT, ViewConfig.SPEC, "miejercito-vista.toml");
        Net.register();
        RealmNet.register();
        bus.addListener(this::attributes);
    }

    private void attributes(EntityAttributeCreationEvent event) {
        event.put(SOLDIER.get(), SoldierEntity.createAttributes().build());
        event.put(CITIZEN.get(), CitizenEntity.createAttributes().build());
    }
}
