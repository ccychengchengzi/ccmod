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
 */
public final class RenderDistanceCtl {

    private static int saved = -1;
    private static int lastApplied = -1;
    private static boolean logged = false;

    private RenderDistanceCtl() {}

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        // AFTER_SKY 每帧都触发（1.20.4 确定存在）
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_SKY) return;
        tick();
    }

    /** 也可从 Screen.render 调用 */
    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.options == null || mc.player == null) return;

        if (!logged) {
            logged = true;
            com.dsh.cc.ContingencyContract.LOG.info("[危机合约] RenderDistanceCtl 首次执行");
        }

        apply(mc, mc.player);
    }

    private static void apply(Minecraft mc, Player p) {
        int target = 0;
        boolean dark = RunManager.has(p, Effect.DARK);
        boolean fog = RunManager.has(p, Effect.FOG);

        if (dark) {
            target = 1;
        } else if (fog) {
            target = 2;
        }

        if (target == lastApplied) return;

        int before = mc.options.renderDistance().get();
        lastApplied = target;

        if (target > 0) {
            if (saved < 0) saved = before;
            if (before != target) {
                mc.options.renderDistance().set(target);
                com.dsh.cc.ContingencyContract.LOG.info(
                        "[危机合约] 渲染距离 {} -> {} (dark={}, fog={})",
                        before, target, dark, fog);
            }
        } else if (saved >= 0) {
            if (before != saved) {
                mc.options.renderDistance().set(saved);
                com.dsh.cc.ContingencyContract.LOG.info(
                        "[危机合约] 渲染距离恢复 {} -> {}", before, saved);
            }
            saved = -1;
        }
    }
}
