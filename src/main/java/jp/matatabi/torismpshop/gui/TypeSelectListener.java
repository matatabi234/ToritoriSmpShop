package jp.matatabi.torismpshop.gui;

import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;

import java.math.BigDecimal;

/** ➕ 種類選択GUIのクリック処理 */
public class TypeSelectListener implements Listener {

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!GuiHolder.isGui(event.getView().getTopInventory())) return;
        String title = PlainTextComponentSerializer.plainText().serialize(event.getView().title());
        if (!title.contains("追加する種類を選ぼう")) return;

        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) return;
        if (event.getClickedInventory() != event.getView().getTopInventory()) return;

        switch (event.getRawSlot()) {
            case TypeSelectGui.SLOT_ITEM -> {
                NewItemSession.clearTempMaterial(player);
                NewItemSession.clearTempAmount(player);
                NewItemSession.clearEditingIndex(player);
                ItemAddGui.open(player);
            }
            case TypeSelectGui.SLOT_MONEY -> {
                NewItemSession.clearEditingIndex(player);
                NewItemSession.setTempMoney(player, BigDecimal.ZERO);
                MoneyGui.open(player);
            }
            case TypeSelectGui.SLOT_BACK -> {
                NewItemSession.EditTarget target = NewItemSession.getEditTarget(player);
                if (target != null) TradeItemListGui.open(player, target); else player.closeInventory();
            }
            default -> { }
        }
    }
}
