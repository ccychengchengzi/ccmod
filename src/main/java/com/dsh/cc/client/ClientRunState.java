package com.dsh.cc.client;

import com.dsh.cc.ContractRegistry;
import com.dsh.cc.ContractRegistry.Contract;
import com.dsh.cc.ContractRegistry.Effect;
import com.dsh.cc.RunManager;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 客户端侧的"当前已选词条"镜像。
 *
 * 为什么需要它：
 *   RunManager.RUNS 是纯内存 Map，且 keyOf() 在客户端和服务端算出的 key 不同
 *   （客户端 p.level().getServer() 恒为 null，走 fallback 分支），
 *   所以客户端调用 RunManager.has()/multiplier() 永远读不到服务端选的词条。
 *
 * 服务端在词条变化时通过 {@link com.dsh.cc.network.ContractNetwork} 推送一份 id 列表，
 * 由 ContractNetwork 的客户端处理器写入这里，UI / 渲染 / 本地预测都读这里。
 */
public final class ClientRunState {

    private ClientRunState() {}

    /** 当前已选词条 id（顺序即选择顺序） */
    private static final Set<String> IDS = new LinkedHashSet<>();

    /** 发育期是否已结束（服务端推送） */
    private static boolean active = false;

    /** 服务端 lastSyncTick，用于判断数据是否新鲜（可选） */
    private static int lastScore = 0;

    /** 发育期内是否仍处于"未生效"状态 */
    private static boolean grace = false;

    // ======================= 同步入口 =======================

    /** 服务端推送时调用。必须在客户端主线程执行。 */
    public static void syncFromServer(List<String> ids, boolean active, int score) {
        IDS.clear();
        if (ids != null) IDS.addAll(ids);
        ClientRunState.active = active;
        ClientRunState.lastScore = score;
    }

    /** 服务端推送发育期状态 */
    public static void setGrace(boolean inGrace) {
        ClientRunState.grace = inGrace;
    }

    public static void clearAll() {
        IDS.clear();
        active = false;
        lastScore = 0;
        grace = false;
    }

    // ======================= 查询（与 RunManager 同签名）=======================

    /**
     * 是否处于发育期。
     *
     * 与服务端 GracePeriod.inGrace() 保持一致：只由服务端推送的 grace 标志决定，
     * 不能用 "active 为 false 且有关约" 来推断（那是错的：active 表示"行动是否开始"，
     * 和发育期是两件事）。
     */
    public static boolean inGrace() {
        return grace;
    }

    public static boolean has(Effect effect) {
        if (inGrace()) return false;
        for (String id : IDS) {
            Contract c = ContractRegistry.byId(id);
            if (c != null && c.effect() == effect) return true;
        }
        return false;
    }

    public static double multiplier(Effect effect) {
        if (inGrace()) return 1.0;
        double m = 1.0;
        for (String id : IDS) {
            Contract c = ContractRegistry.byId(id);
            if (c != null && c.effect() == effect) m *= c.value();
        }
        return m;
    }

    public static Contract firstOf(Effect effect) {
        if (inGrace()) return null;
        for (String id : IDS) {
            Contract c = ContractRegistry.byId(id);
            if (c != null && c.effect() == effect) return c;
        }
        return null;
    }

    public static List<String> ids() {
        return new ArrayList<>(IDS);
    }

    public static Set<String> idsView() {
        return IDS;
    }

    public static boolean hasId(String id) {
        return IDS.contains(id);
    }

    public static boolean isActive() {
        return active;
    }

    public static int score() {
        return lastScore;
    }

    /**
     * 兼容 {@link com.dsh.cc.RunManager.Run} 的只读视图。
     *
     * ContractScreen 等方法签名就是 RunManager.Run，直接返回同类型镜像对象，
     * 避免大范围改方法签名。注意：这个对象是**只读快照**，修改不会回传到服务端。
     */
    private static RunManager.Run VIEW;

    public static RunManager.Run view() {
        if (VIEW == null) VIEW = RunManager.getViewInstance();
        VIEW.ids.clear();
        VIEW.ids.addAll(IDS);
        VIEW.active = active;
        return VIEW;
    }

    /** 仅用于 UI 显示的分数字段（Run.score() 是实时算的，这里不需要额外处理） */
}
