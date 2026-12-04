package com.fracturesmp.client;

import com.fracturesmp.entity.FighterEntity;
import net.minecraft.client.render.entity.BipedEntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.equipment.EquipmentModelData;
import net.minecraft.client.render.entity.feature.ArmorFeatureRenderer;
import net.minecraft.client.render.entity.model.EntityModelLayers;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.util.Identifier;

/** Fighters look like players: player model, their own skins, real armour, spear/mace poses from vanilla. */
public class FighterRenderer extends BipedEntityRenderer<FighterEntity, FighterRenderer.State, PlayerEntityModel> {
    public static class State extends PlayerEntityRenderState {
        public String skin = "steve";
    }

    public FighterRenderer(EntityRendererFactory.Context ctx) {
        super(ctx, new PlayerEntityModel(ctx.getPart(EntityModelLayers.PLAYER), false), 0.5F);
        this.addFeature(new ArmorFeatureRenderer<>(this,
                EquipmentModelData.mapToEntityModel(EntityModelLayers.PLAYER_EQUIPMENT, ctx.getEntityModels(), root -> new PlayerEntityModel(root, false)),
                ctx.getEquipmentRenderer()));
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void updateRenderState(FighterEntity entity, State state, float tickProgress) {
        super.updateRenderState(entity, state, tickProgress);
        state.skin = entity.getSkin();
        state.capeVisible = false;
    }

    @Override
    public Identifier getTexture(State state) {
        return skinTexture(state.skin);
    }

    /** "hero" = the viewer's own skin (Riven is your mirror), "fracture:x" = a mod skin, else a vanilla default skin. */
    public static Identifier skinTexture(String skin) {
        if ("hero".equals(skin)) {
            net.minecraft.client.MinecraftClient mc = net.minecraft.client.MinecraftClient.getInstance();
            if (mc.player != null) return mc.player.getSkin().body().texturePath();
            return Identifier.ofVanilla("textures/entity/player/wide/steve.png");
        }
        if (skin.contains(":")) {
            Identifier id = Identifier.of(skin);
            return Identifier.of(id.getNamespace(), "textures/entity/skin/" + id.getPath() + ".png");
        }
        return Identifier.ofVanilla("textures/entity/player/wide/" + skin + ".png");
    }
}
