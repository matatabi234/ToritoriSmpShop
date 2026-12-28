package jp.matatabi.torismpshop.data;

import jp.matatabi.torismpshop.ToriSmpShop;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** ⭐ 取引成立時にコンソールから実行するコマンド */
public final class CommandRewards {
    /** OP に加えて、この権限が個別に付いている人だけが設定できる */
    public static final String PERM_EDIT = "torismpshop.torishop.admin.command";
    public static final String PERM_NOTIFY = "torismpshop.torishop.admin.command.notify";
    private static final Pattern SAFE_NAME = Pattern.compile("[A-Za-z0-9_.*]{1,32}");

    private CommandRewards() {}

    public static boolean canEdit(Player p) {
        return p.isOp() && p.isPermissionSet(PERM_EDIT) && p.hasPermission(PERM_EDIT);
    }

    /** コマンドに埋め込んでも別の引数にならない名前か */
    public static boolean isSafeName(String name) {
        return SAFE_NAME.matcher(name).matches();
    }

    public static boolean isDangerous(String command) {
        List<String> list = ToriSmpShop.getInstance().getConfig().getStringList("command-reward.dangerous-commands");
        String[] parts = command.toLowerCase(Locale.ROOT).split("\\s+");
        String head = parts[0].substring(parts[0].indexOf(':') + 1);
        for (String d : list) if (d.equalsIgnoreCase(head)) return true;
        for (String part : parts) {
            if (part.startsWith("@a") || part.startsWith("@e") || part.startsWith("@r")) return true;
        }
        return false;
    }

    public static void notifyAdded(Player editor, ShopData shop, String command) {
        String text = editor.getName() + " が危険なコマンドを追加: /" + command + " （" + shop.label() + "）";
        Bukkit.getLogger().warning("[ToriSmpShop] " + text);
        if (ToriSmpShop.getInstance().getConfig().getBoolean("command-reward.notify-on-add", true)) broadcast(text);
    }

    /** {player} {uuid} {times} を置き換えて実行。{times} が無いコマンドは回数分くり返す */
    public static void run(Player player, ShopData shop, int times) {
        List<String> commands = shop.getRules().commands;
        if (commands.isEmpty() || !isSafeName(player.getName())) return;
        boolean notify = ToriSmpShop.getInstance().getConfig().getBoolean("command-reward.notify-on-run", false);
        for (String raw : commands) {
            String command = raw.replace("{player}", player.getName())
                    .replace("{uuid}", player.getUniqueId().toString())
                    .replace("{times}", String.valueOf(times));
            int repeat = raw.contains("{times}") ? 1 : times;
            if (notify && isDangerous(command)) broadcast("危険なコマンドを実行: /" + command + " x" + repeat);
            // Folia ではコンソールのコマンドはグローバル領域で実行する
            Bukkit.getGlobalRegionScheduler().run(ToriSmpShop.getInstance(), task -> {
                for (int i = 0; i < repeat; i++) {
                    if (!Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command)) {
                        Bukkit.getLogger().warning("[ToriSmpShop] コマンドが見つからないよ: " + command);
                        return;
                    }
                }
            });
        }
    }

    private static void broadcast(String text) {
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.isPermissionSet(PERM_NOTIFY) && p.hasPermission(PERM_NOTIFY)) p.sendMessage("§c[ToriSmpShop] §e⚠ " + text);
        }
    }
}
