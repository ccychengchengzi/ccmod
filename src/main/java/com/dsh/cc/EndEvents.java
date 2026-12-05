package com.dsh.cc;

import com.dsh.cc.ContractRegistry.Effect;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Endermite;
import net.minecraft.world.entity.monster.Vex;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 终局强化：
 *  - 龙威：末影龙生命 ×1.5
 *  - 水晶：末地水晶数量翻倍 / 会重生
 *  - 群龙：末影龙附带小怪
 */
public final class EndEvents {

    /** 每个龙的增援计时 */
    private static final Map<UUID, Integer> ADD_TIMER = new HashMap<>();
    /** 水晶重生计时 */
    private static final Map<UUID, Integer> CRYSTAL_TIMER = new HashMap<>();

    private EndEvents() {}

    @SubscribeEvent
    public static void onDragonSpawn(LivingEvent.LivingTickEvent event) {
        // 每 tick 处理龙；只处理末影龙
        if (!(event.getEntity() instanceof EnderDragon dragon)) return;
        if (dragon.level().isClientSide()) return;
        if (dragon.level().getGameTime() % 20 != 0) return;

        Player player = dragon.level().getNearestPlayer(dragon, 256);
        if (player == null) return;

        handleDragonHp(player, dragon);
        handleAdds(player, dragon);
    }

    private static void handleDragonHp(Player player, EnderDragon dragon) {
        if (!RunManager.has(player, Effect.DRAGON_HP)) return;
        double mult = RunManager.multiplier(player, Effect.DRAGON_HP);
        if (mult <= 1.0) return;

        var inst = dragon.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH);
        if (inst == null) return;
        var id = UUID.nameUUIDFromBytes("cc:dragon_hp".getBytes());
        if (!inst.hasModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(
                id, "cc:dragon_hp", mult - 1.0,
                net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.MULTIPLY_BASE))) {
            inst.addPermanentModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(
                    id, "cc:dragon_hp", mult - 1.0,
                    net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.MULTIPLY_BASE));
            dragon.setHealth(dragon.getMaxHealth());
        }
    }

    private static void handleAdds(Player player, EnderDragon dragon) {
        if (!RunManager.has(player, Effect.DRAGON_ADDS)) return;

        int t = ADD_TIMER.getOrDefault(dragon.getUUID(), 0) + 20;
        if (t < 20 * 20) {          // 每 20 秒一波
            ADD_TIMER.put(dragon.getUUID(), t);
            return;
        }
        ADD_TIMER.put(dragon.getUUID(), 0);

        for (int i = 0; i < 3; i++) {
            Endermite bug = EntityType.ENDERMITE.create(dragon.level());
            if (bug == null) continue;
            double dx = (dragon.getRandom().nextDouble() - 0.5) * 6;
            double dz = (dragon.getRandom().nextDouble() - 0.5) * 6;
            bug.moveTo(dragon.getX() + dx, dragon.getY() + 1, dragon.getZ() + dz,
                    dragon.getRandom().nextFloat() * 360f, 0f);
            bug.setTarget(player);
            dragon.level().addFreshEntity(bug);
        }
    }

    /** 水晶：数量翻倍 + 会重生 */
    @SubscribeEvent
    public static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        if (level.dimension() != net.minecraft.world.level.Level.END) return;
        if (level.getGameTime() % 20 != 0) return;

        Player player = null;
        for (Player p : level.players()) { player = p; break; }
        if (player == null) return;
        if (!RunManager.has(player, Effect.DRAGON_CRYSTAL)) return;

        // 找到所有已死亡的水晶位置太贵，改为：如果水晶数量 < 10，补一个
        var crystals = level.getEntitiesOfClass(EndCrystal.class,
                new net.minecraft.world.phys.AABB(-64, 0, -64, 64, 256, 64));
        int alive = 0;
        for (EndCrystal c : crystals) if (c.isAlive()) alive++;

        if (alive >= 10) return;

        int t = CRYSTAL_TIMER.getOrDefault(level.dimension().location(), 0) + 20;
        if (t < 20 * 30) {   // 每 30 秒补一根
            CRYSTAL_TIMER.put(level.dimension().location(), t);
            return;
        }
        CRYSTAL_TIMER.put(level.dimension().location(), 0);

        // 在末地传送门周围找一个空位
        BlockPos base = new BlockPos(0, 70, 0);
        for (int r = 0; r < 10; r++) {
            BlockPos pos = base.offset(r * 4 - 18, 0, r % 2 == 0 ? 4 : -4);
            if (!level.isEmptyBlock(pos)) continue;
            EndCrystal crystal = EntityType.END_CRYSTAL.create(level);
            if (crystal == null) continue;
            crystal.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0f, 0f);
            crystal.setBeamTarget(new BlockPos(0, 70, 0));
            level.addFreshEntity(crystal);
            break;
        }
    }
}
