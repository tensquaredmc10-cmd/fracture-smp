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
        // Spear charge: show the couched-spear pose while the fighter holds "use" with a spear.
        if (entity.isUsingItem() && FighterEntity.isSpear(entity.getActiveItem())) {
            net.minecraft.client.render.entity.model.BipedEntityModel.ArmPose pose = SPEAR_POSE;
            boolean rightHanded = entity.getMainArm() == net.minecraft.util.Arm.RIGHT;
            boolean main = entity.getActiveHand() == net.minecraft.util.Hand.MAIN_HAND;
            if (main == rightHanded) state.rightArmPose = pose;
            else state.leftArmPose = pose;
        }
    }

    private static final net.minecraft.client.render.entity.model.BipedEntityModel.ArmPose SPEAR_POSE = spearPose();

    private static net.minecraft.client.render.entity.model.BipedEntityModel.ArmPose spearPose() {
        for (String n : new String[]{"SPEAR", "THROW_SPEAR", "ITEM"}) {
            try {
                return net.minecraft.client.render.entity.model.BipedEntityModel.ArmPose.valueOf(n);
            } catch (IllegalArgumentException ignored) {
            }
        }
        return net.minecraft.client.render.entity.model.BipedEntityModel.ArmPose.ITEM;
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
