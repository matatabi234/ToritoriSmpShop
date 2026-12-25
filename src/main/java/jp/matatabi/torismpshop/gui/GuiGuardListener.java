package jp.matatabi.torismpshop.gui;

import jp.matatabi.torismpshop.BindModeManager;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerQuitEvent;

/**
 * 🛡️ GUI全体の安全ガード
 *  - このプラグインのGUIでは、クリックもドラッグも必ずキャンセル（アイテムが入る/消える事故を防ぐ）
 *  - ログアウト時にそのプレイヤーの状態を全部掃除（入力待ちが残って次のチャットを飲み込む問題の対策）
 */
public class GuiGuardListener implements Listener {

    @EventHandler(priority = EventPriority.LOWEST)
    public void onClick(InventoryClickEvent event) {
        if (GuiHolder.isGui(event.getView().getTopInventory())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onDrag(InventoryDragEvent event) {
        if (GuiHolder.isGui(event.getView().getTopInventory())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        var p = event.getPlayer();
        NewItemSession.clear(p);
        ShopListGui.clearSession(p);
        BindGui.clearSession(p);
        TradeGui.clearViewingShopId(p);
        BindModeManager.clear(p);
        ItemSelectGui.clearPage(p);
    }
}
