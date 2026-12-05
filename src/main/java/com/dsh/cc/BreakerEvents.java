package com.dsh.cc;

import com.dsh.cc.ContractRegistry.Effect;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 爆破：敌人主动拆掉挡路的方块。
 *
 * 原实现要求 mob.getNavigation().isDone() == false，但很多怪寻路时 isDone 会返回 true，
 * 导致永远不拆。这里放宽条件：只要敌人正在追玩家，就尝试拆前方方块。
 */
public final class BreakerEvents {

    private static final Map<UUID, Integer> PROGRESS = new HashMap<>();

    private BreakerEvents() {}

    @SubscribeEvent
    public static void onMobTick(LivingEvent.LivingTickEvent event) {
        if (!(event.getEntity() instanceof Mob mob)) return;
        if (mob.level().isClientSide()) return;
        if (!(mob instanceof Enemy)) return;
        if (mob.isDeadOrDying()) return;
        if (mob.level().getGameTime() % 10 != 0) return;   // 每 0.5 秒尝试

        Player target = mob.level().getNearestPlayer(mob, 16);
        if (target == null) return;
        if (!RunManager.has(target, Effect.BREAK_BLOCK)) return;

        // 目标必须先设置（否则怪不会追）
        if (mob.getTarget() == null) mob.setTarget(target);

        // 检查前后左右四个方向 + 上方一格
        var base = mob.blockPosition();
        BlockPos[] candidates = {
                base.relative(mob.getDirection()),
                base.north(), base.south(), base.east(), base.west(),
                base.above()
        };

        for (BlockPos pos : candidates) {
            var state = mob.level().getBlockState(pos);
            if (state.isAir()) continue;
            if (!MobBreaker.canBreak(state)) continue;

            int prog = PROGRESS.getOrDefault(mob.getUUID(), 0) + 1;
            if (prog >= 4) {                 // 4 次 = 2 秒
                mob.level().destroyBlock(pos, false);
                PROGRESS.put(mob.getUUID(), 0);
            } else {
                PROGRESS.put(mob.getUUID(), prog);
            }
            return;
        }
    }
}
