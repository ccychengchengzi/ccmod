package com.dsh.cc.client;

import com.dsh.cc.ContractRegistry.Effect;
import com.dsh.cc.RunManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;

/**
 * Fog / Dark: shrink the client render distance.
 *
 *   Dark  -> 1 chunk  (16 blocks)
 *   Fog   -> 2 chunks (32 blocks)
 *
 * Driven by player tick (LivingEvent.LivingTickEvent fires on the client too).
 */
public final class RenderDistanceCtl {

    private static int saved = -1;

    private RenderDistanceCtl() {}

    @SubscribeEvent
    public static void onPlayerTick(LivingEvent.LivingTickEvent event) {
        if (!(event.getEntity() instanceof LocalPlayer p)) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.options == null) return;

        int target = 0;
        if (RunManager.has(p, Effect.DARK)) {
            target = 1;
        } else if (RunManager.has(p, Effect.FOG)) {
            target = 2;
        }

        if (target > 0) {
            if (saved < 0) {
                saved = mc.options.renderDistance().get();
            }
            if (mc.options.renderDistance().get() != target) {
                mc.options.renderDistance().set(target);
            }
        } else if (saved >= 0) {
            mc.options.renderDistance().set(saved);
            saved = -1;
        }
    }
}
