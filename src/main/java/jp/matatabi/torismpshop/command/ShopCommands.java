package jp.matatabi.torismpshop.command;

import jp.matatabi.torismpshop.BindModeManager;
import jp.matatabi.torismpshop.ToriSmpShop;
import jp.matatabi.torismpshop.data.BackupManager;
import jp.matatabi.torismpshop.data.Lockdown;
import jp.matatabi.torismpshop.data.Messages;
import jp.matatabi.torismpshop.data.PlayerConfig;
import jp.matatabi.torismpshop.data.PlayerSettingsManager;
import jp.matatabi.torismpshop.data.ShopData;
import jp.matatabi.torismpshop.data.ShopStorage;
import jp.matatabi.torismpshop.data.UsageTracker;
import jp.matatabi.torismpshop.data.TradeLogger;
import jp.matatabi.torismpshop.gui.BindGui;
import jp.matatabi.torismpshop.gui.BindViewer;
import jp.matatabi.torismpshop.gui.ShopPickerGui;
import jp.matatabi.torismpshop.gui.ShopSettingsGui;
import jp.matatabi.torismpshop.gui.EntryListener;
import jp.matatabi.torismpshop.gui.MainMenuGui;
import jp.matatabi.torismpshop.gui.TradeGui;
import jp.matatabi.torismpshop.gui.LogViewerGui;
import jp.matatabi.torismpshop.gui.StatsGui;
import jp.matatabi.torismpshop.gui.TrashGui;
import jp.matatabi.torismpshop.util.DebugLog;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * 🧭 すべてのコマンドを1か所で処理する（plugin.yml 方式 → PlugMan で再読み込みしても壊れない）
 * /torishop <sub>、およびショートカット /tgui /tbind /tunbind /tsettings /toffline /treload /topen
 */
public class ShopCommands implements TabExecutor {

    private static final String P_BASE = "torismpshop.torishop";
    private static final String P_BIND = "torismpshop.torishop.admin.bind";
    private static final String P_UNBIND = "torismpshop.torishop.admin.unbind";
    private static final String P_GUI = "torismpshop.torishop.admin.gui";
    private static final String P_RELOAD = "torismpshop.torishop.admin.reload";
    private static final String P_SELF = "torismpshop.torishop.admin.settings.setself";
    private static final String P_SHOWALL = "torismpshop.torishop.admin.settings.setshowall";
    private static final String P_DEBUG = "torismpshop.torishop.admin.debug";
    private static final String P_LOCKDOWN = "torismpshop.torishop.admin.lockdown";
    private static final String P_OPEN = "torismpshop.torishop.admin.open";

