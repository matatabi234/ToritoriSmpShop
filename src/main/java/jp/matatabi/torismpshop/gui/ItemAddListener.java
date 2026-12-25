package jp.matatabi.torismpshop.gui;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;

import java.util.List;

/**
 * 🌅 アイテム追加GUI（ItemAddGui）のクリック処理
 */
public class ItemAddListener implements Listener {

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!GuiHolder.isGui(event.getView().getTopInventory())) return;

        Component title = event.getView().title();
        String titleStr = PlainTextComponentSerializer.plainText().serialize(title);
        if (!titleStr.contains("➕ アイテム追加") && !titleStr.contains("✏️ アイテム編集")) return;

        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) return;
        if (event.getClickedInventory() != event.getView().getTopInventory()) return;

        int slot = event.getRawSlot();

        // ===== 🎁 アイテム設定ボタン =====
        if (slot == ItemAddGui.SLOT_ITEM) {
            NewItemSession.startSelecting(player);
            ItemSelectGui.open(player, 0);
            return;
        }

        // ===== 🔢 個数設定ボタン =====
        if (slot == ItemAddGui.SLOT_AMOUNT) {
            startAmountInput(player);
            return;
        }

        // ===== ✅ 決定ボタン =====
        if (slot == ItemAddGui.SLOT_CONFIRM) {
            confirm(player);
            return;
        }

        // ===== ❌ キャンセルボタン =====
        if (slot == ItemAddGui.SLOT_CANCEL) {
            cancel(player);
        }
    }

    /** 個数をチャットで入力してもらう（通常/カスタム画面共通） */
    static void startAmountInput(Player player) {
        NewItemSession.startAmountInput(player);
        player.closeInventory();
        player.sendMessage("§e🔢 個数をチャットで入力してね！（1〜" + TradeItemListGui.MAX_TOTAL_AMOUNT + "）");
        player.sendMessage("§7「1k」のような書き方もOK / キャンセルは §fcancel §7って入力してね");
    }

    /** キャンセル（通常/カスタム画面共通） */
    static void cancel(Player player) {
        NewItemSession.clearTempMaterial(player);
        NewItemSession.clearTempAmount(player);
        NewItemSession.clearEditingIndex(player);
        NewItemSession.EditTarget target = NewItemSession.getEditTarget(player);
        if (target != null) {
            TradeItemListGui.open(player, target);
        } else {
            player.closeInventory();
        }
    }

    /**
     * 追加 / 更新の確定（通常/カスタム画面共通）
     * 🛡️ 選んだ ItemStack をそのまま保存する（NBT・Lore・ポーション等を失わない）
     */
    static void confirm(Player player) {
        ItemStack item = NewItemSession.getTempItem(player);
        if (item == null || item.getType().isAir()) {
            player.sendMessage("§c❌ アイテムを選んでね！");
            return;
        }
        int amount = NewItemSession.getTempAmount(player);
        if (amount <= 0) {
            player.sendMessage("§c❌ 個数を1個以上に設定してね！");
            return;
        }
        NewItemSession.EditTarget target = NewItemSession.getEditTarget(player);
        if (target == null) {
            player.sendMessage("§c❌ 編集対象が不明だよ！最初からやり直してね💦");
            player.closeInventory();
            return;
        }

        List<jp.matatabi.torismpshop.data.TradeItem> list = (target == NewItemSession.EditTarget.PAY)
                ? NewItemSession.getPayItems(player)
                : NewItemSession.getReceiveItems(player);

        int editIndex = NewItemSession.getEditingIndex(player);
        boolean isEditing = editIndex >= 0 && editIndex < list.size();

        // ===== 合計個数チェック（編集中は元の個数を除く）=====
        int currentTotal = (target == NewItemSession.EditTarget.PAY)
                ? NewItemSession.getPayTotalAmount(player)
                : NewItemSession.getReceiveTotalAmount(player);
        if (isEditing) currentTotal -= list.get(editIndex).getAmount();

        if (currentTotal + amount > TradeItemListGui.MAX_TOTAL_AMOUNT) {
            player.sendMessage("§c❌ 合計個数が上限（" + TradeItemListGui.MAX_TOTAL_AMOUNT + "個）を超えちゃうよ！");
            player.sendMessage("§7現在: " + currentTotal + " / " + (isEditing ? "変更後" : "追加") + ": " + amount);
            return;
        }

        ItemStack template = item.clone();
        template.setAmount(1);

        String name = (template.hasItemMeta() && template.getItemMeta().hasDisplayName())
                ? PlainTextComponentSerializer.plainText().serialize(template.getItemMeta().displayName())
                : template.getType().name();

        if (isEditing) {
            NewItemSession.updateItem(player, target, editIndex, template, amount);
            player.sendMessage("§a✅ " + name + " x " + amount + " に更新したよ！🌅");
        } else {
            NewItemSession.addItem(player, target, template, amount);
            player.sendMessage("§a✅ " + name + " x " + amount + " を追加したよ！🌅");
        }

        NewItemSession.clearTempMaterial(player);
        NewItemSession.clearTempAmount(player);
        NewItemSession.clearEditingIndex(player);
        TradeItemListGui.open(player, target);
    }
}
