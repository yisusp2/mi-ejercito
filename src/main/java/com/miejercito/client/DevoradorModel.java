package com.miejercito.client;

import com.miejercito.MiEjercito;
import com.miejercito.criatura.abismo.DevoradorAbisal;
import com.miejercito.criatura.abismo.Spine;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import software.bernie.geckolib.core.animatable.model.CoreGeoBone;
import software.bernie.geckolib.core.animation.AnimationState;
import software.bernie.geckolib.model.GeoModel;

/** Esqueleto, animaciones y textura, y lo que se anade encima de las animaciones: inclinacion, mirada y curva de la espalda. */
public class DevoradorModel extends GeoModel<DevoradorAbisal> {
    private static final ResourceLocation MODEL = id("geo/entity/devorador_abisal.geo.json"), ANIMATIONS = id("animations/entity/devorador_abisal.animation.json"),
            SKIN = id("textures/entity/devorador_abisal/piel.png");
    private static final String[] BACK = {"lomo1", "lomo2", "cola1", "cola2", "cola3", "cola4", "cola5", "caudal"};

    static ResourceLocation id(String path) { return new ResourceLocation(MiEjercito.ID, path); }

    @Override
    public ResourceLocation getModelResource(DevoradorAbisal beast) { return MODEL; }

    @Override
    public ResourceLocation getTextureResource(DevoradorAbisal beast) { return SKIN; }

    @Override
    public ResourceLocation getAnimationResource(DevoradorAbisal beast) { return ANIMATIONS; }

    @Override
    public void setCustomAnimations(DevoradorAbisal beast, long id, AnimationState<DevoradorAbisal> state) {
        float partial = state.getPartialTick();
        add("raiz", -Mth.lerp(partial, beast.xRotO, beast.getXRot()), 0);
        float look = Mth.clamp(Mth.wrapDegrees(Mth.rotLerp(partial, beast.yHeadRotO, beast.yHeadRot) - Mth.rotLerp(partial, beast.yBodyRotO, beast.yBodyRot)), -30, 30);
        add("cuello", 0, -look * 0.4F);
        add("cabeza", 0, -look * 0.6F);
        if (beast.spine.ready()) for (int i = 0; i < Spine.JOINTS; i++) add(BACK[i], -beast.spine.pitch(i, partial), -beast.spine.yaw(i, partial));
    }

    private void add(String name, float pitch, float yaw) {
        CoreGeoBone bone = getAnimationProcessor().getBone(name);
        if (bone == null) return;
        bone.setRotX(bone.getRotX() + pitch * Mth.DEG_TO_RAD);
        bone.setRotY(bone.getRotY() + yaw * Mth.DEG_TO_RAD);
        // Si no, GeckoLib cree que lo ha movido una animacion y no lo devuelve a su sitio: el giro se iria sumando
        bone.resetStateChanges();
    }
}
