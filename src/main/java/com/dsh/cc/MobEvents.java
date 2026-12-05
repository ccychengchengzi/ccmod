package com.dsh.cc;

import com.dsh.cc.ContractRegistry.Effect;
import net.minecraft.core.Holder;
import net.minecraft.nbt.CompoundTag;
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
 * 敌人强化：
 *  - 精锐 / 重甲 / 狂暴 / 疾行
 *  - 猎手（索敌范围）
 *  - 高压（随机词缀：着火/中毒/击退）
 *  - 精英（10% 概率，生命 ×1.5 + 特殊标记）
 *  - 愤怒（中立生物转敌对）
 */
public final class MobEvents {

    /** 精英标记的 NBT key */
    public static final String ELITE_TAG = "cc_elite";

    private static final Random RNG = new Random();

    private MobEvents() {}

    @SubscribeEvent
    public static void onFinalizeSpawn(MobSpawnEvent.FinalizeSpawn event) {
        Mob mob = event.getEntity();
        Level level = event.getLevel().getLevel();
        Player nearest = level.getNearestPlayer(mob, 128.0D);
        if (nearest == null) return;

        // 只有敌对生物吃强化（愤怒会让中立转敌对，另行处理）
        boolean isHostile = mob instanceof Enemy;
        if (!isHostile) {
            handleAnger(nearest, mob);
            return;
        }

        applyAttributes(nearest, mob);
        applyElite(nearest, mob);
        applyHighPressure(nearest, mob);
        applyHunter(nearest, mob);
    }

    // ======================= 属性 =======================

    private static void applyAttributes(Player player, Mob mob) {
        double hp = RunManager.multiplier(player, Effect.ENEMY_HP);
        if (hp != 1.0) add(mob, Attributes.MAX_HEALTH, "ehp", hp - 1.0);

        double atk = RunManager.multiplier(player, Effect.ENEMY_ATK);
        if (atk != 1.0) add(mob, Attributes.ATTACK_DAMAGE, "eatk", atk - 1.0);

        double spd = RunManager.multiplier(player, Effect.ENEMY_SPD);
        if (spd != 1.0) add(mob, Attributes.MOVEMENT_SPEED, "espd", spd - 1.0);

        if (RunManager.has(player, Effect.ENEMY_ARMOR)) {
            add(mob, Attributes.ARMOR, "earmor", 8.0);
        }

        if (hp != 1.0) mob.setHealth(mob.getMaxHealth());
    }

    // ======================= 精英 =======================

    private static void applyElite(Player player, Mob mob) {
        if (!RunManager.has(player, Effect.ELITE)) return;

        ContractRegistry.Contract c = RunManager.firstOf(player, Effect.ELITE);
        double chance = c != null ? c.value() : 0.10;
        if (RNG.nextDouble() >= chance) return;

        // 生命 ×1.5
        add(mob, Attributes.MAX_HEALTH, "elite_hp", 0.5);
        mob.setHealth(mob.getMaxHealth());

        // 标记 + 名字变色
        mob.getPersistentData().putBoolean(ELITE_TAG, true);
        mob.setCustomName(net.minecraft.network.chat.Component.literal(
                "§d[精英] " + mob.getDisplayName().getString()));
        mob.setCustomNameVisible(true);
    }

    // ======================= 高压（随机词缀） =======================

    private static void applyHighPressure(Player player, Mob mob) {
        if (!RunManager.has(player, Effect.HIGH_PRESSURE)) return;

        int kind = RNG.nextInt(3);
        switch (kind) {
            case 0 -> {  // 着火
                mob.getPersistentData().putInt("cc_affix", 1);
                mob.setRemainingFireTicks(20 * 3);
            }
            case 1 -> {  // 中毒
                mob.getPersistentData().putInt("cc_affix", 2);
                mob.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                        net.minecraft.world.effect.MobEffects.POISON, 200, 0, false, false));
            }
            default -> {  // 击退（靠额外击退抗性反着用，这里只标记，由攻击事件处理）
                mob.getPersistentData().putInt("cc_affix", 3);
            }
        }
    }

    // ======================= 猎手 =======================

    private static void applyHunter(Player player, Mob mob) {
        if (!RunManager.has(player, Effect.HUNTER)) return;
        // 索敌范围通过 FOLLOW_RANGE 提升
        add(mob, Attributes.FOLLOW_RANGE, "hunter", 0.5);
    }

    // ======================= 愤怒 =======================

    private static void handleAnger(Player player, Mob mob) {
        if (!RunManager.has(player, Effect.ANGER)) return;
        if (mob.getPersistentData().getBoolean("cc_angered")) return;

        // 让中立/友方生物把玩家当目标
        mob.getPersistentData().putBoolean("cc_angered", true);
        try {
            if (mob instanceof net.minecraft.world.entity.NeutralMob neutral) {
                neutral.setPersistentAngerTarget(player.getUUID());
                neutral.startPersistentAngerTimer();
            }
            mob.setTarget(player);
        } catch (Throwable ignored) {
        }
    }

    // ======================= 工具 =======================

    private static void add(LivingEntity entity, Holder<Attribute> attr, String tag, double amount) {
        AttributeInstance inst = entity.getAttribute(attr);
        if (inst == null) return;
        UUID id = UUID.nameUUIDFromBytes(("cc:" + tag).getBytes(StandardCharsets.UTF_8));
        AttributeModifier mod = new AttributeModifier(id, "cc:" + tag, amount,
                AttributeModifier.Operation.MULTIPLY_BASE);
        if (!inst.hasModifier(mod)) inst.addPermanentModifier(mod);
    }

    public static boolean isElite(LivingEntity e) {
        return e.getPersistentData().getBoolean(ELITE_TAG);
    }
}
