package jp.matatabi.torismpshop.gui;

import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;

/**
 * 🎨 カスタムアイテム追加GUIのクリック処理
 *
 * 🛡️ アイテムを GUI に「入れる」方式をやめた：
 *   - インベントリ内のアイテムをクリック、または カーソルに持って枠をクリック
 *   → 見本（コピー）を登録するだけで、実物は一切動かさない
 *   → 閉じても消えない / 枠から取り出して増殖、ができない
 */
public class CustomItemSelectGuiListener implements Listener {

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!GuiHolder.isGui(event.getView().getTopInventory())) return;
        String titleStr = PlainTextComponentSerializer.plainText().serialize(event.getView().title());
        if (!titleStr.contains("➕ カスタムアイテム追加")) return;

        event.setCancelled(true);   // 何も動かさない
        if (!(event.getWhoClicked() instanceof Player player)) return;

        org.bukkit.inventory.Inventory top = event.getView().getTopInventory();

        // ===== 自分のインベントリをクリック → そのアイテムを見本にする =====
        if (event.getClickedInventory() == event.getView().getBottomInventory()) {
            ItemStack clicked = event.getCurrentItem();
            if (clicked != null && !clicked.getType().isAir()) {
                setTemplate(player, clicked, top);
            }
            return;
        }
        if (event.getClickedInventory() != top) return;

        int slot = event.getRawSlot();

        if (slot == CustomItemSelectGui.SLOT_ITEM) {
            ItemStack cursor = event.getCursor();
            if (cursor != null && !cursor.getType().isAir()) {
                setTemplate(player, cursor, top);
            } else {
                player.sendMessage("§e💡 下の自分のインベントリから、登録したいアイテムをクリックしてね");
            }
            return;
        }

        if (slot == CustomItemSelectGui.SLOT_AMOUNT) {
            ItemAddListener.startAmountInput(player);
            return;
        }
        if (slot == CustomItemSelectGui.SLOT_CONFIRM) {
            ItemAddListener.confirm(player);
            return;
        }
        if (slot == CustomItemSelectGui.SLOT_CANCEL) {
            ItemAddListener.cancel(player);
        }
    }

    private void setTemplate(Player player, ItemStack source, org.bukkit.inventory.Inventory top) {
        ItemStack template = source.clone();
        template.setAmount(1);
        NewItemSession.setTempItem(player, template);
        top.setItem(CustomItemSelectGui.SLOT_ITEM, CustomItemSelectGui.createItemButton(player));
        player.sendMessage("§a🎁 アイテムを登録したよ！個数を決めて「決定」を押してね🌅");
    }
}
