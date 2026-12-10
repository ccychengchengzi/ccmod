package com.dsh.cc;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 存档级的参战记录：伤害统计 + 名册（供结算界面使用）。
 *
 * key = 存档 hash（不带玩家 UUID），因此同一存档的所有玩家共享。
 */
public final class RunStats {

    /** 单个玩家的统计 */
    public static final class Entry {
        public final UUID uuid;
        public String name = "?";
        public float damage = 0f;
        public int deaths = 0;
        public boolean alive = true;

        public Entry(UUID uuid) {
            this.uuid = uuid;
        }
    }

    /** 存档 → 玩家 UUID → 统计 */
    private static final Map<Integer, Map<UUID, Entry>> WORLDS = new LinkedHashMap<>();

    private RunStats() {}

    private static Map<UUID, Entry> of(int worldKey) {
        return WORLDS.computeIfAbsent(worldKey, k -> new LinkedHashMap<>());
    }

    // ======================= 记录 =======================

    /** 累加伤害 */
    public static void addDamage(int worldKey, UUID uuid, String name, float dmg) {
        if (dmg <= 0) return;
        Entry e = of(worldKey).computeIfAbsent(uuid, Entry::new);
        e.name = name;
        e.damage += dmg;
    }

    /** 记录死亡 */
    public static void addDeath(int worldKey, UUID uuid, String name) {
        Entry e = of(worldKey).computeIfAbsent(uuid, Entry::new);
        e.name = name;
        e.deaths++;
    }

    /** 登记玩家（上线时调用） */
    public static void register(int worldKey, UUID uuid, String name) {
        Entry e = of(worldKey).computeIfAbsent(uuid, Entry::new);
        e.name = name;
    }

    /** 重开一局时清空 */
    public static void reset(int worldKey) {
        WORLDS.remove(worldKey);
    }

    // ======================= 查询 =======================

    /** 按伤害降序返回所有人的统计 */
    public static List<Entry> ranked(int worldKey) {
        List<Entry> list = new ArrayList<>(of(worldKey).values());
        list.sort(Comparator.comparingDouble((Entry a) -> a.damage).reversed());
        return list;
    }

    /** 全部玩家（不排序） */
    public static List<Entry> all(int worldKey) {
        return new ArrayList<>(of(worldKey).values());
    }
}
