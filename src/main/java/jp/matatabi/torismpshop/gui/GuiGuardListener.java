package jp.matatabi.torismpshop.gui;

import jp.matatabi.torismpshop.BindModeManager;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;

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

    /** クリック処理を持つGUIを呼び出す（自分のインベントリ側のクリックは渡さない） */
    @EventHandler
    public void onDispatch(InventoryClickEvent event) {
        Inventory top = event.getView().getTopInventory();
        if (!GuiHolder.isGui(top) || event.getClickedInventory() != top) return;
        GuiHolder holder = (GuiHolder) top.getHolder(false);
        if (holder.onClick() != null) holder.onClick().accept(event);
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
        ChatPrompt.clear(p);
        jp.matatabi.torismpshop.util.DebugLog.clear(p);
        BindViewer.stop(p);
    }
}
