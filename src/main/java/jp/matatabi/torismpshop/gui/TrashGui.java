package jp.matatabi.torismpshop.gui;

import jp.matatabi.torismpshop.data.ShopData;
import jp.matatabi.torismpshop.data.ShopStorage;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;

/** ♻ ごみ箱（削除した取引の復元） */
public final class TrashGui {
    private static final int PER_PAGE = 45;
    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
            .withZone(ZoneId.systemDefault());

    private TrashGui() {}

    public static void open(Player player, int requestedPage) {
        List<ShopStorage.Deleted> list = ShopStorage.getTrash();
        list.removeIf(d -> !d.shop().canManage(player));
        int pages = Math.max(1, (list.size() + PER_PAGE - 1) / PER_PAGE);
        int page = Math.max(0, Math.min(requestedPage, pages - 1));
        int start = page * PER_PAGE;

        Inventory inv = GuiHolder.create(54, Component.text("§8♻ ごみ箱"), e -> {
            int slot = e.getRawSlot();
            if (slot == 45) open(player, page - 1);
            else if (slot == 49) ShopListGui.open(player);
            else if (slot == 53) open(player, page + 1);
            else if (slot < PER_PAGE && start + slot < list.size()) {
                ShopData shop = list.get(start + slot).shop();
                if (shop.canManage(player) && ShopStorage.restore(shop.getId())) {
                    player.sendMessage("§a♻ 「" + shop.label() + "」を復元したよ");
                }
                open(player, page);
            }
        });
        for (int i = 0; i < PER_PAGE && start + i < list.size(); i++) {
            ShopStorage.Deleted d = list.get(start + i);
            inv.setItem(i, Icons.shop(d.shop(),
                    "§7削除: " + FMT.format(Instant.ofEpochMilli(d.deletedAt())), "§e▶ クリックで復元"));
        }
        if (list.isEmpty()) inv.setItem(22, Icons.of(Material.BARRIER, "§7ごみ箱は空だよ"));
        if (page > 0) inv.setItem(45, Icons.of(Material.ARROW, "§e⬅ 前のページ"));
        inv.setItem(49, Icons.of(Material.OAK_DOOR, "§e⬅ 取引一覧へ"));
        if (page < pages - 1) inv.setItem(53, Icons.of(Material.ARROW, "§e次のページ ➡"));
        player.openInventory(inv);
    }
}
