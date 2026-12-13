package com.dsh.cc;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 合约注册表（42 条）。
 *
 * 分类：
 *   A 自身削弱（含多档系列：血肉 / 疲劳 / 中毒）
 *   B 敌人强化（含充血两档）
 *   C 环境与进程
 *   D 终局强化
 *   E 规则变更
 *   S 支援（负分，降低难度）
 */
public final class ContractRegistry {

    public enum Effect {
        // --- A 自身 ---
        FLESH, BLUNT, VULNERABLE, SLOW, MINE, HEAL, HUNGER,
        NAKED, BAN_CONSUME, RAW_ONLY, POISON_HIT,
        DURABILITY,
        ADAPT,
        SUPPRESS,
        // --- B 敌人 ---
        ENEMY_HP, ENEMY_ARMOR, ENEMY_ATK, ENEMY_SPD, SWARM, ELITE,
        HUNTER, HIGH_PRESSURE, REGEN, ANGER, BREAK_BLOCK,
        // --- C 环境 ---
        NIGHT, FOG, DARK, ORE, NO_ENCHANT, SEAL, TOUGH,
        // --- D 终局 ---
        DRAGON_HP, DRAGON_CRYSTAL, DRAGON_ADDS,
        // --- E 规则 ---
        HARDCORE,
        // --- S 支援（负分，降低难度）---
        SUP_FOOD, SUP_GEAR, SUP_NIGHTVISION, SUP_TORCH, SUP_REVIVE, SUP_DAY,
        // --- S 支援（第二批：战斗类）---
        SUP_BLADE, SUP_GUARD, SUP_HASTE, SUP_FORTITUDE,
        // --- A 进阶（0 分，同一组互斥）---
        ADV_HP_ATK, ADV_PLAYER,
        // --- X 扩展（||| 右侧，红色）---
        WEAK_BAG, SMALL_ZOMBIE, SNIPER, FATIGUE_WEAPON,
        DRAGON_REVIVE, SHIELD
    }

    public record Contract(String id, String name, int score, Effect effect, double value, String group) {
        public boolean isSupport() {
            return switch (effect) {
                case SUP_FOOD, SUP_GEAR, SUP_NIGHTVISION, SUP_TORCH, SUP_REVIVE, SUP_DAY,
                     SUP_BLADE, SUP_GUARD, SUP_HASTE, SUP_FORTITUDE -> true;
                default -> false;
            };
        }
    }

    private static final Map<String, Contract> BY_ID = new LinkedHashMap<>();

    private ContractRegistry() {}

