package com.dsh.cc.client;

import com.dsh.cc.ContractRegistry.Effect;
import com.dsh.cc.RunManager;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

/**
 * 迷雾 / 黑暗：
 *   - 压缩区块渲染距离（决定能看到多远）
 *   - 压缩雾的起止距离（决定视野"糊"到哪）
 *
 *   迷雾：渲染距离 4 区块，雾 16 ? 64 格
 *   黑暗：渲染距离 2 区块，雾 8 ? 32 格
 *
 * 范围数值翻倍：迷雾 64、黑暗 32。
 */
public final class RenderDistanceCtl {

    private static int saved = -1;
    private static int lastApplied = -1;

    private RenderDistanceCtl() {}

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_SKY) return;
        tick();
    }

    /** 每帧调用，控制雾 */
    @SubscribeEvent
    public static void onFog(ViewportEvent.RenderFog event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null) return;

        int tier = tier(mc.player);
        if (tier <= 0) return;

        // tier 2 = 黑暗（32 格），tier 1 = 迷雾（64 格）
        float far = (tier == 2) ? 32.0f : 64.0f;
        float near = far * 0.25f;

        event.setNearPlaneDistance(near);
        event.setFarPlaneDistance(far);
        event.setCanceled(true);
    }

    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.options == null || mc.player == null) return;
        apply(mc, mc.player);
    }

    /** 2=黑暗 1=迷雾 0=无（读客户端镜像，服务端词条已同步） */
    private static int tier(Player p) {
        if (ClientRunState.has(Effect.DARK)) return 2;
        if (ClientRunState.has(Effect.FOG)) return 1;
        return 0;
    }

    private static void apply(Minecraft mc, Player p) {
        int tier = tier(p);

        // 黑暗 2 区块，迷雾 4 区块
        int target = (tier == 2) ? 2 : (tier == 1) ? 4 : 0;

        if (target == lastApplied) return;

        int before = mc.options.renderDistance().get();
        lastApplied = target;

        if (target > 0) {
            if (saved < 0) saved = before;
            if (before != target) {
                mc.options.renderDistance().set(target);
                com.dsh.cc.ContingencyContract.LOG.info(
                        "[\u5371\u673a\u5408\u7ea6] renderDistance {} -> {}", before, target);
            }
        } else if (saved >= 0) {
            if (before != saved) {
                mc.options.renderDistance().set(saved);
            }
            saved = -1;
        }
    }
}
