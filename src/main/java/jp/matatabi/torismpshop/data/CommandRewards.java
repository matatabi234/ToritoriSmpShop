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

    public record Placeholder(String token, String description, String example) {}

    public static final List<Placeholder> PLACEHOLDERS = List.of(
            new Placeholder("{player}", "取引した人の名前", "give {player} diamond 1"),
            new Placeholder("{uuid}", "取引した人のUUID（名前が変わっても同じ）", "lp user {uuid} permission set example.use true"),
            new Placeholder("{times}", "まとめて取引した回数（含むと1回だけ実行）", "say {player} が {times} 回取引したよ"),
            new Placeholder("{shop}", "取引の名前", "say {player} が {shop} を利用したよ"),
            new Placeholder("{shop_id}", "取引のID", "say 取引ID: {shop_id}"),
            new Placeholder("{world}", "取引した人がいるワールド名", "say {player} は {world} にいるよ"),
            new Placeholder("{x}", "取引した人のX座標（整数）", "summon firework_rocket {x} {y} {z}"),
            new Placeholder("{y}", "取引した人のY座標（整数）", "summon experience_orb {x} {y} {z}"),
            new Placeholder("{z}", "取引した人のZ座標（整数）", "playsound entity.player.levelup master {player} {x} {y} {z}"),
            new Placeholder("{paid}", "支払ったお金の合計（含むと1回だけ実行）", "say {player} が {paid} 支払ったよ"),
            new Placeholder("{received}", "受け取ったお金の合計（含むと1回だけ実行）", "say {player} が {received} 受け取ったよ"));

    private CommandRewards() {}

    /** 置き換え文字を実際の値にする（説明や実行例の表示にも使う） */
    public static String fill(String raw, Player player, ShopData shop, int times) {
        java.math.BigDecimal paid = java.math.BigDecimal.ZERO;
        java.math.BigDecimal received = java.math.BigDecimal.ZERO;
        java.math.BigDecimal n = java.math.BigDecimal.valueOf(times);
        for (TradeItem t : shop.getPayItems()) if (t.isMoney()) paid = paid.add(t.getMoney().multiply(n));
        for (TradeItem t : shop.getReceiveItems()) if (t.isMoney()) received = received.add(t.getMoney().multiply(n));
        return fill(raw, player, shop, times, paid, received);
    }

    private static String fill(String raw, Player player, ShopData shop, int times,
                               java.math.BigDecimal paid, java.math.BigDecimal received) {
        org.bukkit.Location at = player.getLocation();
        return raw.replace("{player}", player.getName())
                .replace("{uuid}", player.getUniqueId().toString())
                .replace("{times}", String.valueOf(times))
                .replace("{shop_id}", shop.getId())
                .replace("{world}", at.getWorld().getName())
                .replace("{x}", String.valueOf(at.getBlockX()))
                .replace("{y}", String.valueOf(at.getBlockY()))
                .replace("{z}", String.valueOf(at.getBlockZ()))
                .replace("{paid}", paid.stripTrailingZeros().toPlainString())
                .replace("{received}", received.stripTrailingZeros().toPlainString())
                .replace("{shop}", shop.label());   // 名前は最後（中の {…} を置き換えないように）
    }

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
        Discord.send("dangerous-command", "⚠ " + text);
        if (ToriSmpShop.getInstance().getConfig().getBoolean("command-reward.notify-on-add", true)) broadcast(text);
    }

    /** 置き換えて実行。{times} {paid} {received} が無いコマンドは回数分くり返す */
    public static void run(Player player, ShopData shop, int times,
                           java.math.BigDecimal paid, java.math.BigDecimal received) {
        List<String> commands = shop.getRules().commands;
        if (commands.isEmpty() || !isSafeName(player.getName())) return;
        boolean notify = ToriSmpShop.getInstance().getConfig().getBoolean("command-reward.notify-on-run", false);
        for (String raw : commands) {
            String command = fill(raw, player, shop, times, paid, received);
            int repeat = raw.contains("{times}") || raw.contains("{paid}") || raw.contains("{received}") ? 1 : times;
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
