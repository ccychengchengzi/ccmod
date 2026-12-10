package com.dsh.cc;

import com.dsh.cc.ContractRegistry.Effect;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.MobSpawnEvent;

import java.nio.charset.StandardCharsets;
import java.util.Random;
import java.util.UUID;

/**
 * 敌人强化（只作用于敌对生物）。
 *
 * 精锐 ENEMY_HP       倍率（1.5 / 2.0 / 3.0）
 * 狂暴 ENEMY_ATK      倍率 1.5
 * 疾行 ENEMY_SPD      倍率 1.3
 * 重甲 ENEMY_ARMOR    加法（+4 / +8）
 * 精英 ELITE          概率出现，额外 ×1.5 生命
 * 高压 HIGH_PRESSURE  随机词缀
 * 猎手 HUNTER         索敌 +50%
 */
public final class MobEvents {

    public static final String ELITE_TAG = "cc_elite";
    public static final String AFFIX_TAG = "cc_affix";

    private static final Random RNG = new Random();

    private MobEvents() {}

    @SubscribeEvent
    public static void onFinalizeSpawn(MobSpawnEvent.FinalizeSpawn event) {
        Mob mob = event.getEntity();
        if (mob.level().isClientSide()) return;
        if (!(mob instanceof Enemy)) return;

        Level level = event.getLevel().getLevel();
        Player nearest = level.getNearestPlayer(mob, 128.0D);
        if (nearest == null) return;

        applyAttributes(nearest, mob);
        applyElite(nearest, mob);
        applyHighPressure(nearest, mob);
        applyHunter(nearest, mob);

        mob.setHealth(mob.getMaxHealth());

        // 护盾
        ExtendedEvents.applyShield(mob, nearest);

        applySwarm(nearest, mob);
    }

    // ======================= 增殖 =======================

    /**
     * 增殖：刷怪时额外生成同类型副本。
     *   I  1.15 倍 → 15% 概率多 1 只
     *   III 1.50 倍 → 50% 概率多 1 只
     */
    private static void applySwarm(Player player, Mob mob) {
        var c = RunManager.firstOf(player, Effect.SWARM);
        if (c == null) return;

        double extra = c.value() - 1.0;       // 0.15 / 0.50
        if (extra <= 0) return;
        if (RNG.nextDouble() >= extra) return;

        // 已复制过的标记，防止连锁复制
        if (mob.getPersistentData().getBoolean("cc_swarm_copy")) return;

        var copy = mob.getType().create(mob.level());
        if (!(copy instanceof Mob copyMob)) return;

        copyMob.moveTo(mob.getX(), mob.getY(), mob.getZ(), mob.getYRot(), 0f);
        copyMob.getPersistentData().putBoolean("cc_swarm_copy", true);
        mob.level().addFreshEntity(copyMob);
    }

    // ======================= 属性 =======================

    private static void applyAttributes(Player player, Mob mob) {
        double hp = RunManager.multiplier(player, Effect.ENEMY_HP);
        if (hp != 1.0) add(mob, Attributes.MAX_HEALTH, "ehp", hp - 1.0, false);

        double atk = RunManager.multiplier(player, Effect.ENEMY_ATK);
        if (atk != 1.0) add(mob, Attributes.ATTACK_DAMAGE, "eatk", atk - 1.0, false);

        double spd = RunManager.multiplier(player, Effect.ENEMY_SPD);
        if (spd != 1.0) add(mob, Attributes.MOVEMENT_SPEED, "espd", spd - 1.0, false);

        // 重甲：加法 +4 / +8（用档位 value）
        var armorC = RunManager.firstOf(player, Effect.ENEMY_ARMOR);
        if (armorC != null) {
            add(mob, Attributes.ARMOR, "earmor", armorC.value(), true);
        }

        // 进阶 I：敌方血量 +100%、攻击 +100%
        if (RunManager.has(player, Effect.ADV_HP_ATK)) {
            add(mob, Attributes.MAX_HEALTH, "adv_hp", 1.0, false);
            add(mob, Attributes.ATTACK_DAMAGE, "adv_atk", 1.0, false);
        }
    }

    // ======================= 精英 =======================

    private static void applyElite(Player player, Mob mob) {
        var c = RunManager.firstOf(player, Effect.ELITE);
        if (c == null) return;
        if (RNG.nextDouble() >= c.value()) return;

        add(mob, Attributes.MAX_HEALTH, "elite_hp", 0.5, false);

        mob.getPersistentData().putBoolean(ELITE_TAG, true);
        mob.setCustomName(net.minecraft.network.chat.Component.literal(
                "§d[精英] " + mob.getDisplayName().getString()));
        mob.setCustomNameVisible(true);
    }

    // ======================= 高压 =======================

    private static void applyHighPressure(Player player, Mob mob) {
        if (!RunManager.has(player, Effect.HIGH_PRESSURE)) return;

        int kind = RNG.nextInt(3);
        mob.getPersistentData().putInt(AFFIX_TAG, kind + 1);

        // 词缀只做标记，实际效果在 MobTickUnified / 攻击事件里处理
        //   1 = 烈焰（攻击带火）
        //   2 = 剧毒（攻击带毒）
        //   3 = 蛮力（击退加强）
    }

    // ======================= 猎手 =======================

    private static void applyHunter(Player player, Mob mob) {
        if (!RunManager.has(player, Effect.HUNTER)) return;
        add(mob, Attributes.FOLLOW_RANGE, "hunter", 0.5, false);
    }

    // ======================= 工具 =======================

    private static void add(LivingEntity entity, Attribute attr, String tag,
                           double amount, boolean additive) {
        AttributeInstance inst = entity.getAttribute(attr);
        if (inst == null) return;
        UUID id = UUID.nameUUIDFromBytes(("cc:" + tag).getBytes(StandardCharsets.UTF_8));
        AttributeModifier mod = new AttributeModifier(id, "cc:" + tag, amount,
                additive ? AttributeModifier.Operation.ADDITION
                         : AttributeModifier.Operation.MULTIPLY_BASE);
        if (inst.getModifier(id) == null) inst.addPermanentModifier(mod);
    }

    public static boolean isElite(LivingEntity e) {
        return e.getPersistentData().getBoolean(ELITE_TAG);
    }

    public static int affix(LivingEntity e) {
        return e.getPersistentData().getInt(AFFIX_TAG);
    }
}
