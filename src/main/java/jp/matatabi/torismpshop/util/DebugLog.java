package jp.matatabi.torismpshop.util;

import org.bukkit.entity.Player;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** 🐞 デバッグ表示。/torishop showdebugs で ON にした本人にだけ見える（初期状態は OFF） */
public final class DebugLog {
    private static final Set<UUID> viewers = ConcurrentHashMap.newKeySet();

    private DebugLog() {}

    /** ON/OFFを切り替える。ONになったら true */
    public static boolean toggle(Player p) {
        if (viewers.remove(p.getUniqueId())) return false;
        viewers.add(p.getUniqueId());
        return true;
    }

    public static void send(Player p, String message) {
        if (viewers.contains(p.getUniqueId())) p.sendMessage("§8[Debug] §7" + message);
    }

    public static void clear(Player p) {
        viewers.remove(p.getUniqueId());
    }
}
