package com.dsh.cc;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 合约注册表。
 * 阶段 1 先在代码里写死，阶段 4 换成 JSON 加载。
 */
public final class ContractRegistry {

    public enum Effect {
        FLESH,        // 最大生命 * value
        BLUNT,        // 造成伤害 * value
        VULNERABLE,   // 受到伤害 * value
        SLOW,         // 移速 * value
        MINE,         // 挖掘速度 * value
        HEAL,         // 治疗量 * value
        HUNGER,       // 饥饿消耗 * value
        NAKED,        // 禁止穿甲
        BAN_CONSUME,  // 禁止金苹果/药水
        RAW_ONLY,     // 只能吃生食
        POISON_HIT,   // 受伤中毒
        ENEMY_HP,     // 敌人生命 * value
        ENEMY_ARMOR,  // 敌人护甲 + value
        ENEMY_ATK,    // 敌人攻击 * value
        ENEMY_SPD,    // 敌人移速 * value
        SWARM,        // 刷新量 * value
        ELITE,        // 精英概率 value
        REGEN,        // 脱战回血：每秒 value
        ANGER,        // 中立转敌对
        BREAK_BLOCK,  // 拆方块
        NIGHT,        // 永夜
        FOG,          // 视野
        DARK,         // 暗角
        ORE,          // 矿物掉落 * value
        NO_ENCHANT,   // 禁附魔
        SEAL,         // 下界封印
        DRAGON_HP,    // 龙生命 * value
        DRAGON_CRYSTAL,
        DRAGON_ADDS,
        HARDCORE      // 一命
    }

    public record Contract(String id, String name, int score, Effect effect, double value, String group) {}

    private static final Map<String, Contract> BY_ID = new LinkedHashMap<>();

    private ContractRegistry() {}

    public static void init() {
        if (!BY_ID.isEmpty()) return;

        // ---- A. 自身削弱 ----
        add("flesh1", "血肉之躯 I",  1, Effect.FLESH, 0.80, "flesh");
        add("flesh2", "血肉之躯 II", 2, Effect.FLESH, 0.60, "flesh");
        add("flesh3", "血肉之躯 III",3, Effect.FLESH, 0.40, "flesh");
        add("blunt",  "钝刃",        2, Effect.BLUNT, 0.70, null);
        add("vuln",   "破甲",        2, Effect.VULNERABLE, 1.30, null);
        add("slow",   "迟缓",        1, Effect.SLOW, 0.75, null);
        add("mine1",  "疲劳 I",      1, Effect.MINE, 0.80, "fatigue");
        add("mine2",  "疲劳 II",     2, Effect.MINE, 0.60, "fatigue");
        add("mine3",  "疲劳 III",    3, Effect.MINE, 0.40, "fatigue");
        add("noheal", "禁疗",        2, Effect.HEAL, 0.50, null);
        add("hunger", "空腹",        1, Effect.HUNGER, 3.00, null);
        add("naked",  "赤裸",        3, Effect.NAKED, 1.00, null);
        add("banuse", "封禁",        2, Effect.BAN_CONSUME, 1.00, null);
        add("rawonly","铁胃",        1, Effect.RAW_ONLY, 1.00, null);
        add("poison", "中毒",        2, Effect.POISON_HIT, 1.00, null);

        // ---- B. 敌人强化（阶段 2 生效）----
        add("ehp",    "精锐",        1, Effect.ENEMY_HP, 1.50, null);
        add("earmor", "重甲",        2, Effect.ENEMY_ARMOR, 8.00, null);
        add("eatk",   "狂暴",        2, Effect.ENEMY_ATK, 1.50, null);
        add("espd",   "疾行",        2, Effect.ENEMY_SPD, 1.30, null);
        add("swarm",  "增殖",        3, Effect.SWARM, 1.50, null);
        add("elite",  "精英",        3, Effect.ELITE, 0.10, null);

        // ---- C. 环境（阶段 2）----
        add("night",  "永夜",        3, Effect.NIGHT, 1.00, null);
        add("fog",    "迷雾",        1, Effect.FOG, 8.00, null);
        add("ore",    "贫瘠",        2, Effect.ORE, 0.50, null);
        add("noenc",  "禁附",        2, Effect.NO_ENCHANT, 1.00, null);

        // ---- D. 终局（阶段 3）----
        add("dragon", "龙威",        2, Effect.DRAGON_HP, 1.50, null);

        // ---- E. 规则 ----
        add("hardcore", "极限模式",  3, Effect.HARDCORE, 1.00, "immortal");
    }

    private static void add(String id, String name, int score, Effect effect, double value, String group) {
        BY_ID.put(id, new Contract(id, name, score, effect, value, group));
    }

    public static Contract byId(String id) { return BY_ID.get(id); }

    public static Collection<Contract> all() { return BY_ID.values(); }

    public static List<Contract> byEffect(Effect e) {
        List<Contract> out = new ArrayList<>();
        for (Contract c : BY_ID.values()) if (c.effect() == e) out.add(c);
        return out;
    }
}
