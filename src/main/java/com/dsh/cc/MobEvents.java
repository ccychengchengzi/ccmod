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
 *
 * 关键：词条是在进入游戏之后才选的，已存在的怪必须能"补挂"属性，
 * 否则玩家选完词条后老怪一点变化都没有。见 ensureAttributes / invalidateAll。
 */
public final class MobEvents {

    public static final String ELITE_TAG = "cc_elite";
    public static final String AFFIX_TAG = "cc_affix";

    /** 已按当前词条算过属性的标记（存的是词条指纹，不是布尔值） */
    private static final String DONE_TAG = "cc_attr_stamp";

    /**
     * 当前词条指纹。词条变了、或发育期状态变了，指纹就变，怪物据此判断是否需要重算。
     *
     * 关键：发育期必须计入指纹！
     *   否则发育期内标记了一个"已应用"的值，发育期结束后指纹不变，
     *   怪物会永远跳过重算 —— 这正是"发育期过了词条仍不生效"的原因。
     */
    private static int stampOf(Player player) {
        if (player == null) return 0;
        RunManager.Run run = RunManager.get(player);

        int h = 17;
        h = h * 31 + (run.active ? 1 : 0);
        h = h * 31 + (GracePeriod.inGrace(player) ? 1 : 0);    // ← 发育期纳入指纹
        for (String id : run.ids) h = h * 31 + id.hashCode();

        // 保证不为 0：0 表示"从未计算"
        return (h == 0) ? 1 : h;
    }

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

    /**
     * 为"已经存在"的敌对生物补挂属性。
     *
     * 由 MobTickUnified 在怪物 tick 中调用（该事件已注册且稳定）。
     * 词条是进入游戏之后才选的，只在刷怪时施加会让老怪完全不响应；
     * 这里每只怪只做一次（cc_attr_done 标记），开销可控。
     */
    public static void ensureAttributes(Mob mob, Player player) {
        if (GracePeriod.inGrace(player)) return;

        // 词条指纹没变 = 已算过，跳过
        int stamp = stampOf(player);
        if (mob.getPersistentData().getInt(DONE_TAG) == stamp && stamp != 0) return;

        float oldMax = mob.getMaxHealth();
        float oldHp = mob.getHealth();

        applyAttributes(player, mob);
        applyElite(player, mob);
        applyHighPressure(player, mob);
        applyHunter(player, mob);

        mob.getPersistentData().putInt(DONE_TAG, stamp);

        // 生命上限变大时，按比例把血量也拉上去，避免"满血怪"看起来还是旧血量
        float newMax = mob.getMaxHealth();
        if (newMax > oldMax && oldHp > 0) {
            float ratio = oldHp / oldMax;
            mob.setHealth(Math.min(newMax, newMax * ratio));
        } else if (mob.getHealth() > newMax) {
            mob.setHealth(newMax);
        }
    }

