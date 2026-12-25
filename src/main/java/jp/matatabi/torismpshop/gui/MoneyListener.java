package jp.matatabi.torismpshop.gui;

import jp.matatabi.torismpshop.data.MoneyUtil;
import jp.matatabi.torismpshop.data.TradeItem;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;

import java.math.BigDecimal;

/** 💰 お金設定GUIのクリック処理 */
public class MoneyListener implements Listener {

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!GuiHolder.isGui(event.getView().getTopInventory())) return;
        String title = PlainTextComponentSerializer.plainText().serialize(event.getView().title());
        if (!title.contains("お金設定")) return;

        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) return;
        if (event.getClickedInventory() != event.getView().getTopInventory()) return;

        int slot = event.getRawSlot();
        BigDecimal current = NewItemSession.getTempMoney(player);

        // ===== ＋ / － =====
        int plusIdx = slot - MoneyGui.SLOT_PLUS_START;
        int minusIdx = slot - MoneyGui.SLOT_MINUS_START;
        if (plusIdx >= 0 && plusIdx < MoneyGui.STEPS.length) {
            change(player, event, current.add(BigDecimal.valueOf(MoneyGui.STEPS[plusIdx])));
            return;
        }
        if (minusIdx >= 0 && minusIdx < MoneyGui.STEPS.length) {
            change(player, event, current.subtract(BigDecimal.valueOf(MoneyGui.STEPS[minusIdx])));
            return;
        }

        switch (slot) {
            case MoneyGui.SLOT_CLEAR -> change(player, event, BigDecimal.ZERO);

            case MoneyGui.SLOT_CHAT -> {
                NewItemSession.startMoneyInput(player);
                player.closeInventory();
                player.sendMessage("§e💰 金額をチャットで入力してね！");
                player.sendMessage("§7例: §f1000 §7/ §f1k §7/ §f2.5m §7/ §f1万  §8(最大 "
                        + MoneyUtil.format(MoneyUtil.MAX) + ")");
                player.sendMessage("§7キャンセルは §fcancel §7って入力してね");
            }

            case MoneyGui.SLOT_CONFIRM -> {
                if (current.compareTo(MoneyUtil.MIN) < 0) {
                    player.sendMessage("§c❌ 金額は " + MoneyUtil.format(MoneyUtil.MIN) + " 以上にしてね！");
                    return;
                }
                NewItemSession.EditTarget target = NewItemSession.getEditTarget(player);
                if (target == null) {
                    player.sendMessage("§c❌ 編集対象が不明だよ！最初からやり直してね💦");
                    player.closeInventory();
                    return;
                }
                int editIndex = NewItemSession.getEditingIndex(player);
                NewItemSession.putEntry(player, target, editIndex, TradeItem.money(current));
                player.sendMessage("§a✅ お金 " + MoneyUtil.format(current) + " を"
                        + (editIndex >= 0 ? "更新" : "追加") + "したよ！🌅");
                NewItemSession.clearTempMoney(player);
                NewItemSession.clearEditingIndex(player);
                TradeItemListGui.open(player, target);
            }

            case MoneyGui.SLOT_CANCEL -> {
                NewItemSession.clearTempMoney(player);
                NewItemSession.clearEditingIndex(player);
                NewItemSession.EditTarget target = NewItemSession.getEditTarget(player);
                if (target != null) TradeItemListGui.open(player, target); else player.closeInventory();
            }
            default -> { }
        }
    }

    /** 金額を更新して、表示だけ差し替える（画面を開き直さない） */
    private void change(Player player, InventoryClickEvent event, BigDecimal value) {
        BigDecimal v = MoneyUtil.clamp(value);
        NewItemSession.setTempMoney(player, v);
        event.getView().getTopInventory().setItem(MoneyGui.SLOT_DISPLAY, MoneyGui.createDisplay(v));
    }
}
