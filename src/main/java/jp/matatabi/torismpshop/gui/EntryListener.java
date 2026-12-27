package jp.matatabi.torismpshop.gui;

import jp.matatabi.torismpshop.data.BindStore;
import jp.matatabi.torismpshop.data.ShopData;
import jp.matatabi.torismpshop.data.ShopStorage;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.Sign;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 🚪 取引の入口（NPC・ブロック・感圧板）
 *  - /torishop bindnpc <id> → NPC(エンティティ)を右クリックで紐付け（Citizens等のNPCもOK）
 *  - /torishop bindblock <id> → ブロックを右クリックで紐付け（感圧板は踏むと開く）
 *  紐付いた場所でだけ取引が開くので、IDを知っていても他の場所では使えない。
 */
public class EntryListener implements Listener {

    public enum Kind { BIND_ENTITY, UNBIND_ENTITY, BIND_BLOCK, UNBIND_BLOCK }

    private record Pending(Kind kind, String shopId, long expires) {}

    private static final Map<UUID, Pending> pending = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> plateGuard = new ConcurrentHashMap<>();
    private static final long TIMEOUT_MS = 60_000;

    public static void start(Player p, Kind kind, String shopId) {
        pending.put(p.getUniqueId(), new Pending(kind, shopId, System.currentTimeMillis() + TIMEOUT_MS));
    }

    public static void clear(Player p) {
        pending.remove(p.getUniqueId());
        plateGuard.remove(p.getUniqueId());
    }

    private static Pending active(Player p) {
        Pending pd = pending.get(p.getUniqueId());
        if (pd == null) return null;
        if (System.currentTimeMillis() > pd.expires) {
            pending.remove(p.getUniqueId());
            p.sendMessage("§7紐付けモードの時間切れだよ。もう一度コマンドを打ってね");
            return null;
        }
        return pd;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onEntity(PlayerInteractEntityEvent e) {
        if (e.getHand() != EquipmentSlot.HAND) return;
        Player p = e.getPlayer();
        Entity target = e.getRightClicked();

        Pending pd = active(p);
        if (pd != null && (pd.kind == Kind.BIND_ENTITY || pd.kind == Kind.UNBIND_ENTITY)) {
            e.setCancelled(true);
            pending.remove(p.getUniqueId());
            if (pd.kind == Kind.BIND_ENTITY) {
                BindStore.bindEntity(target.getUniqueId(), pd.shopId);
                p.sendMessage("§a✅ このNPC(エンティティ)に取引を紐付けたよ！右クリックで取引が開くよ");
            } else if (BindStore.unbindEntity(target.getUniqueId())) {
                p.sendMessage("§a🗑 紐付けを解除したよ");
            } else {
                p.sendMessage("§cこのNPCには紐付けがないよ");
            }
            return;
        }

        String shopId = BindStore.entityShop(target.getUniqueId());
        if (shopId == null) return;
        e.setCancelled(true);
        openShop(p, shopId);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onBlock(PlayerInteractEvent e) {
        Block b = e.getClickedBlock();
        if (b == null) return;
        Player p = e.getPlayer();

        // ===== 感圧板を踏んだ =====
        if (e.getAction() == Action.PHYSICAL) {
            String shopId = BindStore.blockShop(b);
            if (shopId == null) return;
            long now = System.currentTimeMillis();
            Long last = plateGuard.get(p.getUniqueId());
            if (last != null && now - last < 3000) return;   // 踏みっぱなしで何度も開かない
            plateGuard.put(p.getUniqueId(), now);
            openShop(p, shopId);
            return;
        }

        if (e.getAction() != Action.RIGHT_CLICK_BLOCK || e.getHand() != EquipmentSlot.HAND) return;
        if (b.getState() instanceof Sign) return;   // 看板は SignBindListener が担当

        Pending pd = active(p);
        if (pd != null && (pd.kind == Kind.BIND_BLOCK || pd.kind == Kind.UNBIND_BLOCK)) {
            e.setUseInteractedBlock(Event.Result.DENY);
            e.setCancelled(true);
            pending.remove(p.getUniqueId());
            if (pd.kind == Kind.BIND_BLOCK) {
                BindStore.bindBlock(b, pd.shopId);
                p.sendMessage("§a✅ このブロック(" + b.getType().name() + ")に取引を紐付けたよ！");
                if (!isPlate(b.getType())) p.sendMessage("§7右クリックで取引が開くよ（感圧板なら踏むと開くよ）");
            } else if (BindStore.unbindBlock(b)) {
                p.sendMessage("§a🗑 紐付けを解除したよ");
            } else {
                p.sendMessage("§cこのブロックには紐付けがないよ");
            }
            return;
        }

        String shopId = BindStore.blockShop(b);
        if (shopId == null) return;
        e.setUseInteractedBlock(Event.Result.DENY);
        e.setCancelled(true);
        openShop(p, shopId);
    }

    private static boolean isPlate(Material m) {
        return m.name().endsWith("_PRESSURE_PLATE");
    }

    private void openShop(Player p, String shopId) {
        ShopData shop = ShopStorage.getById(shopId);
        if (shop == null) {
            p.sendMessage("§cこの取引はもう存在しないよ💦");
            return;
        }
        TradeGui.open(p, shop);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        clear(e.getPlayer());
    }
}