    /**
     * 词条发生变化时调用：清掉所有怪的标记，
     * 让它们在下次 tick 时按新词条重新计算属性。
     */
    public static void invalidateAll(Player player) {
        if (player == null || player.level().isClientSide()) return;
        Level level = player.level();
        for (Mob mob : level.getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(128.0D))) {
            mob.getPersistentData().remove(DONE_TAG);
        }
    }

    // ======================= 增殖 =======================

    private static void applySwarm(Player player, Mob mob) {
        var c = RunManager.firstOf(player, Effect.SWARM);
        if (c == null) return;

        double extra = c.value() - 1.0;       // 0.15 / 0.50
        if (extra <= 0) return;
        if (RNG.nextDouble() >= extra) return;

        if (mob.getPersistentData().getBoolean("cc_swarm_copy")) return;

        var copy = mob.getType().create(mob.level());
        if (!(copy instanceof Mob copyMob)) return;

        copyMob.moveTo(mob.getX(), mob.getY(), mob.getZ(), mob.getYRot(), 0f);
        copyMob.getPersistentData().putBoolean("cc_swarm_copy", true);
        mob.level().addFreshEntity(copyMob);
    }

    // ======================= 属性 =======================

    /**
     * 重新计算并设置敌人属性修饰符。
     *
     * 做法：先把本模组加的所有修饰符移除，再按当前词条重新加。
     * 这样选/取消/换档位都能正确反映，不会叠加残留。
     */
    private static void applyAttributes(Player player, Mob mob) {
        // ---- 生命 ----
        double hpMul = RunManager.multiplier(player, Effect.ENEMY_HP);
        if (RunManager.has(player, Effect.ADV_HP_ATK)) hpMul *= 2.0;
        if (isElite(mob)) hpMul *= 1.5;
        setModifier(mob, Attributes.MAX_HEALTH, "ehp", hpMul - 1.0, false);

        // ---- 攻击 ----
        double atkMul = RunManager.multiplier(player, Effect.ENEMY_ATK);
        if (RunManager.has(player, Effect.ADV_HP_ATK)) atkMul *= 2.0;
        setModifier(mob, Attributes.ATTACK_DAMAGE, "eatk", atkMul - 1.0, false);

        // ---- 移速 ----
        double spdMul = RunManager.multiplier(player, Effect.ENEMY_SPD);
        setModifier(mob, Attributes.MOVEMENT_SPEED, "espd", spdMul - 1.0, false);

        // ---- 护甲（加法，用真实档位）----
        ContractRegistry.Contract armorC = RunManager.firstOf(player, Effect.ENEMY_ARMOR);
        double armorAdd = (armorC != null) ? armorC.value() : 0.0;
        setModifier(mob, Attributes.ARMOR, "earmor", armorAdd, true);
    }

    // ======================= 精英 =======================

    private static void applyElite(Player player, Mob mob) {
        var c = RunManager.firstOf(player, Effect.ELITE);
        if (c == null) {
            // 词条取消：清掉精英标记
            if (mob.getPersistentData().getBoolean(ELITE_TAG)) {
                mob.getPersistentData().putBoolean(ELITE_TAG, false);
                mob.setCustomName(null);
            }
            return;
        }
        if (isElite(mob)) return;
        if (RNG.nextDouble() >= c.value()) return;

        mob.getPersistentData().putBoolean(ELITE_TAG, true);
        mob.setCustomName(net.minecraft.network.chat.Component.literal(
                "\u00a7d[\u7cbe\u82f1] " + mob.getDisplayName().getString()));
        mob.setCustomNameVisible(true);
    }

    // ======================= 高压 =======================

    private static void applyHighPressure(Player player, Mob mob) {
        if (!RunManager.has(player, Effect.HIGH_PRESSURE)) {
            if (mob.getPersistentData().getInt(AFFIX_TAG) != 0) {
                mob.getPersistentData().putInt(AFFIX_TAG, 0);
            }
            return;
        }
        if (mob.getPersistentData().getInt(AFFIX_TAG) != 0) return;

        int kind = RNG.nextInt(3);
        mob.getPersistentData().putInt(AFFIX_TAG, kind + 1);
        //   1 = 烈焰（攻击带火）
        //   2 = 剧毒（攻击带毒）
        //   3 = 蛮力（击退加强）
    }

    // ======================= 猎手 =======================

    private static void applyHunter(Player player, Mob mob) {
        boolean hunter = RunManager.has(player, Effect.HUNTER);
        setModifier(mob, Attributes.FOLLOW_RANGE, "hunter", hunter ? 0.5 : 0.0, false);
    }

    // ======================= 工具 =======================

    /**
     * 设置（或移除）一个属性修饰符。
     * amount 为 0 时直接移除，避免残留修饰符叠加。
     */
    private static void setModifier(LivingEntity entity, Attribute attr, String tag,
                                    double amount, boolean additive) {
        AttributeInstance inst = entity.getAttribute(attr);
        if (inst == null) return;

        UUID id = UUID.nameUUIDFromBytes(("cc:" + tag).getBytes(StandardCharsets.UTF_8));
        AttributeModifier cur = inst.getModifier(id);

        if (Math.abs(amount) < 1e-9) {
            if (cur != null) inst.removeModifier(id);
            return;
        }
        if (cur != null) {
            if (Math.abs(cur.getAmount() - amount) < 1e-6
                    && cur.getOperation() == (additive ? AttributeModifier.Operation.ADDITION
                                                       : AttributeModifier.Operation.MULTIPLY_BASE)) {
                return;   // 已经是目标值
            }
            inst.removeModifier(id);
        }
        inst.addPermanentModifier(new AttributeModifier(id, "cc:" + tag, amount,
                additive ? AttributeModifier.Operation.ADDITION
                         : AttributeModifier.Operation.MULTIPLY_BASE));
    }

    public static boolean isElite(LivingEntity e) {
        return e.getPersistentData().getBoolean(ELITE_TAG);
    }

    public static int affix(LivingEntity e) {
        return e.getPersistentData().getInt(AFFIX_TAG);
    }
}
