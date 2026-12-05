package com.dsh.cc;

import com.dsh.cc.ContractRegistry.Effect;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerTickEvent;

/**
 * 封印合约：
 *  - 进入下界后，每 60 秒封印背包里一格物品
 *  - 最多 12 格
 *  - 回主世界 → 全部解封
 *  - 豁免：点火工具、镐子、末影箱
 */
public final class SealManager {

    public static final String NBT_KEY = "cc_sealed";
    public static final String NEXT_KEY = "cc_next_seal";

    public static final int MAX_SEAL = 12;
    public static final int INTERVAL_TICKS = 60 * 20;

    private SealManager() {}

    public static ListTag getSealed(Player p) {
        CompoundTag data = p.getPersistentData();
        if (!data.contains(NBT_KEY)) data.put(NBT_KEY, new ListTag());
        return data.getList(NBT_KEY, Tag.TAG_COMPOUND);
    }

    public static int sealedCount(Player p) {
        return getSealed(p).size();
    }

    public static void release(Player p) {
        if (p.level().isClientSide()) return;
        ListTag list = getSealed(p);
        if (list.isEmpty()) return;

        for (int i = 0; i < list.size(); i++) {
            CompoundTag tag = list.getCompound(i);
            ItemStack st = ItemStack.of(tag);
            if (st.isEmpty()) continue;
            if (!p.getInventory().add(st)) p.drop(st, false);
        }
        p.getPersistentData().put(NBT_KEY, new ListTag());
        p.getPersistentData().remove(NEXT_KEY);
        p.displayClientMessage(net.minecraft.network.chat.Component.literal(
                "§a[封印] 物品已全部归还"), true);
    }

    private static void sealOne(Player p) {
        var inv = p.getInventory();

        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack st = inv.getItem(i);
            if (st.isEmpty()) continue;
            if (isExempt(st)) continue;

            CompoundTag saved = st.save(new CompoundTag());
            getSealed(p).add(saved);
            inv.setItem(i, ItemStack.EMPTY);
            p.displayClientMessage(net.minecraft.network.chat.Component.literal(
                    "§c[封印] " + st.getHoverName().getString()
                    + " 被封存　" + sealedCount(p) + "/" + MAX_SEAL), true);
            return;
        }

        for (int i = 0; i < 4; i++) {
            ItemStack armor = p.getInventory().armor.get(i);
            if (armor.isEmpty()) continue;
            CompoundTag saved = armor.save(new CompoundTag());
            getSealed(p).add(saved);
            p.getInventory().armor.set(i, ItemStack.EMPTY);
            p.displayClientMessage(net.minecraft.network.chat.Component.literal(
                    "§c[封印] 护甲被剥夺　" + sealedCount(p) + "/" + MAX_SEAL), true);
            return;
        }
    }

    private static boolean isExempt(ItemStack st) {
        if (st.is(net.minecraft.world.item.Items.FLINT_AND_STEEL)) return true;
        if (st.is(net.minecraft.world.item.Items.FIRE_CHARGE)) return true;
        if (st.is(net.minecraft.tags.ItemTags.PICKAXES)) return true;
        if (st.is(net.minecraft.world.item.Items.ENDER_CHEST)) return true;
        return false;
    }

    @SubscribeEvent
    public static void onDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        Player p = event.getEntity();
        if (p.level().isClientSide()) return;

        boolean inNether = p.level().dimension() == net.minecraft.world.level.Level.NETHER;

        if (!inNether) {
            if (sealedCount(p) > 0) release(p);
            return;
        }

        if (RunManager.has(p, Effect.SEAL)) {
            getSealed(p);
            if (!p.getPersistentData().contains(NEXT_KEY)) {
                p.getPersistentData().putLong(NEXT_KEY,
                        p.level().getGameTime() + INTERVAL_TICKS);
            }
        }
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        for (ServerLevel level : event.getServer().getAllLevels()) {
            if (level.dimension() != net.minecraft.world.level.Level.NETHER) continue;

            for (Player p : level.players()) {
                if (!RunManager.has(p, Effect.SEAL)) continue;
                if (sealedCount(p) >= MAX_SEAL) continue;

                CompoundTag data = p.getPersistentData();
                if (!data.contains(NEXT_KEY)) {
                    data.putLong(NEXT_KEY, level.getGameTime() + INTERVAL_TICKS);
                    continue;
                }
                if (level.getGameTime() >= data.getLong(NEXT_KEY)) {
                    sealOne(p);
                    data.putLong(NEXT_KEY, level.getGameTime() + INTERVAL_TICKS);
                }
            }
        }
    }
}