    public static void init() {
        if (!BY_ID.isEmpty()) return;

        // ================= A 自身削弱 =================
        add("flesh1", "血肉之躯 I", 10, Effect.FLESH, 0.80, "flesh");
        add("flesh2", "血肉之躯 II", 20, Effect.FLESH, 0.60, "flesh");
        add("flesh3", "血肉之躯 III", 30, Effect.FLESH, 0.40, "flesh");

        add("blunt", "钝刃", 20, Effect.BLUNT, 0.70, null);
        add("vuln1", "破甲 I", 10, Effect.VULNERABLE, 1.10, "vuln");
        add("vuln2", "破甲 II", 20, Effect.VULNERABLE, 1.30, "vuln");
        add("slow", "迟缓", 10, Effect.SLOW, 0.75, null);

        add("mine1", "疲劳 I", 10, Effect.MINE, 0.80, "fatigue");
        add("mine2", "疲劳 II", 20, Effect.MINE, 0.60, "fatigue");
        add("mine3", "疲劳 III", 30, Effect.MINE, 0.40, "fatigue");

        add("noheal", "禁疗", 20, Effect.HEAL, 0.50, null);
        add("hunger1", "饥饿 I", 10, Effect.HUNGER, 1.15, "hunger");
        add("hunger2", "饥饿 II", 20, Effect.HUNGER, 1.30, "hunger");
        add("hunger3", "饥饿 III", 30, Effect.HUNGER, 1.50, "hunger");
        add("naked1", "赤裸 I", 10, Effect.NAKED, 1.00, "naked");
        add("naked2", "赤裸 II", 20, Effect.NAKED, 2.00, "naked");
        add("naked3", "赤裸 III", 30, Effect.NAKED, 3.00, "naked");
        add("banuse", "封禁", 20, Effect.BAN_CONSUME, 1.00, null);
        add("rawonly", "铁胃", 10, Effect.RAW_ONLY, 1.00, null);
        add("poison", "中毒", 20, Effect.POISON_HIT, 1.00, null);

        add("break1", "破损 I", 10, Effect.DURABILITY, 1.10, "wear");
        add("break2", "破损 II", 20, Effect.DURABILITY, 1.30, "wear");
        add("break3", "破损 III", 30, Effect.DURABILITY, 1.50, "wear");

        add("adapt1", "适应 I", 10, Effect.ADAPT, 0.10, "adapt");
        add("adapt2", "适应 II", 20, Effect.ADAPT, 0.25, "adapt");
        add("adapt3", "适应 III", 30, Effect.ADAPT, 0.50, "adapt");

        add("sup1", "压制 I", 10, Effect.SUPPRESS, 0.20, "suppress");
        add("sup2", "压制 II", 20, Effect.SUPPRESS, 0.30, "suppress");
        add("sup3", "压制 III", 30, Effect.SUPPRESS, 0.40, "suppress");

        // ================= B 敌人强化 =================
        add("ehp1", "精锐 I", 10, Effect.ENEMY_HP, 1.50, "ehp");
        add("ehp2", "精锐 II", 20, Effect.ENEMY_HP, 2.00, "ehp");
        add("ehp3", "精锐 III", 30, Effect.ENEMY_HP, 3.00, "ehp");
        add("earmor1", "重甲 I", 10, Effect.ENEMY_ARMOR, 4.00, "earmor");
        add("earmor2", "重甲 II", 20, Effect.ENEMY_ARMOR, 8.00, "earmor");
        add("eatk", "狂暴", 20, Effect.ENEMY_ATK, 1.50, null);
        add("espd", "疾行", 20, Effect.ENEMY_SPD, 1.30, null);
        add("swarm1", "增殖 I", 10, Effect.SWARM, 1.15, "swarm");
        add("swarm2", "增殖 II", 20, Effect.SWARM, 1.30, "swarm");
        add("swarm3", "增殖 III", 30, Effect.SWARM, 1.50, "swarm");
        add("highp", "高压", 20, Effect.HIGH_PRESSURE, 1.00, null);
        add("hunter", "猎手", 10, Effect.HUNTER, 1.50, null);
        add("elite1", "精英 I", 10, Effect.ELITE, 0.05, "elite");
        add("elite2", "精英 II", 20, Effect.ELITE, 0.10, "elite");
        add("elite3", "精英 III", 30, Effect.ELITE, 0.15, "elite");

        // 充血：脱战 N 秒后每秒回复 X% 最大生命（10 / 20 / 30 分三档）
        //   I   → 20 秒后 3%
        //   II  → 14 秒后 5%
        //   III → 10 秒后 10%
        add("regen1", "充血 I", 10, Effect.REGEN, 0.03, "regen");
        add("regen2", "充血 II", 20, Effect.REGEN, 0.05, "regen");
        add("regen3", "充血 III", 30, Effect.REGEN, 0.10, "regen");

        add("anger", "愤怒", 30, Effect.ANGER, 1.00, null);
        add("breakb", "爆破", 30, Effect.BREAK_BLOCK, 1.00, null);

        add("tough1", "坚忍 I", 10, Effect.TOUGH, 0.30, "tough");
        add("tough2", "坚忍 II", 20, Effect.TOUGH, 0.40, "tough");
        add("tough3", "坚忍 III", 30, Effect.TOUGH, 0.50, "tough");

        // ================= C 环境与进程 =================
        // 永夜四档：-3(白天+50%) / 1(夜晚+50%) / 2(夜晚+75%) / 3(永夜)

        add("night1", "入夜 I", 10, Effect.NIGHT, 0.25, "nighttime");
        add("night2", "入夜 II", 20, Effect.NIGHT, 0.45, "nighttime");
        add("night3", "永夜", 30, Effect.NIGHT, 1.00, "nighttime");
        add("fog", "迷雾", 10, Effect.FOG, 64.00, "fogdark");
        add("dark", "黑暗", 20, Effect.DARK, 32.00, "fogdark");
        add("ore", "贫瘠", 20, Effect.ORE, 0.50, null);
        add("noenc", "禁附", 20, Effect.NO_ENCHANT, 1.00, null);
        add("seal", "封印", 30, Effect.SEAL, 1.00, null);

        // ================= D 终局强化 =================
        add("dragon", "龙威", 20, Effect.DRAGON_HP, 1.50, null);
        add("crystal", "水晶", 20, Effect.DRAGON_CRYSTAL, 2.00, null);
        add("adds", "群龙", 30, Effect.DRAGON_ADDS, 1.00, null);

        // ================= E 规则变更 =================
        add("hardcore", "极限模式", 30, Effect.HARDCORE, 1.00, null);

        // ================= S 支援（负分） =================
        add("supfood", "前线补给", -10, Effect.SUP_FOOD, 16, "supfood");
        add("supgear", "工坊援助", -20, Effect.SUP_GEAR, 1, "supgear");
        add("supnight", "侦察支援", -10, Effect.SUP_NIGHTVISION, 1, "supnight");
        add("suptorch", "应急储备", -20, Effect.SUP_TORCH, 32, "suptorch");
        add("suprevive", "返魂之约", -30, Effect.SUP_REVIVE, 1, "suprevive");
        add("dayhelp", "白日", -30, Effect.SUP_DAY, 1, "nighttime");

        // ======================= S 支援（第二批：战斗类）=======================
        // 利剑：自身攻击 +200%（value = 3.0，即最终攻击 = 原值 × 3）
        add("supblade", "利剑", -30, Effect.SUP_BLADE, 3.00, "supblade");
        // 防护：护甲 +20，受到伤害 -50%
        add("supguard", "防护", -30, Effect.SUP_GUARD, 0.50, "supguard");
        // 疾速：移速 +100%（×2），且免疫掉落伤害
        add("suphaste", "疾速", -30, Effect.SUP_HASTE, 2.00, "suphaste");
        // 坚忍：生命 <50% 时按血量比例获得最高 30% 免伤（越低免伤越高）
        add("supfort", "坚忍", -20, Effect.SUP_FORTITUDE, 0.30, "supfort");

    // ======================= A 进阶（0 分，不计入风险分）=======================
    add("adv1", "进阶 I", 0, Effect.ADV_HP_ATK, 2.00, "adv");
    add("adv2", "进阶 II", 0, Effect.ADV_PLAYER, 0.50, "adv");

    // ======================= X 扩展（0 分，||| 右侧）=======================
    add("weakbag1", "肌无力 I", 20, Effect.WEAK_BAG, 1, "np_weakbag");
    add("weakbag2", "肌无力 II", 30, Effect.WEAK_BAG, 2, "np_weakbag");
    add("smallzombie", "缩小", 30, Effect.SMALL_ZOMBIE, 1.50, "np_smallzombie");
    add("sniper", "神射手", 20, Effect.SNIPER, 2.00, "np_sniper");
    add("fatiguew", "乏力", 30, Effect.FATIGUE_WEAPON, 3.00, "np_fatiguew");
    add("drevive", "复活", 50, Effect.DRAGON_REVIVE, 1.00, "np_drevive");
    add("shield1", "护盾 I", 20, Effect.SHIELD, 5.00, "npshield");
    add("shield2", "护盾 II", 30, Effect.SHIELD, 10.00, "npshield");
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

    /**
     * 理论最高风险分（互斥组各取最高档，不含支援负分）。
     *
     * 注意：原始可选项总和超过 SCORE_CAP(980)，实际游戏中被封顶在 980。
     * 这里返回封顶后的值，UI 的进度条 / 难度判定都应该用这个。
     */
    public static int maxScore() {
        Map<String, Integer> groupMax = new LinkedHashMap<>();
        int sum = 0;
        for (Contract c : BY_ID.values()) {
            if (c.isSupport()) continue;
            if (c.group() != null) {
                groupMax.merge(c.group(), c.score(), Math::max);
            } else {
                sum += c.score();
            }
        }
        for (int v : groupMax.values()) sum += v;
        return Math.min(sum, SCORE_CAP);
    }

    /** 未封顶的原始理论总分（用于调试/展示"可选总量"） */
    public static int rawMaxScore() {
        Map<String, Integer> groupMax = new LinkedHashMap<>();
        int sum = 0;
        for (Contract c : BY_ID.values()) {
            if (c.isSupport()) continue;
            if (c.group() != null) {
                groupMax.merge(c.group(), c.score(), Math::max);
            } else {
                sum += c.score();
            }
        }
        for (int v : groupMax.values()) sum += v;
        return sum;
    }

    // =====================================================================
    // 分数上限与进阶解锁规则
    // =====================================================================

    /**
     * 风险分上限（**只算主词条**：互斥组 + 单档）。
     *
     * 新约词条是"额外加分"，不占用这 980 的额度。
     * 主词条理论最高 = 850，所以正常玩法不会撞上限；
     * 但玩家如果用支援扣分换更多选项，也可能接近。
     */
    public static final int SCORE_CAP = 980;

    /** 解锁进阶系统的门槛：主词条风险分达到后，进阶才可选 */
    public static final int ADV_UNLOCK_SCORE = 520;

    /** 是否为主词条（互斥组 + 单档，不含支援/进阶/新约） */
    public static boolean isMainContract(Effect e) {
        return !isSupportEffect(e) && !isAdv(e) && !isNewPact(e);
    }

    /**
     * 检查"再选一个词条"后是否会超上限。
     *
     * 规则：
     *   - 正分词条（任何类型，含新约）：加上后总分不能超过 SCORE_CAP
     *   - 负分词条（支援）：永远允许，因为它只会降低总分
     *
     * @param selectedIds 当前已选
     * @param c           准备加入的词条
     * @return 加入后的总分；超过上限时返回 -1
     */
    public static int scoreAfterAdd(Collection<String> selectedIds, Contract c) {
        int total = 0;
        for (String id : selectedIds) {
            Contract x = BY_ID.get(id);
            if (x != null) total += x.score();
        }
        int after = total + c.score();
        // 正分才会触碰上限；负分（支援）随便选
        if (c.score() > 0 && after > SCORE_CAP) return -1;
        return after;
    }

    /** 支援类效果 */
    private static boolean isSupportEffect(Effect e) {
        return switch (e) {
            case SUP_FOOD, SUP_GEAR, SUP_NIGHTVISION, SUP_TORCH, SUP_REVIVE, SUP_DAY,
                 SUP_BLADE, SUP_GUARD, SUP_HASTE, SUP_FORTITUDE -> true;
            default -> false;
        };
    }

    /**
     * 计算一组已选 id 里"主词条"的分数（用于 980 上限与 520 解锁判断）。
     * 支援的负分不参与（否则玩家可以靠扣分规避上限）。
     */
    public static int mainScore(Collection<String> ids) {
        int s = 0;
        for (String id : ids) {
            Contract c = BY_ID.get(id);
            if (c != null && isMainContract(c.effect())) s += c.score();
        }
        return s;
    }

    /**
     * 进阶是否已解锁（主词条分数 >= 520）。
     */
    public static boolean advUnlocked(int mainScore) {
        return mainScore >= ADV_UNLOCK_SCORE;
    }

    /**
     * 新约（扩展）词条是否已解锁。
     *
     * 规则：进阶系统里**任意选一个**进阶词条（进阶 I 或 进阶 II），就开放新约。
     * （进阶 I / II 是互斥组，只能选其一）
     */
    public static boolean newPactUnlocked(Collection<String> selectedIds) {
        for (String id : selectedIds) {
            Contract c = BY_ID.get(id);
            if (c != null && isAdv(c.effect())) return true;
        }
        return false;
    }

    /** 新约词条的可选最高分（互斥组各取最高档） */
    public static int newPactMaxScore() {
        Map<String, Integer> groupMax = new LinkedHashMap<>();
        int sum = 0;
        for (Contract c : BY_ID.values()) {
            if (!isNewPact(c.effect())) continue;
            if (c.group() != null) {
                groupMax.merge(c.group(), c.score(), Math::max);
            } else {
                sum += c.score();
            }
        }
        for (int v : groupMax.values()) sum += v;
        return sum;
    }

    /** 是否是"进阶系统"词条（ADV_*） */
    public static boolean isAdv(Effect e) {
        return e == Effect.ADV_HP_ATK || e == Effect.ADV_PLAYER;
    }

    /** 是否是"新约"词条（扩展词条里除进阶以外的部分） */
    public static boolean isNewPact(Effect e) {
        return switch (e) {
            case WEAK_BAG, SMALL_ZOMBIE, SNIPER, FATIGUE_WEAPON,
                 DRAGON_REVIVE, SHIELD -> true;
            default -> false;
        };
    }

    /** 合约数量 */
    public static int size() { return BY_ID.size(); }
}
