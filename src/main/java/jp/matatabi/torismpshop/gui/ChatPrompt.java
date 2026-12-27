package jp.matatabi.torismpshop.gui;

import org.bukkit.entity.Player;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/** ⌨ チャット入力待ち（次の1発言を受け取る） */
public final class ChatPrompt {
    private static final Map<UUID, Consumer<String>> waiting = new ConcurrentHashMap<>();

    private ChatPrompt() {}

    public static void ask(Player p, String message, Consumer<String> onInput) {
        waiting.put(p.getUniqueId(), onInput);
        p.closeInventory();
        p.sendMessage(message);
        p.sendMessage("§7キャンセルは §fcancel");
    }

    public static boolean isWaiting(Player p) { return waiting.containsKey(p.getUniqueId()); }
    static Consumer<String> take(Player p) { return waiting.remove(p.getUniqueId()); }
    public static void clear(Player p) { waiting.remove(p.getUniqueId()); }
}
