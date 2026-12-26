package com.miejercito;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraftforge.common.extensions.IForgeMenuType;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

@Mod(MiEjercito.ID)
public class MiEjercito {
    public static final String ID = "miejercito";

    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, ID);
    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, ID);
    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(ForgeRegistries.MENU_TYPES, ID);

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

    public static final RegistryObject<Item> COIN = ITEMS.register("moneda",
            () -> new Item(new Item.Properties()));
    public static final RegistryObject<Item> CROWN = ITEMS.register("corona",
            () -> new CrownItem(new Item.Properties()));
    public static final RegistryObject<Item> CITIZENSHIP = ITEMS.register("carta_ciudadania",
            () -> new CitizenshipItem(new Item.Properties().stacksTo(16)));
    public static final RegistryObject<Item> REGISTRY_BOOK = ITEMS.register("libro_censo",
            () -> new RegistryBookItem(new Item.Properties().stacksTo(1)));

    public static final RegistryObject<Item> TOWN_PLAN = ITEMS.register("plano_urbano",
            () -> new TownPlanItem(new Item.Properties().stacksTo(1)));

    public static final RegistryObject<EntityType<CitizenEntity>> CITIZEN = ENTITIES.register("ciudadano",
            () -> EntityType.Builder.of(CitizenEntity::new, MobCategory.MISC)
                    .sized(0.6F, 1.95F).clientTrackingRange(10).build("ciudadano"));

    public static final RegistryObject<MenuType<SoldierMenu>> SOLDIER_MENU = MENUS.register("soldado",
            () -> IForgeMenuType.create(SoldierMenu::fromNetwork));

    public MiEjercito() {
        IEventBus bus = FMLJavaModLoadingContext.get().getModEventBus();
        ITEMS.register(bus);
        ENTITIES.register(bus);
        MENUS.register(bus);
        Net.register();
        bus.addListener(this::attributes);
        bus.addListener(this::creativeTab);
    }

    private void attributes(EntityAttributeCreationEvent event) {
        event.put(SOLDIER.get(), SoldierEntity.createAttributes().build());
        event.put(CITIZEN.get(), CitizenEntity.createAttributes().build());
    }

    private void creativeTab(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.COMBAT) {
            event.accept(CONTRACT);
            event.accept(BATON);
            event.accept(WHISTLE);
            event.accept(HAND_CANNON);
            event.accept(MORTAR);
            event.accept(CANNONBALL);
            event.accept(CROWN);
            event.accept(CITIZENSHIP);
            event.accept(REGISTRY_BOOK);
            event.accept(COIN);
            event.accept(TOWN_PLAN);
        }
    }
}
