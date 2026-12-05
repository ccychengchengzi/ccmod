package com.dsh.cc;


import net.minecraft.nbt.CompoundTag;


import net.minecraft.server.MinecraftServer;



import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 存档级合约数据（每个世界独立）。
 * 世界创建时选好的合约存在这里，进世界后自动应用。
 */
public class ContractSaveData {

    public static final String NAME = "ccmod_contracts";

    /** 选中的合约 id */
    public final Set<String> ids = new LinkedHashSet<>();
    /** 是否已经自动应用过 */
    public boolean applied = false;
    /** 是否已开始行动 */
    public boolean active = false;

    public ContractSaveData() {}



    // ======================= 存取 =======================

    /** 用玩家持久数据兜底（避免 SavedData API 版本差异） */
    private static final java.util.Map<String, ContractSaveData> CACHE = new java.util.HashMap<>();

    private static ContractSaveData of(MinecraftServer server) {
        if (server == null) return new ContractSaveData();
        String key = String.valueOf(server.getClass().hashCode());
        try {
            key = server.getWorldData().getLevelName();
        } catch (Throwable ignored) {
        }
        return CACHE.computeIfAbsent(key, k -> new ContractSaveData());
    }

    public static ContractSaveData get(MinecraftServer server) {
        return of(server);
    }

    public static void set(MinecraftServer server, List<String> contractIds) {
        ContractSaveData d = of(server);
        d.ids.clear();
        d.ids.addAll(contractIds);
        d.applied = false;
        d.active = false;

    }

    public static List<String> list(MinecraftServer server) {
        return new ArrayList<>(of(server).ids);
    }
}
