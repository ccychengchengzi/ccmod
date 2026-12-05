package com.dsh.cc;

import java.util.ArrayList;
import java.util.List;

/**
 * 待应用的合约（主菜单选好后，进世界时应用）。
 */
public final class PendingContracts {

    private static final List<String> IDS = new ArrayList<>();

    private PendingContracts() {}

    public static void set(List<String> ids) {
        IDS.clear();
        IDS.addAll(ids);
    }

    public static List<String> get() {
        return new ArrayList<>(IDS);
    }

    public static boolean has() {
        return !IDS.isEmpty();
    }

    public static void clear() {
        IDS.clear();
    }
}
