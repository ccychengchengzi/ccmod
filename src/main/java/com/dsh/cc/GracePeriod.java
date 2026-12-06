package com.dsh.cc;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Grace period: no contract effects for the first 120 seconds.
 *
 * Uses an in-memory map instead of NBT so that RunManager.has() stays cheap.
 */
public final class GracePeriod {

    public static final int GRACE_SECONDS = 120;

    /** playerUUID -> grace end game tick */
    private static final Map<UUID, Long> END = new HashMap<>();

    private GracePeriod() {}

    public static boolean inGrace(Player p) {
        Long end = END.get(p.getUUID());
        if (end == null) return false;
        return p.level().getGameTime() < end;
    }

    public static int remainingSeconds(Player p) {
        Long end = END.get(p.getUUID());
        if (end == null) return 0;
        long left = end - p.level().getGameTime();
        return left > 0 ? (int) (left / 20) : 0;
    }

    public static void start(Player p) {
        if (p.level().isClientSide()) return;
        END.put(p.getUUID(), p.level().getGameTime() + GRACE_SECONDS * 20L);
    }

    public static void clear(Player p) {
        END.remove(p.getUUID());
    }

    // ======================= events =======================

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        Player p = event.getEntity();
        if (p.level().isClientSide()) return;
        if (inGrace(p)) return;

        if (!RunManager.get(p).ids.isEmpty()) {
            start(p);
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        END.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onPlayerTick(LivingEvent.LivingTickEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        if (p.level().isClientSide()) return;

        Long end = END.get(p.getUUID());
        if (end == null) return;

        long now = p.level().getGameTime();

        // 每 20 tick 才检查一次
        if (now % 20 != 0) return;
        if (now < end) {
            long left = end - now;
            if (left % 200 == 0) {
                p.displayClientMessage(net.minecraft.network.chat.Component.literal(
                        "\u00a7e[\u53d1\u80b2\u671f] \u5269\u4f59 " + (left / 20) + " \u79d2"), true);
            }
            return;
        }

        END.remove(p.getUUID());
        RunManager.Run run = RunManager.get(p);
        run.active = true;
        RunManager.reapply(p);
        p.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                "\u00a7c[\u5371\u673a\u5408\u7ea6] \u53d1\u80b2\u671f\u7ed3\u675f\uff01\u5408\u7ea6\u5df2\u751f\u6548 \u00b7 \u98ce\u9669\u5206 "
                        + run.score()));
    }
}
