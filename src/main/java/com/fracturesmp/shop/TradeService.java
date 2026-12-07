package com.fracturesmp.shop;

import com.fracturesmp.entity.FighterEntity;
import com.fracturesmp.net.TradeBuyPayload;
import com.fracturesmp.net.TradePayload;
import com.fracturesmp.story.Characters;
import com.fracturesmp.story.StoryState;
import com.google.gson.JsonObject;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.Entity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.village.TradeOffer;
import net.minecraft.village.TradeOfferList;
import net.minecraft.village.TradedItem;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** The custom trading screen: the server sends the offers, the client shows them, and buying happens here. */
public final class TradeService {
    private TradeService() {}

    static ServerWorld world(Entity e) {
        return (ServerWorld) e.getEntityWorld();
    }

    static TradeOfferList offers(FighterEntity trader) {
        ServerWorld w = world(trader);
        return Shops.offersFor(w, StoryState.get(w.getServer()).arc, trader.shop);
    }

    public static void open(ServerPlayerEntity p, FighterEntity trader) {
        TradeOfferList list = offers(trader);
        List<ItemStack> a = new ArrayList<>(), b = new ArrayList<>(), r = new ArrayList<>();
        for (TradeOffer o : list) {
            a.add(o.getDisplayedFirstBuyItem().copy());
            b.add(o.getDisplayedSecondBuyItem().copy());
            r.add(o.getSellItem().copy());
        }
        JsonObject h = new JsonObject();
        h.addProperty("entity", trader.getId());
        h.addProperty("name", Characters.name(trader.charId));
        h.addProperty("skin", Characters.skin(trader.charId));
        var c = Characters.color(trader.charId).getColorValue();
        h.addProperty("color", c == null ? 0xFFFFFF : c);
        h.addProperty("role", switch (trader.shop) {
            case Shops.ARMS -> "Arms Dealer";
            default -> "Merchant";
        });
        ServerPlayNetworking.send(p, new TradePayload(h.toString(), a, b, r));
        trader.getLookControl().lookAt(p, 30f, 30f);
    }

    public static void buy(ServerPlayerEntity p, TradeBuyPayload pay) {
        if (!(world(p).getEntityById(pay.entity()) instanceof FighterEntity trader) || trader.shop.isEmpty() || !trader.isAlive()) return;
        if (p.squaredDistanceTo(trader) > 10 * 10) return;
        TradeOfferList list = offers(trader);
        if (pay.index() < 0 || pay.index() >= list.size()) return;
        TradeOffer o = list.get(pay.index());
        ItemStack out = o.getSellItem();
        int max = pay.all() != 0 ? Math.max(1, out.getMaxCount() / Math.max(1, out.getCount())) : 1;
        int done = 0;
        while (done < max && afford(p, o.getFirstBuyItem(), o.getSecondBuyItem())) {
            take(p, o.getFirstBuyItem());
            o.getSecondBuyItem().ifPresent(t -> take(p, t));
            ItemStack give = o.copySellItem();
            if (!p.giveItemStack(give)) p.dropItem(give, false);
            done++;
        }
        ServerWorld w = world(p);
        if (done > 0) {
            w.playSound(null, trader.getX(), trader.getY(), trader.getZ(), SoundEvents.ENTITY_VILLAGER_YES, SoundCategory.NEUTRAL, 0.7f, 1.1f);
            w.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.ENTITY_ITEM_PICKUP, SoundCategory.PLAYERS, 0.5f, 1.3f);
            trader.swingHand(net.minecraft.util.Hand.MAIN_HAND);
        } else {
            w.playSound(null, trader.getX(), trader.getY(), trader.getZ(), SoundEvents.ENTITY_VILLAGER_NO, SoundCategory.NEUTRAL, 0.7f, 1f);
        }
    }

    private static int count(ServerPlayerEntity p, TradedItem t) {
        int n = 0;
        for (int i = 0; i < 36; i++) {
            ItemStack st = p.getInventory().getStack(i);
            if (!st.isEmpty() && t.matches(st)) n += st.getCount();
        }
        return n;
    }

    private static boolean afford(ServerPlayerEntity p, TradedItem a, Optional<TradedItem> b) {
        if (b.isPresent() && b.get().item().value() == a.item().value())
            return count(p, a) >= a.count() + b.get().count();
        return count(p, a) >= a.count() && (b.isEmpty() || count(p, b.get()) >= b.get().count());
    }

    private static void take(ServerPlayerEntity p, TradedItem t) {
        int left = t.count();
        for (int i = 0; i < 36 && left > 0; i++) {
            ItemStack st = p.getInventory().getStack(i);
            if (st.isEmpty() || !t.matches(st)) continue;
            int n = Math.min(left, st.getCount());
            st.decrement(n);
            left -= n;
        }
        p.getInventory().markDirty();
    }
}
