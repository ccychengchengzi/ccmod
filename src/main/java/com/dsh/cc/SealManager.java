package com.dsh.cc;

import com.dsh.cc.ContractRegistry.Effect;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.minecraft.server.level.ServerLevel;

import java.util.ArrayList;
import java.util.List;

/**
 * 封印合约：
 *  - 进入下界后，每 60 秒封印背包里一格物品（整组收走）
 *  - 最多 12 格
 *  - 回主世界 / 末地 → 全部解封
 *  - 豁免：点火工具、镐子、末影箱内容
 */
public final class SealManager {

    /** 被封印物品存在玩家持久数据里 */
    public static final String NBT_KEY = "cc_sealed";
    /** 下次封印的时间点（gameTime） */
    public static final String NEXT_KEY = "cc_next_seal";

    public static final int MAX_SEAL = 12;
    public static final int INTERVAL_TICKS = 60 * 20;

    private SealManager() {}

    // ======================= 数据读写 =======================

    public static ListTag getSealed(Player p) {
        CompoundTag data = p.getPersistentData();
        if (!data.contains(NBT_KEY)) data.put(NBT_KEY, new ListTag());
        return data.getList(NBT_KEY, Tag.TAG_COMPOUND);
    }

    public static int sealedCount(Player p) {
        return getSealed(p).size();
    }

    /** 把封印仓库里的东西全部还给玩家 */
    public static void release(Player p) {
        if (p.level().isClientSide()) return;
        ListTag list = getSealed(p);
        if (list.isEmpty()) return;

        ListTag keep = new ListTag();
        for (int i = 0; i < list.size(); i++) {
            CompoundTag tag = list.getCompound(i);
            ItemStack st = ItemStack.parseOptional(p.registryAccess(), tag);
            if (st.isEmpty()) continue;
            if (!p.getInventory().add(st)) {
                p.drop(st, false);
            }
        }
        p.getPersistentData().put(NBT_KEY, keep);
        p.getPersistentData().remove(NEXT_KEY);
        p.displayClientMessage(net.minecraft.network.chat.Component.literal(
                "§a[封印] 物品已全部归还"), true);
    }

    // ======================= 封印一格 =======================

    private static void sealOne(Player p) {
        var inv = p.getInventory();
        // 从快捷栏往后找第一个可封印的物品
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack st = inv.getItem(i);
            if (st.isEmpty()) continue;
            if (isExempt(st)) continue;
            // 护甲槽单独处理（穿着的护甲直接脱）
            CompoundTag saved = (CompoundTag) st.save(p.registryAccess());
            getSealed(p).add(saved);
            inv.setItem(i, ItemStack.EMPTY);
            p.displayClientMessage(net.minecraft.network.chat.Component.literal(
                    "§c[封印] " + st.getHoverName().getString()
                    + " 被封存　" + sealedCount(p) + "/" + MAX_SEAL), true);
            return;
        }

        // 背包全豁免了 → 尝试脱一件护甲
        for (int i = 0; i < 4; i++) {
            ItemStack armor = p.getInventory().armor.get(i);
            if (armor.isEmpty()) continue;
            CompoundTag saved = (CompoundTag) armor.save(p.registryAccess());
            getSealed(p).add(saved);
            p.getInventory().armor.set(i, ItemStack.EMPTY);
            p.displayClientMessage(net.minecraft.network.chat.Component.literal(
                    "§c[封印] 护甲被剥夺　" + sealedCount(p) + "/" + MAX_SEAL), true);
            return;
        }
    }

    /** 永不被封印的物品 */
    private static boolean isExempt(ItemStack st) {
        // 点火工具
        if (st.is(net.minecraft.world.item.Items.FLINT_AND_STEEL)) return true;
        if (st.is(net.minecraft.world.item.Items.FIRE_CHARGE)) return true;
        // 镐子（保底挖路工具）
        if (st.is(net.minecraft.tags.ItemTags.PICKAXES)) return true;
        // 末影箱本身不封（但内容物本来也不受影响）
        if (st.is(net.minecraft.world.item.Items.ENDER_CHEST)) return true;
        return false;
    }

    // ======================= 事件 =======================

    @SubscribeEvent
    public static void onDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        Player p = event.getEntity();
        if (p.level().isClientSide()) return;

        boolean inNether = p.level().dimension() == net.minecraft.world.level.Level.NETHER;

        if (!inNether) {
            // 回主世界 / 末地 → 解封
            if (sealedCount(p) > 0) release(p);
            return;
        }

        // 进入下界：如果签了封印，开始计时
        if (RunManager.has(p, Effect.SEAL)) {
            getSealed(p);
            if (!p.getPersistentData().contains(NEXT_KEY)) {
                p.getPersistentData().putLong(NEXT_KEY,
                        p.level().getGameTime() + INTERVAL_TICKS);
            }
        }
    }

    @SubscribeEvent
    public static void onTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        if (level.dimension() != net.minecraft.world.level.Level.NETHER) return;

        for (Player p : level.players()) {
            if (!RunManager.has(p, Effect.SEAL)) continue;
            if (sealedCount(p) >= MAX_SEAL) continue;

            CompoundTag data = p.getPersistentData();
            if (!data.contains(NEXT_KEY)) {
                data.putLong(NEXT_KEY, level.getGameTime() + INTERVAL_TICKS);
                continue;
            }
            long next = data.getLong(NEXT_KEY);
            if (level.getGameTime() >= next) {
                sealOne(p);
                data.putLong(NEXT_KEY, level.getGameTime() + INTERVAL_TICKS);
            }
        }
    }
}
