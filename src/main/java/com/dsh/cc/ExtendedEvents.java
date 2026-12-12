package com.dsh.cc;

import com.dsh.cc.ContractRegistry.Contract;
import com.dsh.cc.ContractRegistry.Effect;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.Skeleton;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Arrow;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.entity.living.LivingHurtEvent;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 扩展词条（||| 右侧，红色）：
 *
 *   缩小     SMALL_ZOMBIE   所有僵尸变为小僵尸，攻击 +50%
 *   神射手   SNIPER         骷髅每次射击额外 2 根箭
 *   护盾     SHIELD         敌方获得 N 层护盾，每层 N% 减伤，受击 -1 层
 *   复活     DRAGON_REVIVE  首次击败末影龙后复活并召唤凋零
 */
public final class ExtendedEvents {

    private static final String SHIELD_KEY = "cc_shield";
    private static final String SMALL_KEY = "cc_small";
    private static final String DRAGON_REVIVED_KEY = "cc_dragon_revived";

    private static final UUID SMELL_ATK_ID =
            UUID.nameUUIDFromBytes("cc:small_atk".getBytes(StandardCharsets.UTF_8));

    private ExtendedEvents() {}

    // ======================= 缩小 =======================

    /** 僵尸生成时：变小孩 + 攻击 +50% */
    @SubscribeEvent
    public static void onZombieSpawn(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide()) return;
        if (!(event.getEntity() instanceof Zombie zombie)) return;
        if (zombie.getPersistentData().getBoolean(SMALL_KEY)) return;

        Player near = zombie.level().getNearestPlayer(zombie, 128);
        if (near == null) return;
        Contract c = RunManager.firstOf(near, Effect.SMALL_ZOMBIE);
        if (c == null) return;

        zombie.setBaby(true);
        zombie.getPersistentData().putBoolean(SMALL_KEY, true);

