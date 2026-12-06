package com.dsh.cc;

import com.dsh.cc.ContractRegistry.Effect;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/**
 * 封印合约：
 *  - 进入下界后，每 60 秒封印背包一格
 *  - 最多 12 格
 *  - 回主世界解封
 *  用玩家 tick 驱动。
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
            ItemStack st = ItemStack.of(list.getCompound(i));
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
            if (st.isEmpty() || isExempt(st)) continue;
            getSealed(p).add(st.save(new CompoundTag()));
            inv.setItem(i, ItemStack.EMPTY);
            p.displayClientMessage(net.minecraft.network.chat.Component.literal(
                    "§c[封印] " + st.getHoverName().getString()
                    + " 被封存　" + sealedCount(p) + "/" + MAX_SEAL), true);
            return;
        }
        for (int i = 0; i < 4; i++) {
            ItemStack armor = p.getInventory().armor.get(i);
            if (armor.isEmpty()) continue;
            getSealed(p).add(armor.save(new CompoundTag()));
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

        if (!RunManager.has(p, Effect.SEAL)) return;

        // 进入下界：激活封印计时
        if (!p.getPersistentData().contains(NEXT_KEY)) {
            p.getPersistentData().putLong(NEXT_KEY, p.level().getGameTime() + INTERVAL_TICKS);
        }

        // 关闭来路的传送门（把附近的下界传送门方块全部移除）
        destroyNearestPortal(p);
    }

    /** 找到玩家附近的下界传送门并拆除 */
    private static void destroyNearestPortal(Player p) {
        var level = p.level();
        var origin = p.blockPosition();
        int r = 12;

        java.util.List<net.minecraft.core.BlockPos> portalBlocks = new java.util.ArrayList<>();
        for (net.minecraft.core.BlockPos pos : net.minecraft.core.BlockPos.betweenClosed(
                origin.offset(-r, -6, -r), origin.offset(r, 6, r))) {
            if (level.getBlockState(pos).is(net.minecraft.world.level.block.Blocks.NETHER_PORTAL)) {
                portalBlocks.add(pos.immutable());
            }
        }
        if (portalBlocks.isEmpty()) return;

        for (net.minecraft.core.BlockPos pos : portalBlocks) {
            level.setBlock(pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
        }
        p.displayClientMessage(net.minecraft.network.chat.Component.literal(
                "§c[封印] 来路的传送门已关闭，你只能往前走"), false);
    }

    /** 玩家 tick 驱动封印计时 */
    @SubscribeEvent
    public static void onPlayerTick(LivingEvent.LivingTickEvent event) {
        if (!(event.getEntity() instanceof Player p)) return;
        if (p.level().isClientSide()) return;
        if (p.level().dimension() != net.minecraft.world.level.Level.NETHER) return;
        if (p.level().getGameTime() % 20 != 0) return;
        if (!RunManager.has(p, Effect.SEAL)) return;
        if (sealedCount(p) >= MAX_SEAL) return;

        CompoundTag data = p.getPersistentData();
        if (!data.contains(NEXT_KEY)) {
            data.putLong(NEXT_KEY, p.level().getGameTime() + INTERVAL_TICKS);
            return;
        }
        if (p.level().getGameTime() >= data.getLong(NEXT_KEY)) {
            sealOne(p);
            data.putLong(NEXT_KEY, p.level().getGameTime() + INTERVAL_TICKS);
        }
    }
}
