package com.dsh.cc;

import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.tags.BlockTags;

/**
 * 爆破合约：哪些方块可以被敌人拆掉。
 */
public final class MobBreaker {

    private MobBreaker() {}

    /** 白名单：永远拆不掉 */
    public static boolean canBreak(BlockState state) {
        // 黑名单优先
        if (state.is(net.minecraft.world.level.block.Blocks.BEDROCK)) return false;
        if (state.is(net.minecraft.world.level.block.Blocks.OBSIDIAN)) return false;
        if (state.is(net.minecraft.world.level.block.Blocks.END_PORTAL_FRAME)) return false;
        if (state.is(net.minecraft.world.level.block.Blocks.BARRIER)) return false;
        if (state.is(net.minecraft.world.level.block.Blocks.COMMAND_BLOCK)) return false;
        if (state.is(net.minecraft.world.level.block.Blocks.CHEST)) return false;
        if (state.is(net.minecraft.world.level.block.Blocks.TRAPPED_CHEST)) return false;
        if (state.is(net.minecraft.world.level.block.Blocks.BARREL)) return false;
        if (state.is(net.minecraft.world.level.block.Blocks.ENDER_CHEST)) return false;
        if (state.is(BlockTags.SHULKER_BOXES)) return false;

        // 流体不拆
        if (!state.getFluidState().isEmpty()) return false;

        // 其它都拆（排除不可破坏方块）
        return state.getBlock().defaultDestroyTime() >= 0;
    }
}
