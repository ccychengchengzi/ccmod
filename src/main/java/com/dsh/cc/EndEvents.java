package com.dsh.cc;

import com.dsh.cc.ContractRegistry.Effect;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.monster.Endermite;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 终局：龙威 / 水晶 / 群龙。挂在龙的 tick 上。
 */
public final class EndEvents {

    private static final Map<UUID, Integer> ADD_TIMER = new HashMap<>();
    private static final Map<UUID, Integer> CRYSTAL_TIMER = new HashMap<>();
    private static final UUID DRAGON_HP_ID =
            UUID.nameUUIDFromBytes("cc:dragon_hp".getBytes());

    private EndEvents() {}

    @SubscribeEvent
    public static void onDragonTick(LivingEvent.LivingTickEvent event) {
        if (!(event.getEntity() instanceof EnderDragon dragon)) return;
        if (dragon.level().isClientSide()) return;
        if (dragon.level().getGameTime() % 20 != 0) return;

        Player player = dragon.level().getNearestPlayer(dragon, 256);
        if (player == null) return;

        handleDragonHp(player, dragon);
        handleAdds(player, dragon);
        handleCrystals(player, dragon);
    }

    // ---- 龙威 ----
    private static void handleDragonHp(Player player, EnderDragon dragon) {
        AttributeInstance inst = dragon.getAttribute(Attributes.MAX_HEALTH);
        if (inst == null) return;

        boolean want = RunManager.has(player, Effect.DRAGON_HP);
        boolean has = inst.getModifier(DRAGON_HP_ID) != null;

        if (want && !has) {
            double mult = RunManager.multiplier(player, Effect.DRAGON_HP);
            inst.addPermanentModifier(new AttributeModifier(
                    DRAGON_HP_ID, "cc:dragon_hp", mult - 1.0,
                    AttributeModifier.Operation.MULTIPLY_BASE));
            dragon.setHealth(dragon.getMaxHealth());
        } else if (!want && has) {
            inst.removeModifier(DRAGON_HP_ID);
        }
    }

    // ---- 群龙：每 15 秒招 3 只小怪 ----
    private static void handleAdds(Player player, EnderDragon dragon) {
        if (!RunManager.has(player, Effect.DRAGON_ADDS)) return;

        int t = ADD_TIMER.getOrDefault(dragon.getUUID(), 0) + 20;
        if (t < 300) {              // 15 秒
            ADD_TIMER.put(dragon.getUUID(), t);
            return;
        }
        ADD_TIMER.put(dragon.getUUID(), 0);

        for (int i = 0; i < 3; i++) {
            Endermite bug = EntityType.ENDERMITE.create(dragon.level());
            if (bug == null) continue;
            double dx = (dragon.getRandom().nextDouble() - 0.5) * 8;
            double dz = (dragon.getRandom().nextDouble() - 0.5) * 8;
            bug.moveTo(dragon.getX() + dx, dragon.getY(), dragon.getZ() + dz,
                    dragon.getRandom().nextFloat() * 360f, 0f);
            bug.setTarget(player);
            bug.setPersistenceRequired();
            dragon.level().addFreshEntity(bug);
        }
        player.displayClientMessage(
                net.minecraft.network.chat.Component.literal("§5[群龙] 末影螨增援！"), true);
    }

    // ---- 水晶：补到 10 根，固定放在末地传送门四周 ----
    private static void handleCrystals(Player player, EnderDragon dragon) {
        if (!RunManager.has(player, Effect.DRAGON_CRYSTAL)) return;

        var crystals = dragon.level().getEntitiesOfClass(EndCrystal.class,
                new net.minecraft.world.phys.AABB(-64, 0, -64, 64, 256, 64));
        int alive = 0;
        for (EndCrystal c : crystals) if (c.isAlive()) alive++;
        if (alive >= 10) return;

        int t = CRYSTAL_TIMER.getOrDefault(dragon.getUUID(), 0) + 20;
        if (t < 200) {              // 10 秒
            CRYSTAL_TIMER.put(dragon.getUUID(), t);
            return;
        }
        CRYSTAL_TIMER.put(dragon.getUUID(), 0);

        // 固定 10 个位置（末地黑曜石柱的经典环形）
        int[][] spots = {
                {-18, 88, 0}, {-14, 88, 14}, {0, 88, 18}, {14, 88, 14},
                {18, 88, 0}, {14, 88, -14}, {0, 88, -18}, {-14, 88, -14},
                {-8, 76, 8}, {8, 76, -8}
        };
        for (int[] s : spots) {
            BlockPos pos = new BlockPos(s[0], s[1], s[2]);
            boolean occupied = false;
            for (EndCrystal c : crystals) {
                if (c.isAlive() && c.blockPosition().distSqr(pos) < 9) {
                    occupied = true;
                    break;
                }
            }
            if (occupied) continue;

            EndCrystal crystal = EntityType.END_CRYSTAL.create(dragon.level());
            if (crystal == null) return;
            crystal.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0f, 0f);
            crystal.setBeamTarget(new BlockPos(0, 64, 0));
            dragon.level().addFreshEntity(crystal);
            return;
        }
    }
}