    private static final List<String> SUBS = List.of("help", "gui", "bind", "unbind", "reload", "settings", "offline",
            "enable", "disable", "limit", "resetusage", "bindnpc", "unbindnpc", "bindblock", "unbindblock", "showbinds", "menu", "showdebugs", "trash", "backup", "lockdown", "log", "stats", "discordtest");

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        String name = cmd.getName().toLowerCase(Locale.ROOT);
        if (name.equals("topen")) {
            topen(sender, args);
            return true;
        }
        torishop(sender, expand(name, args));
        return true;
    }

    /** ショートカットを /torishop の引数に変換する */
    private static String[] expand(String name, String[] args) {
        String prefix = switch (name) {
            case "tgui" -> "gui";
            case "tbind" -> "bind";
            case "tunbind" -> "unbind";
            case "tsettings" -> "settings";
            case "toffline" -> "offline";
            case "treload" -> "reload";
            default -> null;
        };
        if (prefix == null) return args;
        String[] out = new String[args.length + 1];
        out[0] = prefix;
        System.arraycopy(args, 0, out, 1, args.length);
        return out;
    }

    private void torishop(CommandSender s, String[] a) {
        if (!s.hasPermission(P_BASE)) {
            s.sendMessage("§c権限がないよ");
            return;
        }
        if (a.length == 0) {
            HelpPages.show(s, 1);
            return;
        }
        switch (a[0].toLowerCase(Locale.ROOT)) {
            case "help" -> {
                int page = 1;
                if (a.length > 1) {
                    try {
                        page = Integer.parseInt(a[1]);
                    } catch (NumberFormatException ignored) {
                    }
                }
                HelpPages.show(s, page);
            }
            case "trash" -> {
                Player p = player(s);
                if (p != null) TrashGui.open(p, 0);
            }
            case "backup" -> {
                if (!perm(s, P_RELOAD)) return;
                BackupManager.backup(ToriSmpShop.getInstance());
                s.sendMessage("§a💾 バックアップを開始したよ（plugins/ToriSmpShop/backups）");
            }
            case "lockdown" -> lockdown(s, a);
            case "log" -> {
                if (!perm(s, "torismpshop.torishop.admin.log")) return;
                Player p = player(s);
                if (p != null) LogViewerGui.open(p, a.length > 1 ? a[1] : null);
            }
            case "stats" -> {
                if (!perm(s, "torismpshop.torishop.admin.stats")) return;
                Player p = player(s);
                if (p != null) StatsGui.open(p);
            }
            case "discordtest" -> {
                if (!perm(s, P_RELOAD)) return;
                if (!jp.matatabi.torismpshop.data.Discord.ready()) {
                    s.sendMessage("§cconfig.yml の discord.enabled と webhook-url を確認してね");
                    return;
                }
                jp.matatabi.torismpshop.data.Discord.queue("✅ ToriSmpShop のテスト通知");
                s.sendMessage("§a5秒以内に送るよ。届かないときはコンソールを確認してね");
            }
            case "showdebugs" -> {
                if (!perm(s, P_DEBUG)) return;
                Player p = player(s);
                if (p != null) {
                    p.sendMessage(DebugLog.toggle(p) ? "§b🐞 デバッグ表示を ON にしたよ（自分にだけ見えるよ）"
                            : "§7デバッグ表示を OFF にしたよ");
                }
            }
            case "gui" -> {
                if (!perm(s, P_GUI)) return;
                Player p = player(s);
                if (p != null) MainMenuGui.open(p);
            }
            case "bind" -> bind(s, a);
            case "unbind" -> {
                if (!perm(s, P_UNBIND)) return;
                Player p = player(s);
                if (p == null) return;
                BindModeManager.setUnbind(p);
                p.sendMessage("§e🗑️ 解除モード起動〜！");
                p.sendMessage("§760秒以内に §e解除したい看板 §7を右クリックしてね〜🌅");
                p.sendMessage("§8※ 自分の看板しか解除できないよ");
            }
            case "reload" -> {
                if (!perm(s, P_RELOAD)) return;
                try {
                    ShopStorage.reload();
                    PlayerSettingsManager.reload();
                    TradeLogger.configure(ToriSmpShop.getInstance());
                    Messages.load(ToriSmpShop.getInstance());
                    BackupManager.configure(ToriSmpShop.getInstance());
                    s.sendMessage(ShopStorage.isBlocked()
                            ? "§cshops.yml が壊れていて読めないよ！コンソールを確認してね（保存は止めてるよ）"
                            : "§aショップ設定とプレイヤー設定をリロードしたよ！");
                } catch (Exception e) {
                    e.printStackTrace();
                    s.sendMessage("§cリロード中にエラーが発生したよ！コンソールを確認してね。");
                }
            }
            case "settings" -> settings(s, a, 1, false);
            case "offline" -> settings(s, a, a.length > 1 && a[1].equalsIgnoreCase("settings") ? 2 : 1, true);
            case "enable", "disable" -> {
                boolean on = a[0].equalsIgnoreCase("enable");
                if (a.length < 2) {
                    pick(s, on ? ShopPickerGui.Purpose.ENABLE : ShopPickerGui.Purpose.DISABLE);
                    return;
                }
                ShopData shop = manageable(s, a, 1);
                if (shop == null) return;
                shop.setEnabled(on);
                ShopStorage.save(shop);
                s.sendMessage(on ? "§a▶ 取引を有効にしたよ" : "§e⏸ 取引を無効にしたよ（削除はしてないよ）");
            }
            case "menu" -> {
                if (a.length < 2) {
                    pick(s, ShopPickerGui.Purpose.SETTINGS);
                    return;
                }
                Player p = player(s);
                ShopData shop = p == null ? null : manageable(s, a, 1);
                if (shop != null) ShopSettingsGui.open(p, shop);
            }
            case "limit" -> {
                if (a.length < 2) pick(s, ShopPickerGui.Purpose.SETTINGS);
                else limit(s, a);
            }
            case "resetusage" -> {
                if (a.length < 2) {
                    pick(s, ShopPickerGui.Purpose.RESET);
                    return;
                }
                ShopData shop = manageable(s, a, 1);
                if (shop == null) return;
                if (a.length > 2) {
                    OfflinePlayer target = Bukkit.getOfflinePlayer(a[2]);
                    UsageTracker.reset(shop.getId(), target.getUniqueId());
                    s.sendMessage("§a" + a[2] + " の利用回数をリセットしたよ");
                } else {
                    UsageTracker.reset(shop.getId());
                    s.sendMessage("§a全員の利用回数・クールダウンをリセットしたよ");
                }
            }
            case "bindnpc", "bindblock" -> {
                if (!perm(s, P_BIND)) return;
                Player p = player(s);
                if (p == null) return;
                boolean npc = a[0].equalsIgnoreCase("bindnpc");
                if (a.length < 2) {
                    ShopPickerGui.open(p, npc ? ShopPickerGui.Purpose.BIND_NPC : ShopPickerGui.Purpose.BIND_BLOCK);
                    return;
                }
                ShopData shop = manageable(s, a, 1);
                if (shop == null) return;
                EntryListener.start(p, npc ? EntryListener.Kind.BIND_ENTITY : EntryListener.Kind.BIND_BLOCK, shop.getId());
                p.sendMessage(npc ? "§a🔗 60秒以内に、紐付けたいNPCを右クリックしてね"
                        : "§a🔗 60秒以内に、紐付けたいブロックを右クリックしてね（感圧板もOK）");
            }
            case "showbinds" -> {
                if (!perm(s, P_BIND)) return;
                Player p = player(s);
                if (p == null) return;
                p.sendMessage(BindViewer.toggle(p)
                        ? "§b✨ 紐付け先の表示を ON にしたよ（自分にだけ見えるよ。もう一度打つと OFF）"
                        : "§7紐付け先の表示を OFF にしたよ");
            }
            case "unbindnpc", "unbindblock" -> {
                if (!perm(s, P_UNBIND)) return;
                Player p = player(s);
                if (p == null) return;
                boolean npc = a[0].equalsIgnoreCase("unbindnpc");
                EntryListener.start(p, npc ? EntryListener.Kind.UNBIND_ENTITY : EntryListener.Kind.UNBIND_BLOCK, null);
                p.sendMessage(npc ? "§e🗑 60秒以内に、解除したいNPCを右クリックしてね"
                        : "§e🗑 60秒以内に、解除したいブロックを右クリックしてね");
            }
            default -> HelpPages.show(s, 1);
        }
    }

    private void bind(CommandSender s, String[] a) {
        if (!perm(s, P_BIND)) return;
        Player p = player(s);
        if (p == null) return;

        if (a.length == 1) {
            BindGui.open(p);
            return;
        }
        if (a[1].equalsIgnoreCase("cancel")) {
            BindModeManager.clear(p);
            EntryListener.clear(p);
            p.sendMessage("§7紐付けモードをキャンセルしたよ");
            return;
        }
        if (a[1].equalsIgnoreCase("name")) {
            if (a.length < 3) {
                p.sendMessage("§c使い方: /torishop bind name <表示名>");
                return;
            }
            String newName = String.join(" ", Arrays.copyOfRange(a, 2, a.length));
            if (newName.length() > 12) {
                p.sendMessage("§c表示名は12文字以内にしてね💦（今: " + newName.length() + "文字）");
                return;
            }
            BindModeManager.setRenameOnly(p, newName);
            p.sendMessage("§a✏️ 表示名変更モード開始！");
            p.sendMessage("§760秒以内に §f変更したい看板をクリック §7してね〜🌅");
            p.sendMessage("§7新しい表示名: §b[" + newName + "]");
            p.sendMessage("§7キャンセルは §e/torishop bind cancel");
            return;
        }
        if (a.length < 3) {
            p.sendMessage("§c使い方: /torishop bind <取引ID> <表示名>");
            return;
        }
        String id = a[1];
        String displayName = String.join(" ", Arrays.copyOfRange(a, 2, a.length));
        if (displayName.length() > 12) {
            p.sendMessage("§c表示名は12文字以内にしてね💦（今: " + displayName.length() + "文字）");
            return;
        }
        ShopData shop = ShopStorage.getById(id);
        if (shop == null) {
            p.sendMessage("§cそのID (§f" + id + "§c) の取引は見つからないよ💦");
            return;
        }
        if (!shop.getOwnerUuid().equals(p.getUniqueId())) {
            p.sendMessage("§c自分の取引しか bind できないよ〜🙈");
            return;
        }
        BindModeManager.setNewBind(p, id, displayName);
        p.sendMessage("§a✅ Bind モード開始！");
        p.sendMessage("§7次にクリックした看板に §f[" + displayName + "] §7を紐付けるよ🔗");
        p.sendMessage("§7キャンセルは §e/torishop bind cancel §7でどうぞ〜");
    }

    private void settings(CommandSender s, String[] a, int i, boolean offline) {
        if (a.length < i + 3) {
            s.sendMessage("§c使い方: /torishop " + (offline ? "offline settings" : "settings")
                    + " <setself|setshowall> <MCID> <true|false>");
            return;
        }
        String what = a[i].toLowerCase(Locale.ROOT);
        boolean self = what.equals("setself");
        if (!self && !what.equals("setshowall")) {
            s.sendMessage("§csetself か setshowall を指定してね");
            return;
        }
        if (!perm(s, self ? P_SELF : P_SHOWALL)) return;

        Boolean value = parseBool(a[i + 2]);
        if (value == null) {
            s.sendMessage("§ctrue か false で指定してね");
            return;
        }
        OfflinePlayer target;
        if (offline) {
            target = Bukkit.getOfflinePlayer(a[i + 1]);
        } else {
            target = Bukkit.getPlayerExact(a[i + 1]);
            if (target == null) {
                s.sendMessage("§cそのプレイヤーはオンラインじゃないよ！");
                return;
            }
        }
        PlayerConfig config = PlayerSettingsManager.get(target.getUniqueId());
        if (self) config.setAllowSelfTrade(value);
        else PlayerSettingsManager.setShowAllTrades(target.getUniqueId(), value);
        try {
            PlayerSettingsManager.save();
            s.sendMessage("§a" + target.getName() + " の設定を " + value + " にしたよ！");
        } catch (java.io.IOException e) {
            e.printStackTrace();
            s.sendMessage("§c保存に失敗したよ！");
        }
    }

    private void limit(CommandSender s, String[] a) {
        ShopData shop = manageable(s, a, 1);
        if (shop == null) return;
        if (a.length < 3) {
            s.sendMessage("§7今の設定: 1人あたり " + (shop.effectiveLimit() == 0 ? "無制限" : shop.effectiveLimit() + "回")
                    + " / クールダウン " + (shop.effectiveCooldown() == 0 ? "なし" : shop.effectiveCooldown() + "秒"));
            s.sendMessage("§c変更: /torishop limit <取引ID> <回数(0=無制限)> [クールダウン秒(0=なし)]");
            return;
        }
        try {
            int count = Integer.parseInt(a[2]);
            int cool = a.length > 3 ? Integer.parseInt(a[3]) : shop.getCooldownSec();
            if (count < 0 || cool < 0) throw new NumberFormatException();
            shop.setLimitPerPlayer(count);
            shop.setCooldownSec(cool);
            shop.setLimitOn(count > 0);
            shop.setCooldownOn(cool > 0);
            ShopStorage.save(shop);
            s.sendMessage("§a設定したよ: 1人あたり " + (count == 0 ? "無制限" : count + "回")
                    + " / クールダウン " + (cool == 0 ? "なし" : cool + "秒"));
        } catch (NumberFormatException e) {
            s.sendMessage("§c数字（0以上の整数）で指定してね");
        }
    }

    private void topen(CommandSender s, String[] a) {
        if (!s.hasPermission(P_OPEN)) {
            s.sendMessage("§c権限がないよ");
            return;
        }
        if (a.length < 2) {
            s.sendMessage("§c使い方: /topen <取引ID> <プレイヤー名>");
            return;
        }
        Player target = Bukkit.getPlayerExact(a[1]);
        if (target == null) {
            s.sendMessage("§cそのプレイヤーはオンラインじゃないよ！");
            return;
        }
        ShopData shop = ShopStorage.findByIdOrPrefix(a[0]);
        if (shop == null) {
            s.sendMessage("§cこの取引は見つからないよ💦");
            return;
        }
        // Folia: 対象プレイヤーのスレッドでGUIを開く
        target.getScheduler().run(ToriSmpShop.getInstance(), t -> TradeGui.open(target, shop), null);
    }

    /** 緊急停止。OPだけでは使えず、権限を付与された人（とコンソール）のみ */
    private void lockdown(CommandSender s, String[] a) {
        if (!(s instanceof org.bukkit.command.ConsoleCommandSender) && !perm(s, P_LOCKDOWN)) return;
        String mode = a.length > 1 ? a[1].toLowerCase(Locale.ROOT) : "status";
        switch (mode) {
            case "on" -> {
                String reason = a.length > 2 ? String.join(" ", Arrays.copyOfRange(a, 2, a.length)) : "";
                Lockdown.set(true, reason);
                // 開いている取引画面を閉じる
                for (Player p : Bukkit.getOnlinePlayers()) {
                    p.getScheduler().run(ToriSmpShop.getInstance(), t -> {
                        if (TradeGui.getViewingShopId(p) != null) p.closeInventory();
                    }, null);
                }
                s.sendMessage("§c🚨 緊急停止をONにしたよ。すべての取引が止まったよ");
                ToriSmpShop.getInstance().getLogger().warning("緊急停止ON by " + s.getName() + " : " + Lockdown.reason());
            }
            case "off" -> {
                Lockdown.set(false, "");
                s.sendMessage("§a緊急停止を解除したよ");
                ToriSmpShop.getInstance().getLogger().warning("緊急停止OFF by " + s.getName());
            }
            default -> s.sendMessage((Lockdown.isActive() ? "§c緊急停止中: " + Lockdown.reason() : "§a通常稼働中")
                    + " §7(/torishop lockdown on [理由] | off)");
        }
    }

    /** 取引IDを省略したときは、GUIで選ぶ */
    private static void pick(CommandSender s, ShopPickerGui.Purpose purpose) {
        Player p = player(s);
        if (p != null) ShopPickerGui.open(p, purpose);
    }

    private static boolean perm(CommandSender s, String perm) {
        if (s.hasPermission(perm)) return true;
        s.sendMessage("§c権限がないよ");
        return false;
    }

    private static Player player(CommandSender s) {
        if (s instanceof Player p) return p;
        s.sendMessage("§cプレイヤーだけ使えるコマンドだよ！");
        return null;
    }

    /** a[i] の取引IDを探し、自分の取引か manageall 権限（コンソールは常にOK）がある場合だけ返す */
    private static ShopData manageable(CommandSender s, String[] a, int i) {
        if (a.length <= i) {
            s.sendMessage("§c取引IDを指定してね");
            return null;
        }
        ShopData shop = ShopStorage.findByIdOrPrefix(a[i]);
        if (shop == null) {
            s.sendMessage("§cそのIDの取引は見つからないよ💦");
            return null;
        }
        if (s instanceof Player p && !shop.canManage(p)) {
            s.sendMessage("§c他の人の取引は変更できないよ🙈");
            return null;
        }
        return shop;
    }

    private static Boolean parseBool(String v) {
        return switch (v.toLowerCase(Locale.ROOT)) {
            case "true", "on", "yes" -> true;
            case "false", "off", "no" -> false;
            default -> null;
        };
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String label, String[] args) {
        String name = cmd.getName().toLowerCase(Locale.ROOT);
        if (!s.hasPermission(P_BASE)) return List.of();
        if (name.equals("topen")) {
            if (!s.hasPermission(P_OPEN)) return List.of();
            if (args.length == 1) return filter(shopIds(), args[0]);
            if (args.length == 2) return filter(onlineNames(), args[1]);
            return List.of();
        }
        String[] a = expand(name, args);
        if (a.length <= 1) return filter(SUBS, a.length == 0 ? "" : a[0]);

        String sub = a[0].toLowerCase(Locale.ROOT);
        String cur = a[a.length - 1];
        switch (sub) {
            case "log" -> {
                if (a.length == 2) return filter(onlineNames(), cur);
            }
            case "help" -> {
                if (a.length == 2) {
                    List<String> pages = new ArrayList<>();
                    for (int i = 1; i <= HelpPages.count(); i++) pages.add(String.valueOf(i));
                    return filter(pages, cur);
                }
            }
            case "lockdown" -> {
                if (a.length == 2) return filter(List.of("on", "off", "status"), cur);
            }
            case "enable", "disable", "limit", "resetusage", "bindnpc", "bindblock", "menu" -> {
                if (a.length == 2) return filter(shopIds(), cur);
                if (a.length == 3 && sub.equals("resetusage")) return filter(onlineNames(), cur);
            }
            case "bind" -> {
                if (a.length == 2) {
                    List<String> l = new ArrayList<>(shopIds());
                    l.add("name");
                    l.add("cancel");
                    return filter(l, cur);
                }
            }
            case "settings", "offline" -> {
                boolean off = sub.equals("offline");
                int i = off && a.length > 1 && a[1].equalsIgnoreCase("settings") ? 2 : 1;
                if (off && a.length == 2) return filter(List.of("settings", "setself", "setshowall"), cur);
                if (a.length == i + 1) return filter(List.of("setself", "setshowall"), cur);
                if (a.length == i + 2) return filter(off ? List.of() : onlineNames(), cur);
                if (a.length == i + 3) return filter(List.of("true", "false"), cur);
            }
            default -> {
            }
        }
        return List.of();
    }

    private static List<String> shopIds() {
        List<String> l = new ArrayList<>();
        for (ShopData sd : ShopStorage.getAll()) l.add(sd.getId());
        return l;
    }

    private static List<String> onlineNames() {
        List<String> l = new ArrayList<>();
        for (Player p : Bukkit.getOnlinePlayers()) l.add(p.getName());
        return l;
    }

    private static List<String> filter(List<String> src, String prefix) {
        String p = prefix.toLowerCase(Locale.ROOT);
        List<String> out = new ArrayList<>();
        for (String x : src) if (x.toLowerCase(Locale.ROOT).startsWith(p)) out.add(x);
        return out;
    }
}
