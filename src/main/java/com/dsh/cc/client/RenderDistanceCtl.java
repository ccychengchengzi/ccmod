package com.dsh.cc.client;

import com.dsh.cc.ContractRegistry.Effect;
import com.dsh.cc.RunManager;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/**
 * Fog / Dark: shrink the client render distance.
 *
 *   Dark -> 1 chunk (16 blocks)
 *   Fog  -> 2 chunks (32 blocks)
 *
 * Driven by RenderLevelStageEvent, which fires every frame on the client
 * while the world is rendering.
 */
public final class RenderDistanceCtl {

    private static int saved = -1;
    private static int lastApplied = -1;

    private RenderDistanceCtl() {}

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        // 只在大多数阶段之一触发
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_SKY) return;
        tick();
    }

    /** 也可从 Screen.render 调用 */
    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.options == null || mc.player == null) return;
        apply(mc, mc.player);
    }

    private static void apply(Minecraft mc, Player p) {
        int target = 0;
        if (RunManager.has(p, Effect.DARK)) {
            target = 1;
        } else if (RunManager.has(p, Effect.FOG)) {
            target = 2;
        }

        if (target == lastApplied) return;
        lastApplied = target;

        if (target > 0) {
            if (saved < 0) saved = mc.options.renderDistance().get();
            if (mc.options.renderDistance().get() != target) {
                mc.options.renderDistance().set(target);
            }
        } else if (saved >= 0) {
            if (mc.options.renderDistance().get() != saved) {
                mc.options.renderDistance().set(saved);
            }
            saved = -1;
        }
    }
}
