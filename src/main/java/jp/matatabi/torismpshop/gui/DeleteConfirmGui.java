package jp.matatabi.torismpshop.gui;

import jp.matatabi.torismpshop.data.ShopData;
import jp.matatabi.torismpshop.data.ShopStorage;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;

/** 🗑 削除の確認 */
public final class DeleteConfirmGui {
    private DeleteConfirmGui() {}

    public static void open(Player player, ShopData shop) {
        String id = shop.getId();
        Inventory inv = GuiHolder.create(27, Component.text("§4🗑 この取引を削除する？"), e -> {
            if (e.getRawSlot() == 11) {
                ShopData now = ShopStorage.getById(id);
                if (now != null && now.canManage(player)) {
                    ShopStorage.delete(id);
                    player.sendMessage("§c🗑 削除したよ。§7ごみ箱（/torishop trash）から戻せるよ");
                }
                ShopListGui.open(player);
            } else if (e.getRawSlot() == 15) {
                ShopListGui.open(player);
            }
        });
        Icons.fill(inv);
        inv.setItem(11, Icons.of(Material.LIME_CONCRETE, "§a削除する"));
        inv.setItem(13, Icons.shop(shop));
        inv.setItem(15, Icons.of(Material.RED_CONCRETE, "§cやめる"));
        player.openInventory(inv);
    }
}
