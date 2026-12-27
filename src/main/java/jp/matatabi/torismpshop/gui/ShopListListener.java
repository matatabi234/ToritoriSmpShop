package jp.matatabi.torismpshop.gui;

import jp.matatabi.torismpshop.data.ShopData;
import jp.matatabi.torismpshop.data.ShopStorage;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.inventory.Inventory;

public class ShopListListener implements Listener {

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!GuiHolder.isGui(event.getView().getTopInventory())) return;
        if (!(event.getWhoClicked() instanceof Player player)) return;

        // タイトルで判定（🏪 or ✏️ どっちも取引一覧GUI）
        String title = net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
                .plainText().serialize(event.getView().title());
        if (!title.contains("取引一覧")) return;

        // クリックキャンセル（アイテムを動かせないように）
        event.setCancelled(true);

        int slot = event.getRawSlot();
        Inventory topInv = event.getView().getTopInventory();

        // GUI外クリックは無視
        if (slot < 0 || slot >= topInv.getSize()) return;

        // ===== ⬅ 前ページ =====
        if (slot == ShopListGui.SLOT_PREV_PAGE) {
            int page = ShopListGui.getCurrentPage(player);
            if (page > 0) {
                ShopListGui.openPage(player, page - 1);
            }
            return;
        }

        // ===== ➡ 次ページ =====
        if (slot == ShopListGui.SLOT_NEXT_PAGE) {
            int page = ShopListGui.getCurrentPage(player);
            ShopListGui.openPage(player, page + 1);
            return;
        }

        // ===== ✏️ 編集モード切替 =====
        if (slot == ShopListGui.SLOT_EDIT_MODE) {
            // 🌅 明示的にトグル
            ShopListGui.toggleEditMode(player);

            // トグル後の状態でメッセージ
            boolean isNowEditMode = ShopListGui.isEditMode(player);
            player.sendMessage(isNowEditMode
                    ? "§c✏️ 編集モードを ON にしたよ〜"
                    : "§a✅ 編集モードを OFF にしたよ〜");

            // GUI再描画
            ShopListGui.openPage(player, ShopListGui.getCurrentPage(player));
            return;
        }

        // ===== ↕ 並べ替え =====
        if (slot == ShopListGui.SLOT_SORT) {
            ShopListGui.cycleSort(player);
            ShopListGui.openPage(player, 0);
            return;
        }

        // ===== 状態の絞り込み =====
        if (slot == ShopListGui.SLOT_FILTER) {
            ShopListGui.cycleFilter(player);
            ShopListGui.openPage(player, 0);
            return;
        }

        if (slot == ShopListGui.SLOT_CATEGORY) {
            ShopListGui.cycleCategory(player);
            ShopListGui.openPage(player, 0);
            return;
        }
        if (slot == ShopListGui.SLOT_TRASH) {
            TrashGui.open(player, 0);
            return;
        }

        // ===== 🔍 検索 =====
        if (slot == ShopListGui.SLOT_SEARCH) {
            if (event.getClick() == ClickType.RIGHT) {
                ShopListGui.setSearch(player, null);
                ShopListGui.openPage(player, 0);
            } else {
                ShopListGui.startSearch(player);
                player.closeInventory();
                player.sendMessage("§a🔍 検索ワードをチャットに入力してね（出品者名・アイテム名・IDの先頭）。キャンセルは cancel");
            }
            return;
        }

        // ===== 🏠 メインGUIへ戻る =====
        if (slot == ShopListGui.SLOT_HOME) {
            ShopListGui.clearSession(player);
            MainMenuGui.open(player);   // ⚠️ メインGUIのメソッド名は要確認！
            return;
        }

        // ===== 🎁 商品アイコンクリック =====
        if (slot >= ShopListGui.SLOT_ITEM_START && slot <= ShopListGui.SLOT_ITEM_END) {
            String shopId = ShopListGui.getShopIdBySlot(player, slot);
            if (shopId == null) return;

            ShopData shop = ShopStorage.getById(shopId);
            if (shop == null) {
                player.sendMessage("§cその商品はもう存在しないみたい💦");
                ShopListGui.openPage(player, ShopListGui.getCurrentPage(player));
                return;
            }

            // ⚙ 設定: Shift+右（どちらのモードでも）/ 通常モードの右クリック
            if (event.getClick() == ClickType.SHIFT_RIGHT
                    || (!ShopListGui.isEditMode(player) && event.getClick() == ClickType.RIGHT)) {
                if (shop.canManage(player)) ShopSettingsGui.open(player, shop);
                else player.sendMessage("§c他の人の取引は設定できないよ🙈");
                return;
            }

            // 編集モード判定
            if (ShopListGui.isEditMode(player)) {
                // 🛡️ 自分の取引、または manageall 権限が無ければ編集・削除できない
                if (!shop.canManage(player)) {
                    player.sendMessage("§c他の人の取引は編集・削除できないよ🙈");
                    return;
                }
                // 🔧 左クリック：編集
                if (event.getClick() == ClickType.LEFT) {
                    // ShopData をセッションにロード
                    NewItemSession.loadFromShopData(player, shop);
                    player.sendMessage("§b✏️ 編集モードで開くよ〜🌅");
                    // 編集画面（NewItemGui を再利用）
                    NewItemGui.open(player);
                }
                // 📋 Shift+左クリック：NPC用コマンドをコピーできるメッセージを出す
                else if (event.getClick() == ClickType.SHIFT_LEFT) {
                    String cmd = "topen " + shopId + " <p>";
                    player.closeInventory();
                    player.sendMessage(net.kyori.adventure.text.Component.text("§b📋 NPCに設定するコマンド（クリックでコピー）:")
                            .clickEvent(net.kyori.adventure.text.event.ClickEvent.copyToClipboard(cmd)));
                    player.sendMessage(net.kyori.adventure.text.Component.text("§f/" + cmd)
                            .clickEvent(net.kyori.adventure.text.event.ClickEvent.copyToClipboard(cmd)));
                    player.sendMessage("§7※ <p> はCitizensのプレイヤー名の書き方だよ。他のNPCプラグインは、そのプラグインの書き方に変えてね");
                    player.sendMessage("§7※ NPC側の設定は「コンソールとして実行」にしてね（プレイヤー実行だと権限が必要になるよ）");
                }
                // 🗑 右クリック：削除
                else if (event.getClick() == ClickType.RIGHT) {
                    DeleteConfirmGui.open(player, shop);
                }
            } else {
                ShopDetailGui.open(player, shop);   // 通常モード：閲覧専用
            }
            return;
        }
    }

    /**
     * GUIを閉じたらセッションクリア
     */
    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        if (!GuiHolder.isGui(event.getView().getTopInventory())) return;
        if (!(event.getPlayer() instanceof Player player)) return;

        String title = net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
                .plainText().serialize(event.getView().title());
        if (!title.contains("取引一覧")) return;

        // ⚠️ ページ移動やモード切替でも Close は発火するので、
        // 完全に閉じたかは判定できない → セッションクリアはやらない方が安全
        // （clearSession は SLOT_HOME クリック時にだけ呼ぶ）
    }
}