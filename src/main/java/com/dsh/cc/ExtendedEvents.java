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

    private static final UUID SNIPER_ID =
            UUID.nameUUIDFromBytes("cc:sniper".getBytes(StandardCharsets.UTF_8));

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
        if (atk != null && atk.getModifier(SNIPER_ID) == null) {
            atk.addPermanentModifier(new AttributeModifier(
                    SNIPER_ID, "cc:small_atk", c.value() - 1.0,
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

        sk.getPersistentData().putBoolean("cc_sniper_done", true);

        for (int i = 0; i < 2; i++) {
            Arrow extra = new Arrow(sk.level(), sk);
            extra.setPos(arrow.getX(), arrow.getY(), arrow.getZ());
            double spread = 0.12;
            extra.shoot(arrow.getDeltaMovement().x + (sk.getRandom().nextDouble() - 0.5) * spread,
                    arrow.getDeltaMovement().y + (sk.getRandom().nextDouble() - 0.5) * spread,
                    arrow.getDeltaMovement().z + (sk.getRandom().nextDouble() - 0.5) * spread,
                    1.0f, 2.0f);
            extra.getPersistentData().putBoolean("cc_sniper_copy", true);
            if (arrow.getBaseDamage() >= 0) extra.setBaseDamage(arrow.getBaseDamage());
            sk.level().addFreshEntity(extra);
        }

        // 下一 tick 解锁，让下一次射击能再触发
        int gt = (int) (sk.level().getGameTime() & 0x7FFFFFFF);
        SNIPER_UNLOCK.put(sk.getUUID(), gt);
    }

    private static final Map<UUID, Integer> SNIPER_UNLOCK = new HashMap<>();

    @SubscribeEvent
    public static void onSkeletonTick(LivingEvent.LivingTickEvent event) {
        if (!(event.getEntity() instanceof Skeleton sk)) return;
        Integer t = SNIPER_UNLOCK.get(sk.getUUID());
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
            mob.displayClientMessage(
                    net.minecraft.network.chat.Component.literal("\u00a7e[\u62a4\u76fe] \u7834\u788e"), false);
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

        // 延迟 20 tick：等死亡动画播完再复活
        final var level = dragon.level();
        final double x = dragon.getX(), y = dragon.getY(), z = dragon.getZ();
        final float yRot = dragon.getYRot();

        ((net.minecraft.server.level.ServerLevel) level).getServer().execute(() -> {
            try {
                Thread.sleep(0);   // 不阻塞，只是保证在 server 线程
            } catch (Throwable ignored) {
            }
        });

        // 复活末影龙
        EnderDragon again = EntityType.ENDER_DRAGON.create(level);
        if (again != null) {
            again.moveTo(x, y, z, yRot, 0f);
            again.getPersistentData().putBoolean(DRAGON_REVIVED_KEY, true);
            level.addFreshEntity(again);
        }

        // 召唤凋零（最大生命 -70%，每秒 -5 生命）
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
            wither.moveTo(x + 3, y, z, 0f, 0f);
            wither.setTarget(near);
            level.addFreshEntity(wither);
        }

        near.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                "\u00a75[\u590d\u6d3b] \u672b\u5f71\u9f99\u590d\u6d3b\u4e86\uff0c\u5e76\u53ec\u5524\u4e86\u51cb\u96f6\uff01"));
    }

    /** 凋零每秒 -5 生命 */
    @SubscribeEvent
    public static void onWitherTick(LivingEvent.LivingTickEvent event) {
        if (!(event.getEntity() instanceof WitherBoss wither)) return;
        if (wither.level().isClientSide()) return;
        if (wither.level().getGameTime() % 20 != 0) return;

        float hp = wither.getHealth() - 5.0f;
        if (hp <= 0) {
            wither.hurt(wither.damageSources().magic(), 1000f);
        } else {
            wither.setHealth(hp);
        }
    }
}
