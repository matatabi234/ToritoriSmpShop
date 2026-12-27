package jp.matatabi.torismpshop.gui;

import jp.matatabi.torismpshop.data.ShopData;
import jp.matatabi.torismpshop.data.ShopStorage;
import jp.matatabi.torismpshop.data.TradeItem;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.List;

/** 🔍 取引の詳細（閲覧専用） */
public final class ShopDetailGui {
    private static final int SLOT_BACK = 45;
    private static final int SLOT_SETTINGS = 53;

    private ShopDetailGui() {}

    public static void open(Player player, ShopData shop) {
        String id = shop.getId();
        Inventory inv = GuiHolder.create(54, Component.text("§1🔍 取引の詳細（閲覧のみ）"), e -> {
            if (e.getRawSlot() == SLOT_BACK) ShopListGui.open(player);
            if (e.getRawSlot() == SLOT_SETTINGS) {
                ShopData now = ShopStorage.getById(id);
                if (now != null && now.canManage(player)) ShopSettingsGui.open(player, now);
            }
        });
        for (int i = 18; i < 27; i++) inv.setItem(i, Icons.of(Material.GRAY_STAINED_GLASS_PANE, "§7上: 支払い / 下: 受取"));
        inv.setItem(22, Icons.shop(shop, shop.isEnabled() ? "§a現在: 有効" : "§c現在: 無効"));
        place(inv, shop.getPayItems(), 0, true);
        place(inv, shop.getReceiveItems(), 27, false);
        inv.setItem(SLOT_BACK, Icons.of(Material.OAK_DOOR, "§e⬅ 取引一覧へ戻る"));
        if (shop.canManage(player)) {
            inv.setItem(SLOT_SETTINGS, Icons.of(Material.COMPARATOR, "§b⚙ 取引の設定", "§7有効/無効・回数制限・クールダウン"));
        }
        player.openInventory(inv);
    }

    private static void place(Inventory inv, List<TradeItem> items, int start, boolean pay) {
        for (int i = 0; i < items.size() && i < 18; i++) {
            TradeItem t = items.get(i);
            ItemStack icon;
            if (t.isMoney()) {
                icon = MoneyGui.icon(t.getMoney(), pay);
            } else {
                icon = t.getItemStack().clone();
                icon.setAmount(Math.max(1, Math.min(t.getAmount(), icon.getMaxStackSize())));
                var meta = icon.getItemMeta();
                var lore = meta.lore() == null ? new java.util.ArrayList<Component>() : new java.util.ArrayList<>(meta.lore());
                lore.add(Component.text("§7必要数/受取数: §f" + t.getAmount()));
                meta.lore(lore);
                icon.setItemMeta(meta);
            }
            inv.setItem(start + i, icon);
        }
    }
}
