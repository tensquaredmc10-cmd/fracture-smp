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

    /** "hero" = the viewer's own skin (Riven is your mirror), "fracture:x" = a mod skin, else a vanilla default skin. */
    public static Identifier skinTexture(String skin) {
        if ("hero".equals(skin)) {
            net.minecraft.client.MinecraftClient mc = net.minecraft.client.MinecraftClient.getInstance();
            if (mc.player != null) return mc.player.getSkinTextures().texture();
            return Identifier.ofVanilla("textures/entity/player/wide/steve.png");
        }
        if (skin.contains(":")) {
            Identifier id = Identifier.of(skin);
            return Identifier.of(id.getNamespace(), "textures/entity/skin/" + id.getPath() + ".png");
        }
        return Identifier.ofVanilla("textures/entity/player/wide/" + skin + ".png");
    }
}
