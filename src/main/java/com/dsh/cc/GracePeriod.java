package com.dsh.cc;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/**
 * Grace period: for the first 120 seconds after joining, no contract effect applies.
 * When it ends, all contracts are applied automatically.
 */
public final class GracePeriod {

    /** 120 seconds */
    public static final int GRACE_SECONDS = 120;

    private static final String KEY = "cc_grace_end";

    private GracePeriod() {}

    private static long graceEnd(Player p) {
        return p.getPersistentData().getLong(KEY);
    }

    private static void setGraceEnd(Player p, long t) {
        p.getPersistentData().putLong(KEY, t);
    }

    public static boolean inGrace(Player p) {
        long end = graceEnd(p);
        if (end <= 0) return false;
        return p.level().getGameTime() < end;
    }

    public static int remainingSeconds(Player p) {
        long end = graceEnd(p);
        if (end <= 0) return 0;
        long left = end - p.level().getGameTime();
        return left > 0 ? (int) (left / 20) : 0;
    }

    public static void start(Player p) {
        if (p.level().isClientSide()) return;
        setGraceEnd(p, p.level().getGameTime() + GRACE_SECONDS * 20L);
    }

    public static void clear(Player p) {
        p.getPersistentData().remove(KEY);
    }

    // ======================= events =======================

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        Player p = event.getEntity();
        if (p.level().isClientSide()) return;

        // 已经有发育期就不再重复开
        if (inGrace(p)) return;

        if (!RunManager.get(p).ids.isEmpty()) {
            start(p);
            p.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                    "\u00a7a[\u5371\u673a\u5408\u7ea6] \u53d1\u80b2\u671f "
                            + GRACE_SECONDS + " \u79d2\uff0c\u5408\u7ea6\u6548\u679c\u6682\u4e0d\u751f\u6548"));
        }
    }

    @SubscribeEvent
    public static void onPlayerTick(LivingEvent.LivingTickEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        if (p.level().isClientSide()) return;

        long end = graceEnd(p);
        if (end <= 0) return;

        long now = p.level().getGameTime();
        if (now < end) {
            long left = end - now;
            if (left % 200 == 0) {
                p.displayClientMessage(net.minecraft.network.chat.Component.literal(
                        "\u00a7e[\u53d1\u80b2\u671f] \u5269\u4f59 " + (left / 20) + " \u79d2"), true);
            }
            return;
        }

        // grace ends -> apply contracts（先设 active，再 reapply）
        clear(p);
        RunManager.Run run = RunManager.get(p);
        run.active = true;
        RunManager.reapply(p);
        p.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                "\u00a7c[\u5371\u673a\u5408\u7ea6] \u53d1\u80b2\u671f\u7ed3\u675f\uff01\u5408\u7ea6\u5df2\u751f\u6548 \u00b7 \u98ce\u9669\u5206 "
                        + run.score()));
    }
}
