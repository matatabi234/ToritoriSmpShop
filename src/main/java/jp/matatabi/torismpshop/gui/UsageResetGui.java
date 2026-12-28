package jp.matatabi.torismpshop.gui;

import jp.matatabi.torismpshop.data.ShopData;
import jp.matatabi.torismpshop.data.ShopStorage;
import jp.matatabi.torismpshop.data.UsageTracker;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** ♻ 利用回数のリセット（プレイヤー個別 / 全員） */
public final class UsageResetGui {
    private static final int PER_PAGE = 45;

    private UsageResetGui() {}

    public static void open(Player player, ShopData shop, int requestedPage) {
        String id = shop.getId();
        UsageTracker.roll(shop);
        Map<UUID, Long> counts = UsageTracker.counts(id);
        List<UUID> users = new ArrayList<>(counts.keySet());
        int pages = Math.max(1, (users.size() + PER_PAGE - 1) / PER_PAGE);
        int page = Math.max(0, Math.min(requestedPage, pages - 1));
        int start = page * PER_PAGE;

        Inventory inv = GuiHolder.create(54, Component.text("§8♻ 利用回数のリセット"), e -> {
            ShopData now = ShopStorage.getById(id);
            if (now == null || !now.canManage(player)) {
                player.closeInventory();
                return;
            }
            int slot = e.getRawSlot();
            if (slot < PER_PAGE && start + slot < users.size()) {
                UsageTracker.reset(id, users.get(start + slot));
                player.sendMessage("§a♻ そのプレイヤーの利用回数をリセットしたよ");
                open(player, now, page);
            } else if (slot == 45) {
                open(player, now, page - 1);
            } else if (slot == 49) {
                ShopSettingsGui.open(player, now);
            } else if (slot == 51) {
                if (!e.isShiftClick()) {
                    player.sendMessage("§e全員をリセットするには Shift+クリックしてね");
                    return;
                }
                UsageTracker.reset(id);
                player.sendMessage("§a♻ 全員の利用回数をリセットしたよ");
                open(player, now, 0);
            } else if (slot == 53) {
                open(player, now, page + 1);
            }
        });
        for (int i = 0; i < PER_PAGE && start + i < users.size(); i++) {
            UUID u = users.get(start + i);
            String name = Bukkit.getOfflinePlayer(u).getName();
            ItemStack head = Icons.of(Material.PLAYER_HEAD, "§f" + (name == null ? u.toString() : name),
                    "§7利用回数: §f" + counts.get(u), "§e▶ クリックでこの人をリセット");
            if (head.getItemMeta() instanceof SkullMeta meta) {
                meta.setOwningPlayer(Bukkit.getOfflinePlayer(u));
                head.setItemMeta(meta);
            }
            inv.setItem(i, head);
        }
        if (users.isEmpty()) inv.setItem(22, Icons.of(Material.BARRIER, "§7まだ利用した人はいないよ"));
        if (page > 0) inv.setItem(45, Icons.of(Material.ARROW, "§e⬅ 前のページ"));
        inv.setItem(49, Icons.of(Material.OAK_DOOR, "§e⬅ 設定へ戻る"));
        inv.setItem(51, Icons.of(Material.LAVA_BUCKET, "§c全員リセット", "§7Shift+クリックで実行"));
        if (page < pages - 1) inv.setItem(53, Icons.of(Material.ARROW, "§e次のページ ➡"));
        player.openInventory(inv);
    }
}
