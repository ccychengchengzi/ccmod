package com.dsh.cc;

import com.dsh.cc.ContractRegistry.Contract;
import com.dsh.cc.ContractRegistry.Effect;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingHurtEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 适应：敌人对某一类伤害的抗性会随受击次数累积
 * （每受一次该类伤害 +5%，上限由档位决定 10% / 25% / 50%）。
 *
 * 核心机制（本次重写）：
 *   当某一类抗性**叠满**后，敌人受到**其他类型**的伤害时会被额外放大：
 *     适应 I   (cap 10%)：其他类型伤害 ×2.00   (+100%)
 *     适应 II  (cap 25%)：其他类型伤害 ×2.50   (+150%)
 *     适应 III (cap 50%)：其他类型伤害 ×2.75   (+175%)
 *
 *   例：一直用剑砍（近战抗性叠满）→ 敌人对近战免疫 50%，
 *       但此时用爆炸/弓箭/毒药打它，伤害反而会 +175%。
 *       逼玩家"轮换输出手段"而不是一直用同一种武器。
 *
 * 三类独立累积：
 *   MELEE   近战（剑/斧/空手等直接攻击）
 *   RANGED  远程（箭/三叉戟/投掷物）
 *   MAGIC   魔法/环境（药水/龙息/爆炸/火焰/中毒等非生物直接攻击）
 */
public final class AdaptEvents {

    public enum Cat { MELEE, RANGED, MAGIC }

    private static final String[] NAMES = {"近战", "远程", "魔法"};

    /** 敌人 → 各类抗性（0.0 ~ cap） */
    private static final Map<UUID, Map<Cat, Double>> STACK = new HashMap<>();

    /** 每受击一次累积的抗性量 */
    private static final double STEP = 0.05;

    private AdaptEvents() {}

    @SubscribeEvent
    public static void onHurt(LivingHurtEvent event) {
        if (!(event.getEntity() instanceof Mob mob)) return;
        if (!(mob instanceof Enemy)) return;
        if (mob.level().isClientSide()) return;

        Player player = mob.level().getNearestPlayer(mob, 64);
        if (player == null) return;

        Contract c = RunManager.firstOf(player, Effect.ADAPT);
        if (c == null) {
            STACK.remove(mob.getUUID());
            return;
        }

        double cap = c.value();
        // 额外伤害倍率：I(+100%) / II(+150%) / III(+175%)
        double otherBonus = adaptBonus(cap);

        Cat cat = classify(event.getSource());
        Map<Cat, Double> map = STACK.computeIfAbsent(mob.getUUID(), k -> new HashMap<>());

        // ---- 1) 先看是否有"其他类"已叠满 → 本类伤害被放大 ----
        Cat maxedOther = null;
        for (Cat other : Cat.values()) {
            if (other == cat) continue;
            if (map.getOrDefault(other, 0.0) >= cap - 1e-6) {
                maxedOther = other;
                break;
            }
        }
        if (maxedOther != null && otherBonus > 1.0) {
            event.setAmount((float) (event.getAmount() * otherBonus));
        }

        // ---- 2) 按本类当前抗性减免伤害 ----
        double cur = map.getOrDefault(cat, 0.0);
        if (cur > 0) {
            event.setAmount((float) (event.getAmount() * (1.0 - cur)));
        }

        // ---- 3) 本类抗性 +5%（封顶）----
        double next = Math.min(cap, cur + STEP);
        map.put(cat, next);

        // 刚叠满时提示一次
        if (next >= cap && cur < cap) {
            player.displayClientMessage(net.minecraft.network.chat.Component.literal(
                    "§8[适应] 该敌人" + NAMES[cat.ordinal()] + "抗性已满 "
                            + Math.round(cap * 100) + "% · 换其他手段可造成 +"
                            + Math.round((otherBonus - 1.0) * 100) + "% 伤害"), true);
        }
    }

    /**
     * 某类抗性叠满后，其他类型伤害的倍率。
     *   cap 0.10 → ×2.00  (+100%)
     *   cap 0.25 → ×2.50  (+150%)
     *   cap 0.50 → ×2.75  (+175%)
     */
    public static double adaptBonus(double cap) {
        if (cap >= 0.50) return 2.75;
        if (cap >= 0.25) return 2.50;
        return 2.00;
    }

    private static Cat classify(DamageSource src) {
        var direct = src.getDirectEntity();

        // 箭 / 投掷物 → 远程
        if (direct instanceof AbstractArrow) return Cat.RANGED;
        if (direct instanceof Projectile) return Cat.RANGED;

        // 有直接攻击者实体 → 近战
        var owner = src.getEntity();
        if (owner instanceof net.minecraft.world.entity.LivingEntity) return Cat.MELEE;

        // 火焰 / 爆炸 / 药水 / 中毒 / 摔落等 → 魔法/环境
        return Cat.MAGIC;
    }

    /** 清理已死敌人的数据（防止内存增长） */
    public static void cleanup() {
        if (STACK.size() > 2000) STACK.clear();
    }
}
