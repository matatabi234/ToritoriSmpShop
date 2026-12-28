package jp.matatabi.torismpshop.gui;

import jp.matatabi.torismpshop.ToriSmpShop;
import jp.matatabi.torismpshop.data.History;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;

import java.util.List;

/** 📊 統計（取引ランキング / プレイヤーランキング） */
public final class StatsGui {
    private StatsGui() {}

    public static void open(Player player) {
        load(player, false, 7);
    }

    private static void load(Player player, boolean byPlayer, int days) {
        History.ranking(byPlayer, days, rows -> player.getScheduler().run(ToriSmpShop.getInstance(), t -> {
            if (rows == null) player.sendMessage("§c統計を読めなかったよ💦 コンソールを確認してね");
            else show(player, byPlayer, days, rows);
        }, null));
    }

    private static void show(Player player, boolean byPlayer, int days, List<History.Rank> rows) {
        Inventory inv = GuiHolder.create(54, Component.text("§8📊 統計"), e -> {
            int slot = e.getRawSlot();
            if (slot == 47) load(player, byPlayer, days == 1 ? 7 : days == 7 ? 30 : days == 30 ? 0 : 1);
            else if (slot == 49) load(player, !byPlayer, days);
        });
        for (int i = 0; i < rows.size() && i < 45; i++) {
            History.Rank r = rows.get(i);
            inv.setItem(i, Icons.of(byPlayer ? Material.PLAYER_HEAD : Material.EMERALD,
                    "§e" + (i + 1) + "位 §f" + r.name(),
                    "§7取引回数: §f" + r.uses(),
                    "§7支払われたお金: §6" + LogViewerGui.money(r.paid()),
                    "§7受け取られたお金: §6" + LogViewerGui.money(r.received())));
        }
        boolean enabled = ToriSmpShop.getInstance().getConfig().getBoolean("stats.enabled", true);
        if (rows.isEmpty()) inv.setItem(22, Icons.of(Material.BARRIER, "§7まだ記録がないよ",
                enabled ? "§7取引があると表示されるよ" : "§cstats.enabled が false だよ"));
        inv.setItem(47, Icons.of(Material.CLOCK, "§e期間: " + (days == 0 ? "全部" : days == 1 ? "今日" : days + "日間"),
                "§e▶ クリックで切り替え"));
        inv.setItem(49, Icons.of(Material.COMPASS, "§e表示: " + (byPlayer ? "プレイヤー別" : "取引別"), "§e▶ クリックで切り替え"));
        player.openInventory(inv);
    }
}
