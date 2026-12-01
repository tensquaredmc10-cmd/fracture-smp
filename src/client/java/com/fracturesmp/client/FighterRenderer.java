package com.fracturesmp.client;

import com.fracturesmp.entity.FighterEntity;
import net.minecraft.client.render.entity.BipedEntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.feature.ArmorFeatureRenderer;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.client.render.entity.model.EntityModelLayers;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.util.Identifier;

/** Fighters look like players: player model, vanilla default skins, real armour. */
public class FighterRenderer extends BipedEntityRenderer<FighterEntity, PlayerEntityModel<FighterEntity>> {
    public FighterRenderer(EntityRendererFactory.Context ctx) {
        super(ctx, new PlayerEntityModel<>(ctx.getPart(EntityModelLayers.PLAYER), false), 0.5F);
        this.addFeature(new ArmorFeatureRenderer<>(this,
                new BipedEntityModel<>(ctx.getPart(EntityModelLayers.PLAYER_INNER_ARMOR)),
                new BipedEntityModel<>(ctx.getPart(EntityModelLayers.PLAYER_OUTER_ARMOR)),
                ctx.getModelManager()));
    }

    @Override
    public Identifier getTexture(FighterEntity entity) {
        return skinTexture(entity.getSkin());
    }

    public static Identifier skinTexture(String skin) {
        return Identifier.ofVanilla("textures/entity/player/wide/" + skin + ".png");
    }
}
