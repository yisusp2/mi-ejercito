package com.miejercito.client;

import com.miejercito.MiEjercito;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.renderer.entity.ThrownItemRenderer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

@Mod.EventBusSubscriber(modid = MiEjercito.ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ClientSetup {
    private ClientSetup() {}

    @SubscribeEvent
    public static void setup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> MenuScreens.register(MiEjercito.SOLDIER_MENU.get(), SoldierScreen::new));
    }

    @SubscribeEvent
    public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(MiEjercito.SOLDIER.get(), NpcRenderer::new);
        event.registerEntityRenderer(MiEjercito.CITIZEN.get(), NpcRenderer::new);
        event.registerEntityRenderer(MiEjercito.CANNONBALL_ENTITY.get(), ThrownItemRenderer::new);
        event.registerEntityRenderer(com.miejercito.criatura.Creatures.QUEBRANTACUMBRES.get(), QuebrantacumbresRenderer::new);
    }
}