        AttributeInstance atk = zombie.getAttribute(Attributes.ATTACK_DAMAGE);
        if (atk != null && atk.getModifier(SMELL_ATK_ID) == null) {
            atk.addPermanentModifier(new AttributeModifier(
                    SMELL_ATK_ID, "cc:small_atk", c.value() - 1.0,
                    AttributeModifier.Operation.MULTIPLY_BASE));
        }
    }

    // ======================= 神射手 =======================

    /** 骷髅射出的箭：复制 2 根 */
    @SubscribeEvent
    public static void onArrowSpawn(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide()) return;
        if (!(event.getEntity() instanceof Arrow arrow)) return;
        if (arrow.getPersistentData().getBoolean("cc_sniper_copy")) return;
        if (!(arrow.getOwner() instanceof Skeleton sk)) return;
        if (sk.getPersistentData().getBoolean("cc_sniper_done")) return;

        Player near = sk.level().getNearestPlayer(sk, 64);
        if (near == null) return;
        if (!RunManager.has(near, Effect.SNIPER)) return;

        // 箭刚生成时速度可能还没设置，跳过
        var dm = arrow.getDeltaMovement();
        if (dm.lengthSqr() < 1.0E-4) return;

        sk.getPersistentData().putBoolean("cc_sniper_done", true);

        for (int i = 0; i < 2; i++) {
            Arrow extra = new Arrow(sk.level(), sk, new ItemStack(net.minecraft.world.item.Items.ARROW));
            extra.setPos(arrow.getX(), arrow.getY(), arrow.getZ());
            extra.getPersistentData().putBoolean("cc_sniper_copy", true);
            double spread = 0.08;
            extra.shoot(dm.x + (sk.getRandom().nextDouble() - 0.5) * spread,
                    dm.y + (sk.getRandom().nextDouble() - 0.5) * spread,
                    dm.z + (sk.getRandom().nextDouble() - 0.5) * spread,
                    1.0f, 2.0f);
            if (arrow.getBaseDamage() > 0) extra.setBaseDamage(arrow.getBaseDamage());
            extra.pickup = AbstractArrow.Pickup.DISALLOWED;
            sk.level().addFreshEntity(extra);
        }

        // 下一 tick 解锁，让下一次射击能再触发
        SNIPER_UNLOCK.put(sk.getUUID(), sk.level().getGameTime());
    }

    private static final Map<UUID, Long> SNIPER_UNLOCK = new HashMap<>();

    @SubscribeEvent
    public static void onSkeletonTick(LivingEvent.LivingTickEvent event) {
        if (!(event.getEntity() instanceof Skeleton sk)) return;
        Long t = SNIPER_UNLOCK.get(sk.getUUID());
        if (t == null) return;
        if (sk.level().getGameTime() - t >= 10) {
            sk.getPersistentData().putBoolean("cc_sniper_done", false);
            SNIPER_UNLOCK.remove(sk.getUUID());
        }
    }

    // ======================= 护盾 =======================

    /** 生成时给护盾层数 */
    public static void applyShield(Mob mob, Player player) {
        Contract c = RunManager.firstOf(player, Effect.SHIELD);
        if (c == null) return;
        mob.getPersistentData().putInt(SHIELD_KEY, (int) c.value());
    }

    /** 受伤时按层数减伤并扣层 */
    @SubscribeEvent
    public static void onShieldHurt(LivingHurtEvent event) {
        if (!(event.getEntity() instanceof Mob mob)) return;
        if (mob.level().isClientSide()) return;
        if (!(mob instanceof Enemy)) return;

        int layers = mob.getPersistentData().getInt(SHIELD_KEY);
        if (layers <= 0) return;

        Player near = mob.level().getNearestPlayer(mob, 128);
        if (near == null) return;
        Contract c = RunManager.firstOf(near, Effect.SHIELD);
        if (c == null) {
            mob.getPersistentData().putInt(SHIELD_KEY, 0);
            return;
        }

        // 护盾 I(5层) 90% 减伤，护盾 II(10层) 80% 减伤
        double reduce = (c.value() >= 10) ? 0.80 : 0.90;
        event.setAmount((float) (event.getAmount() * (1.0 - reduce)));

        mob.getPersistentData().putInt(SHIELD_KEY, layers - 1);
        if (layers - 1 == 0) {
            near.displayClientMessage(
                    net.minecraft.network.chat.Component.literal("\u00a7e[\u62a4\u76fe] \u76ee\u6807\u62a4\u76fe\u7834\u788e"), true);
        }
    }

    // ======================= 复活 =======================

    @SubscribeEvent
    public static void onDragonDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof EnderDragon dragon)) return;
        if (dragon.level().isClientSide()) return;
        if (dragon.getPersistentData().getBoolean(DRAGON_REVIVED_KEY)) return;

        Player near = dragon.level().getNearestPlayer(dragon, 256);
        if (near == null) return;
        if (!RunManager.has(near, Effect.DRAGON_REVIVE)) return;

        dragon.getPersistentData().putBoolean(DRAGON_REVIVED_KEY, true);

        final var level = dragon.level();
        final double x = dragon.getX(), y = dragon.getY(), z = dragon.getZ();
        final float yRot = dragon.getYRot();
        final Player who = near;

        near.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                "\u00a75[\u590d\u6d3b] \u672b\u5f71\u9f99\u5c06\u5728\u6b7b\u4ea1\u52a8\u753b\u7ed3\u675f\u540e\u590d\u6d3b..."));

        // 末影龙的死亡动画（展开翅膀 + 爆炸 + 粒子）持续约 200 tick（10 秒），
        // 必须等动画彻底放完再生成新的，否则会看到"动画没结束就有新龙"。
        // 这里延迟 260 tick（13 秒），留一点余量。
        PENDING.put(level.dimension(), new Pending(level, x, y, z, yRot, who, 260));
    }

    /** 延迟生成的复活任务 */
    private record Pending(net.minecraft.world.level.Level level, double x, double y,
                           double z, float yRot, Player player, int delay) {}

    private static final Map<net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level>, Pending> PENDING
            = new HashMap<>();

    @SubscribeEvent
    public static void onPendingTick(LivingEvent.LivingTickEvent event) {
        if (!(event.getEntity() instanceof Player p)) return;
        if (p.level().isClientSide()) return;
        if (p.level().getGameTime() % 20 != 0) return;

        var key = p.level().dimension();
        Pending pd = PENDING.get(key);
        if (pd == null) return;

        int left = pd.delay() - 20;
        if (left > 0) {
            PENDING.put(key, new Pending(pd.level(), pd.x(), pd.y(), pd.z(),
                    pd.yRot(), pd.player(), left));
            return;
        }
        PENDING.remove(key);
        spawnRevive(pd);
    }

    private static void spawnRevive(Pending pd) {
        var level = pd.level();

        EnderDragon again = EntityType.ENDER_DRAGON.create(level);
        if (again != null) {
            again.moveTo(pd.x(), pd.y(), pd.z(), pd.yRot(), 0f);
            again.getPersistentData().putBoolean(DRAGON_REVIVED_KEY, true);

            // 复活的龙血量 -90%（之后再叠加精锐/进阶等词条）
            var hp = again.getAttribute(Attributes.MAX_HEALTH);
            if (hp != null) {
                hp.addPermanentModifier(new AttributeModifier(
                        UUID.nameUUIDFromBytes("cc:dragon_revive_hp".getBytes(StandardCharsets.UTF_8)),
                        "cc:dragon_revive_hp", -0.90,
                        AttributeModifier.Operation.MULTIPLY_TOTAL));
            }
            again.setHealth(again.getMaxHealth());

            level.addFreshEntity(again);
        }

        WitherBoss wither = EntityType.WITHER.create(level);
        if (wither != null) {
            var hp = wither.getAttribute(Attributes.MAX_HEALTH);
            if (hp != null) {
                hp.addPermanentModifier(new AttributeModifier(
                        UUID.nameUUIDFromBytes("cc:wither_hp".getBytes(StandardCharsets.UTF_8)),
                        "cc:wither_hp", -0.70,
                        AttributeModifier.Operation.MULTIPLY_BASE));
            }
            wither.setHealth(wither.getMaxHealth());
            wither.moveTo(pd.x() + 3, pd.y(), pd.z(), 0f, 0f);
            if (pd.player() != null) wither.setTarget(pd.player());
            wither.setPersistenceRequired();
            wither.getPersistentData().putBoolean(DRAGON_REVIVED_KEY, true);
            level.addFreshEntity(wither);
        }

        if (pd.player() != null) {
            pd.player().sendSystemMessage(net.minecraft.network.chat.Component.literal(
                    "\u00a75[\u590d\u6d3b] \u672b\u5f71\u9f99\u590d\u6d3b\u4e86\uff0c\u5e76\u53ec\u5524\u4e86\u51cb\u96f6\uff01"));
        }
    }

    /** 凋零每秒 -5 生命（但不会因此死亡，最低保留 1 点） */
    @SubscribeEvent
    public static void onWitherTick(LivingEvent.LivingTickEvent event) {
        if (!(event.getEntity() instanceof WitherBoss wither)) return;
        if (wither.level().isClientSide()) return;
        if (wither.level().getGameTime() % 20 != 0) return;
        if (!wither.getPersistentData().getBoolean(DRAGON_REVIVED_KEY)) return;

        float hp = wither.getHealth() - 5.0f;
        wither.setHealth(Math.max(1.0f, hp));
    }
}
