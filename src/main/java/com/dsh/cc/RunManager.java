package com.dsh.cc;

import com.dsh.cc.ContractRegistry.Contract;
import com.dsh.cc.ContractRegistry.Effect;

import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 行动状态管理。
 *
 * Phase 1（内存态）：重启游戏会丢失，阶段 2 换 SavedData。
 */
public final class RunManager {

    public static final class Run {
        public final Set<String> ids = new LinkedHashSet<>();
        public boolean active = false;
        public int deaths = 0;
        /** 支援补给是否已发放（防止重复给物品） */
        public boolean suppliesGranted = false;
        /** 复活支援是否已用掉 */
        public boolean reviveUsed = false;

        public int score() {
            int s = 0;
            for (String id : ids) {
                Contract c = ContractRegistry.byId(id);
                if (c != null) s += c.score();
            }
            return s;
        }
    }

    private static final Map<String, Run> RUNS = new HashMap<>();

    private RunManager() {}

    /** 存档隔离：key = 存档hash + 玩家UUID */
    private static String keyOf(Player p) {
        String world = "unknown";
        try {
            var sl = p.level().getServer();
            if (sl != null) {
                world = sl.getWorldData().getLevelName() + "@" + sl.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT);
            } else {
                world = String.valueOf(p.level().dimension().location());
            }
        } catch (Throwable ignored) {
        }
        return world.hashCode() + ":" + p.getUUID();
    }

    public static Run get(Player p) {
        return RUNS.computeIfAbsent(keyOf(p), k -> new Run());
    }

    /** 供客户端镜像使用的空 Run 实例（不进入 RUNS，避免污染服务端状态） */
    public static Run getViewInstance() {
        return new Run();
    }

    /** 存档标识（同存档内所有玩家相同），供 RunStats 使用 */
    public static int worldKey(Player p) {
        String w = "unknown";
        try {
            var srv = p.level().getServer();
            if (srv != null) {
                w = srv.getWorldData().getLevelName()
                        + "@" + srv.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT);
            } else {
                w = String.valueOf(p.level().dimension().location());
            }
        } catch (Throwable ignored) {
        }
        return w.hashCode();
    }

    /** 切换存档时清空（由 PlayerEvents 调用） */
    public static void resetAll() {
        RUNS.clear();
    }

    // ======================= 选择 / 清空 =======================

    public static String select(Player p, String id) {
        Run run = get(p);
        Contract c = ContractRegistry.byId(id);
        if (c == null) return "没有这个合约：" + id;
        if (run.ids.contains(id)) return "已经选过了：" + c.name();
        if (c.group() != null) {
            for (String other : run.ids) {
                Contract o = ContractRegistry.byId(other);
                if (o != null && c.group().equals(o.group())) {
                    return "与「" + o.name() + "」互斥，先取消它";
                }
            }
        }
        run.ids.add(id);
        apply(p, c);
        return null;
    }

    public static void clear(Player p) {
        Run run = get(p);
        for (String id : run.ids) {
            Contract c = ContractRegistry.byId(id);
            if (c != null) remove(p, c);
        }
        run.ids.clear();
        run.active = false;
        run.deaths = 0;
        run.suppliesGranted = false;
        run.reviveUsed = false;

        syncToClient(p);
    }

    public static void reapply(Player p) {
        // 发育期内不应用
        if (GracePeriod.inGrace(p)) return;

        for (String id : get(p).ids) {
            Contract c = ContractRegistry.byId(id);
            if (c != null) apply(p, c);
        }

        // 玩家词条变了：让附近怪物按新词条重新计算属性
        MobEvents.invalidateAll(p);

        // 关键：把最新的词条推给客户端，否则客户端 UI 永远读不到
        syncToClient(p);
    }

    /**
     * 把当前词条状态同步到该玩家的客户端。
     *
     * 客户端与服务端的 RUNS key 不同，客户端自己维护一份镜像（ClientRunState），
     * 所有客户端 UI / 渲染读那份。
     */
    public static void syncToClient(Player p) {
        if (p.level().isClientSide()) return;
        if (!(p instanceof net.minecraft.server.level.ServerPlayer sp)) return;

        Run run = get(p);
        com.dsh.cc.network.ContractSyncMessage.sendTo(sp, run.ids, run.active,
                GracePeriod.inGrace(p) ? GracePeriod.remainingSeconds(p) : 0);
    }

    // ======================= 属性修饰符 =======================

    private static UUID uuidOf(String contractId) {
        return UUID.nameUUIDFromBytes(("cc:" + contractId).getBytes(StandardCharsets.UTF_8));
    }

    private static void apply(Player p, Contract c) {
        // 发育期内、或还没开始行动时不应用任何效果
        if (GracePeriod.inGrace(p)) return;
        if (!get(p).active) return;

        switch (c.effect()) {
            case FLESH -> addMod(p, Attributes.MAX_HEALTH, c, c.value() - 1.0);
            case BLUNT -> addMod(p, Attributes.ATTACK_DAMAGE, c, c.value() - 1.0);
            case SLOW -> addMod(p, Attributes.MOVEMENT_SPEED, c, c.value() - 1.0);
            // ---- 支援（第二批）----
            case SUP_BLADE -> addMod(p, Attributes.ATTACK_DAMAGE, c, c.value() - 1.0);      // ×3 攻击
            case SUP_GUARD -> addArmor(p, c, 20.0);                                          // +20 护甲
            case SUP_HASTE -> addMod(p, Attributes.MOVEMENT_SPEED, c, c.value() - 1.0);      // ×2 移速
            // 以下效果由事件或 tick 处理，这里只处理需要补血/补物品的
            case SUP_FOOD -> grantFood(p, c);
            case SUP_GEAR -> grantGear(p);
            case SUP_TORCH -> grantTorch(p, c);
            case SUP_NIGHTVISION -> grantNightVision(p);
            case ADV_PLAYER -> addMod(p, Attributes.MAX_HEALTH, c, c.value() - 1.0);
            default -> { }
        }
        if (c.effect() == Effect.FLESH || c.effect() == Effect.ADV_PLAYER) {
            // 生命上限变化后的血量处理：
            //   上限变小 → 血量钳到新上限（否则会出现"红心溢出"）
            //   上限变大 → 保持当前血量，不额外补血（避免选个减益反而回满）
            // 不要在这里写"血量低于 1 就补到 1"——那会打断正常受伤、让玩家杀不死。
            float max = p.getMaxHealth();
            if (max < 0.5f) {
                // 理论上不该发生（MULTIPLY_TOTAL 保证为正），真出现时兜底到半颗心
                max = 0.5f;
            }
            if (p.getHealth() > max) p.setHealth(max);
        }
    }

    private static void remove(Player p, Contract c) {
        switch (c.effect()) {
            case FLESH -> removeMod(p, Attributes.MAX_HEALTH, c);
            case BLUNT -> removeMod(p, Attributes.ATTACK_DAMAGE, c);
            case SLOW -> removeMod(p, Attributes.MOVEMENT_SPEED, c);
            // ---- 支援（第二批）----
            case SUP_BLADE -> removeMod(p, Attributes.ATTACK_DAMAGE, c);
            case SUP_GUARD -> removeArmor(p, c);
            case SUP_HASTE -> removeMod(p, Attributes.MOVEMENT_SPEED, c);
            case ADV_PLAYER -> removeMod(p, Attributes.MAX_HEALTH, c);
            default -> { }
        }
        // 注意：不清夜视，支援夜视由 EnvironmentEvents 自行维护
        float max = p.getMaxHealth();
        if (p.getHealth() > max) p.setHealth(max);
    }

    /** 清掉合约造成的药水效果 */
    static void clearMobEffects(Player p) {
        try {
            p.removeEffect(MobEffects.NIGHT_VISION);
            p.removeEffect(MobEffects.BLINDNESS);
            p.removeEffect(MobEffects.DARKNESS);
        } catch (Throwable ignored) {
        }
    }

    /** 彻底重置：清掉所有合约修饰符和效果 */
    public static void hardReset(Player p) {
        Run run = get(p);
        for (String id : run.ids) {
            Contract c = ContractRegistry.byId(id);
            if (c != null) remove(p, c);
        }
        run.ids.clear();
        run.active = false;
        run.deaths = 0;
        run.reviveUsed = false;

        // 用 UUID 前缀判断：所有合约修饰符的 UUID 都是 nameUUIDFromBytes("cc:" + id)
        try {
            // 重建所有可能合约的 UUID，逐个移除
            for (var attr : new Attribute[]{
                    Attributes.MAX_HEALTH, Attributes.ATTACK_DAMAGE,
                    Attributes.MOVEMENT_SPEED, Attributes.ARMOR}) {
                var inst = p.getAttribute(attr);
                if (inst == null) continue;
                for (Contract c2 : ContractRegistry.all()) {
                    inst.removeModifier(uuidOf(c2.id()));
                }
            }
        } catch (Throwable ignored) {
        }

        clearMobEffects(p);
        float max = p.getMaxHealth();
        if (p.getHealth() > max) p.setHealth(max);
    }

    /** 加法修饰符（护甲用：+20 而不是 ×21） */
    private static void addArmor(Player p, Contract c, double amount) {
        AttributeInstance inst = p.getAttribute(Attributes.ARMOR);
        if (inst == null) return;
        UUID id = uuidOf(c.id());
        AttributeModifier cur = inst.getModifier(id);
        if (cur != null && Math.abs(cur.getAmount() - amount) < 1e-6
                && cur.getOperation() == AttributeModifier.Operation.ADDITION) {
            return;
        }
        if (cur != null) inst.removeModifier(id);
        inst.addPermanentModifier(new AttributeModifier(id, "cc:" + c.id(), amount,
                AttributeModifier.Operation.ADDITION));
    }

    /** 加法修饰符（护甲用：+20 而不是 ×21） */
    private static void removeArmor(Player p, Contract c) {
        AttributeInstance inst = p.getAttribute(Attributes.ARMOR);
        if (inst != null) inst.removeModifier(uuidOf(c.id()));
    }

    private static void addMod(Player p, Attribute attr, Contract c, double amount) {
        AttributeInstance inst = p.getAttribute(attr);
        if (inst == null) return;

        // 用 MULTIPLY_TOTAL（逐个相乘），不要用 MULTIPLY_BASE（求和后会互相抵消）：
        //   MULTIPLY_BASE: base × (1 + Σamount)
        //       血肉III(-0.6) + 进阶II(-0.5) = base × (1 - 1.1) = 负数 → 血量被钳到最小值
        //   MULTIPLY_TOTAL: base × Π(1 + amount)
        //       血肉III(0.4) × 进阶II(0.5) = base × 0.2，结果始终为正
        AttributeModifier mod = new AttributeModifier(uuidOf(c.id()), "cc:" + c.id(), amount,
                AttributeModifier.Operation.MULTIPLY_TOTAL);
        AttributeModifier cur = inst.getModifier(uuidOf(c.id()));
        if (cur == null) {
            inst.addPermanentModifier(mod);
        } else if (Math.abs(cur.getAmount() - amount) > 1e-6
                || cur.getOperation() != AttributeModifier.Operation.MULTIPLY_TOTAL) {
            // 数值或运算类型变了：移除旧的重新加
            inst.removeModifier(uuidOf(c.id()));
            inst.addPermanentModifier(mod);
        }
    }

    private static void removeMod(Player p, Attribute attr, Contract c) {
        AttributeInstance inst = p.getAttribute(attr);
        if (inst != null) inst.removeModifier(uuidOf(c.id()));
    }

    // ======================= 支援补给 =======================

    private static void grantFood(Player p, Contract c) {
        if (p.level().isClientSide()) return;
        int n = (int) c.value();
        for (int i = 0; i < n; i++) {
            ItemStack st = new ItemStack(Items.BREAD, 1);
            if (!p.getInventory().add(st)) p.drop(st, false);
        }
        p.displayClientMessage(net.minecraft.network.chat.Component.literal(
                "§a[前线补给] 获得 " + n + " 个面包"), false);
    }

    private static void grantGear(Player p) {
        if (p.level().isClientSide()) return;
        p.displayClientMessage(net.minecraft.network.chat.Component.literal(
                "§a[工坊援助] 获得铁镐/铁剑/铁胸甲"), false);
        for (ItemStack st : new ItemStack[]{
                new ItemStack(Items.IRON_PICKAXE),
                new ItemStack(Items.IRON_SWORD),
                new ItemStack(Items.IRON_CHESTPLATE)
        }) {
            if (!p.getInventory().add(st)) p.drop(st, false);
        }
    }

    private static void grantTorch(Player p, Contract c) {
        if (p.level().isClientSide()) return;
        int n = (int) c.value();
        int left = n;
        while (left > 0) {
            int batch = Math.min(64, left);
            ItemStack st = new ItemStack(Items.TORCH, batch);
            if (!p.getInventory().add(st)) p.drop(st, false);
            left -= batch;
        }
        p.displayClientMessage(net.minecraft.network.chat.Component.literal(
                "§a[应急储备] 获得 " + n + " 个火把"), false);
    }

    private static void grantNightVision(Player p) {
        if (!p.level().isClientSide()) {
            p.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, Integer.MAX_VALUE, 0, false, false));
        }
    }

    // ======================= 查询 =======================

    public static double multiplier(Player p, Effect effect) {
        // 发育期内所有合约无效
        if (GracePeriod.inGrace(p)) return 1.0;

        double m = 1.0;
        for (String id : get(p).ids) {
            Contract c = ContractRegistry.byId(id);
            if (c != null && c.effect() == effect) m *= c.value();
        }
        return m;
    }

    public static boolean has(Player p, Effect effect) {
        // 发育期内所有合约无效
        if (GracePeriod.inGrace(p)) return false;
        for (String id : get(p).ids) {
            Contract c = ContractRegistry.byId(id);
            if (c != null && c.effect() == effect) return true;
        }
        return false;
    }

    public static Contract firstOf(Player p, Effect effect) {
        if (GracePeriod.inGrace(p)) return null;
        for (String id : get(p).ids) {
            Contract c = ContractRegistry.byId(id);
            if (c != null && c.effect() == effect) return c;
        }
        return null;
    }
}
