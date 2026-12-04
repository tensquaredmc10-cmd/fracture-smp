package com.fracturesmp.client;

import com.fracturesmp.entity.FighterEntity;
import net.minecraft.client.render.entity.BipedEntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.model.EquipmentModelData;
import net.minecraft.client.render.entity.feature.ArmorFeatureRenderer;
import net.minecraft.client.render.entity.model.EntityModelLayers;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.util.Identifier;

/** Fighters look like players: player model, their own skins, real armour, spear/mace poses from vanilla. */
public class FighterRenderer extends BipedEntityRenderer<FighterEntity, PlayerEntityRenderState, PlayerEntityModel> {

    public FighterRenderer(EntityRendererFactory.Context ctx) {
        super(ctx, new PlayerEntityModel(ctx.getPart(EntityModelLayers.PLAYER), false), 0.5F);
        this.addFeature(new ArmorFeatureRenderer<>(this,
                EquipmentModelData.mapToEntityModel(EntityModelLayers.PLAYER_EQUIPMENT, ctx.getEntityModels(), root -> new PlayerEntityModel(root, false)),
                ctx.getEquipmentRenderer()));
    }

    @Override
    public PlayerEntityRenderState createRenderState() {
        return new PlayerEntityRenderState();
    }

    @Override
    public void updateRenderState(FighterEntity entity, PlayerEntityRenderState state, float tickProgress) {
        super.updateRenderState(entity, state, tickProgress);
        Identifier tex = skinTexture(entity.getSkin());
        if (state.skinTextures == null || !state.skinTextures.body().texturePath().equals(tex)) {
            state.skinTextures = new net.minecraft.entity.player.SkinTextures(new net.minecraft.util.AssetInfo.TextureAssetInfo(tex, tex),
                    null, null, net.minecraft.entity.player.PlayerSkinType.WIDE, false);
        }
        state.capeVisible = false;
    }

    @Override
    public Identifier getTexture(PlayerEntityRenderState state) {
        return state.skinTextures.body().texturePath();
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
