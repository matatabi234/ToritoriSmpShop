package jp.matatabi.torismpshop.gui;

import jp.matatabi.torismpshop.ToriSmpShop;
import jp.matatabi.torismpshop.data.History;
import jp.matatabi.torismpshop.data.MoneyUtil;
import jp.matatabi.torismpshop.data.TradeRules;
import jp.matatabi.torismpshop.util.AsyncWriter;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;

import java.io.File;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

/** 📜 ゲーム内の取引ログ閲覧 */
public final class LogViewerGui {
    private LogViewerGui() {}

    private static final int PER_PAGE = 45;

    /** 絞り込み条件。days は 0 なら全期間 */
    private record Filter(String player, String shopId, int days) {}

    public static void open(Player player, String target) {
        load(player, new Filter(target, null, 7), 0);
    }

    private static void load(Player player, Filter f, int page) {
        History.search(f.player(), f.shopId(), f.days(), page * PER_PAGE, PER_PAGE + 1, rows ->
                player.getScheduler().run(ToriSmpShop.getInstance(), t -> {
                    if (rows == null) player.sendMessage("§cログを読めなかったよ💦 コンソールを確認してね");
                    else show(player, f, page, rows);
                }, null));
    }

    private static void show(Player player, Filter f, int page, List<History.Entry> rows) {
        boolean more = rows.size() > PER_PAGE;
        Inventory inv = GuiHolder.create(54, Component.text("§8📜 ログ閲覧 " + (page + 1) + "ページ"), e -> {
            int slot = e.getRawSlot();
            if (slot >= 0 && slot < PER_PAGE && slot < rows.size()) {
                History.Entry row = rows.get(slot);
                if (e.isRightClick()) load(player, new Filter(row.player(), f.shopId(), f.days()), 0);
                else load(player, new Filter(f.player(), row.shopId(), f.days()), 0);
            } else if (slot == 45 && page > 0) {
                load(player, f, page - 1);
            } else if (slot == 53 && more) {
                load(player, f, page + 1);
            } else if (slot == 47) {
                int days = f.days() == 1 ? 7 : f.days() == 7 ? 30 : f.days() == 30 ? 0 : 1;
                load(player, new Filter(f.player(), f.shopId(), days), 0);
            } else if (slot == 48) {
                ChatPrompt.ask(player, "§eプレイヤー名を入力してね（「-」で絞り込み解除）", input -> {
                    String name = input.equalsIgnoreCase("cancel") ? f.player()
                            : input.equals("-") ? null : input.trim();
                    load(player, new Filter(name, f.shopId(), f.days()), 0);
                });
            } else if (slot == 49) {
                load(player, new Filter(null, null, f.days()), 0);
            } else if (slot == 50) {
                export(player, f);
            } else if (slot == 51) {
                if (player.hasPermission("torismpshop.torishop.admin.stats")) StatsGui.open(player);
            }
        });
        for (int i = 0; i < PER_PAGE && i < rows.size(); i++) {
            History.Entry r = rows.get(i);
            List<String> lore = new ArrayList<>();
            lore.add("§7" + TradeRules.format(r.time()));
            lore.add("§7取引: §f" + r.shopName() + (r.times() > 1 ? " §e×" + r.times() : ""));
            lore.add("§c支払い(1回分): §f" + r.pay());
            lore.add("§a受取(1回分): §f" + r.receive());
            if (r.paid() > 0) lore.add("§7支払った合計: §6" + money(r.paid()));
            if (r.received() > 0) lore.add("§7受け取った合計: §6" + money(r.received()));
            lore.add("§e左クリック: この取引で絞る");
            lore.add("§e右クリック: この人で絞る");
            inv.setItem(i, Icons.of(Material.PAPER, "§f" + r.player(), lore.toArray(new String[0])));
        }
        if (rows.isEmpty()) inv.setItem(22, Icons.of(Material.BARRIER, "§7該当するログがないよ"));
        if (page > 0) inv.setItem(45, Icons.of(Material.ARROW, "§e前のページ"));
        if (more) inv.setItem(53, Icons.of(Material.ARROW, "§e次のページ"));
        inv.setItem(47, Icons.of(Material.CLOCK, "§e期間: " + (f.days() == 0 ? "全部" : f.days() == 1 ? "今日" : f.days() + "日間"),
                "§e▶ クリックで切り替え"));
        inv.setItem(48, Icons.of(Material.PLAYER_HEAD, "§eプレイヤー: " + (f.player() == null ? "全員" : f.player()),
                "§e▶ クリックで入力"));
        inv.setItem(49, Icons.of(Material.BARRIER, "§c絞り込みを解除",
                "§7取引の絞り込み: " + (f.shopId() == null ? "なし" : "あり")));
        inv.setItem(50, Icons.of(Material.WRITABLE_BOOK, "§b💾 テキストに書き出す", "§7今の条件で最大10000件"));
        inv.setItem(51, Icons.of(Material.MAP, "§b📊 統計を見る"));
        player.openInventory(inv);
    }

    private static void export(Player player, Filter f) {
        History.search(f.player(), f.shopId(), f.days(), 0, 10000, rows -> {
            if (rows == null) return;
            StringBuilder text = new StringBuilder();
            for (History.Entry r : rows) {
                text.append(TradeRules.format(r.time())).append(" | ").append(r.player())
                        .append(" | ").append(r.shopName()).append(" (").append(r.shopId()).append(")")
                        .append(" x").append(r.times())
                        .append(" | pay: ").append(r.pay()).append(" | receive: ").append(r.receive())
                        .append(" | paid: ").append(money(r.paid())).append(" | received: ").append(money(r.received()))
                        .append(System.lineSeparator());
            }
            File dir = new File(ToriSmpShop.getInstance().getDataFolder(), "logs");
            File out = new File(dir, "export-" + System.currentTimeMillis() + ".txt");
            String result;
            try {
                Files.createDirectories(dir.toPath());
                Files.writeString(out.toPath(), text.toString(), StandardCharsets.UTF_8);
                result = "§a💾 " + rows.size() + " 件を書き出したよ: logs/" + out.getName();
            } catch (IOException ex) {
                ex.printStackTrace();
                result = "§c書き出しに失敗したよ💦";
            }
            String message = result;
            player.getScheduler().run(ToriSmpShop.getInstance(), t -> player.sendMessage(message), null);
        });
    }

    static String money(double v) {
        return MoneyUtil.format(BigDecimal.valueOf(v));
    }
}
