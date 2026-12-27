package jp.matatabi.torismpshop.gui;

import jp.matatabi.torismpshop.data.Messages;
import jp.matatabi.torismpshop.data.MoneyUtil;
import jp.matatabi.torismpshop.data.PlayerSettingsManager;
import jp.matatabi.torismpshop.data.ShopData;
import jp.matatabi.torismpshop.data.ShopStorage;
import jp.matatabi.torismpshop.data.TradeItem;
import jp.matatabi.torismpshop.data.TradeLogger;
import jp.matatabi.torismpshop.data.UsageTracker;
import jp.matatabi.torismpshop.economy.VaultBridge;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;
import org.bukkit.inventory.meta.ItemMeta;

import java.math.BigDecimal;
import java.util.*;

/**
 * 🌅 取引画面GUI のクリック処理 + 取引実行
 *
 * 🛡️ 取引実行の流れ（途中で失敗しても「半分だけ成立」しない）
 *   ① 画面を開いたあとに内容が編集されていないか確認
 *   ② 支払い分のアイテムをコピー上で差し引き、受け取り分を入れてみる（実物はまだ触らない）
 *   ③ 空きが足りない / アイテム不足 / 残高不足ならここで中止
 *   ④ お金を引く → お金を足す（失敗したら引いた分を戻して中止）
 *   ⑤ 最後にインベントリを一括で入れ替える（ここは失敗しない）
 */
public class TradeListener implements Listener {

    /** 連打での二重取引を防ぐ（ミリ秒） */
    private static final long COOLDOWN_MS = 300;
    private static final Map<UUID, Long> lastTrade = new java.util.concurrent.ConcurrentHashMap<>();

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!GuiHolder.isGui(event.getView().getTopInventory())) return;
        String titleStr = PlainTextComponentSerializer.plainText().serialize(event.getView().title());
        if (!titleStr.contains("取引: ")) return;

        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) return;
        if (event.getClickedInventory() != event.getView().getTopInventory()) return;

        int slot = event.getRawSlot();

        if (slot == TradeGui.SLOT_BACK) {
            TradeGui.clearViewingShopId(player);
            player.closeInventory();
            return;
        }
        if (slot == TradeGui.SLOT_CANCEL) {
            TradeGui.clearViewingShopId(player);
            player.closeInventory();
            Messages.send(player, "cancel");
            return;
        }
        if (slot == TradeGui.SLOT_CONFIRM) {
            long now = System.currentTimeMillis();
            Long last = lastTrade.get(player.getUniqueId());
            if (last != null && now - last < COOLDOWN_MS) return;
            lastTrade.put(player.getUniqueId(), now);
            try {
                executeTrade(player);
            } finally {
                player.updateInventory();
            }
        }
    }

    private void executeTrade(Player player) {
        // ===== 表示中の ShopData =====
        String shopId = TradeGui.getViewingShopId(player);
        if (shopId == null) {
            player.sendMessage("§c取引情報が見つからないよ💦");
            player.closeInventory();
            return;
        }
        ShopData shop = ShopStorage.getById(shopId);
        if (shop == null) {
            Messages.send(player, "not-found");
            TradeGui.clearViewingShopId(player);
            player.closeInventory();
            return;
        }

        if (jp.matatabi.torismpshop.data.Lockdown.isActive()) {
            Messages.send(player, "lockdown", "{reason}", jp.matatabi.torismpshop.data.Lockdown.reason());
            player.closeInventory();
            return;
        }

        // ⏸ 停止中 / 回数制限 / クールダウン
        if (!shop.isEnabled()) {
            Messages.send(player, "disabled");
            player.closeInventory();
            return;
        }
        String[] blocked = UsageTracker.check(shop, player.getUniqueId());
        if (blocked != null) {
            Messages.send(player, blocked[0], blocked[1], blocked[2]);
            return;
        }

        // ① 画面を開いたあとに編集されていないか
        String viewed = TradeGui.getViewingSignature(player);
        if (viewed == null || !viewed.equals(shop.signature())) {
            Messages.send(player, "changed");
            TradeGui.open(player, shop);
            return;
        }

        // 自分の取引は設定で許可されている場合のみ
        if (shop.getOwnerUuid().equals(player.getUniqueId())
                && !PlayerSettingsManager.get(player.getUniqueId()).isAllowSelfTrade()) {
            Messages.send(player, "self-trade");
            return;
        }

        List<TradeItem> payItems = shop.getPayItems();
        List<TradeItem> receiveItems = shop.getReceiveItems();

        // ===== お金の合計 =====
        BigDecimal payMoney = BigDecimal.ZERO;
        BigDecimal receiveMoney = BigDecimal.ZERO;
        for (TradeItem t : payItems) if (t.isMoney()) payMoney = payMoney.add(t.getMoney());
        for (TradeItem t : receiveItems) if (t.isMoney()) receiveMoney = receiveMoney.add(t.getMoney());
        boolean usesMoney = payMoney.signum() > 0 || receiveMoney.signum() > 0;

        if (usesMoney && !VaultBridge.isAvailable()) {
            Messages.send(player, "no-vault");
            return;
        }
        if (payMoney.signum() > 0 && !VaultBridge.has(player, payMoney)) {
            Messages.send(player, "no-money");
            Messages.send(player, "need-money", "{money}", MoneyUtil.format(payMoney));
            return;
        }

        // ===== ② コピー上で支払い→受け取りを試す =====
        PlayerInventory inv = player.getInventory();
        ItemStack[] sim = cloneAll(inv.getStorageContents());   // 防具・オフハンドは対象外

        for (TradeItem ti : payItems) {
            if (ti.isMoney()) continue;
            int missing = removeFromSim(sim, ti);
            if (missing > 0) {
                Messages.send(player, "no-item");
                Messages.send(player, "need-item", "{item}", label(ti),
                        "{amount}", String.valueOf(ti.getAmount()), "{missing}", String.valueOf(missing));
                return;
            }
        }

        Inventory tmp = Bukkit.createInventory(null, 36);
        tmp.setContents(sim);
        for (TradeItem ti : receiveItems) {
            if (ti.isMoney()) continue;
            ItemStack template = ti.getItemStack();
            int remaining = ti.getAmount();
            int max = Math.max(1, template.getMaxStackSize());
            while (remaining > 0) {
                int give = Math.min(remaining, max);
                ItemStack stack = template.clone();
                stack.setAmount(give);
                if (!tmp.addItem(stack).isEmpty()) {
                    Messages.send(player, "no-space");
                    Messages.send(player, "no-space-hint");
                    return;
                }
                remaining -= give;
            }
        }
        ItemStack[] result = tmp.getContents();

        // ===== ④ お金（失敗したら元に戻して中止）=====
        if (payMoney.signum() > 0 && !VaultBridge.withdraw(player, payMoney)) {
            Messages.send(player, "withdraw-failed");
            return;
        }
        if (receiveMoney.signum() > 0 && !VaultBridge.deposit(player, receiveMoney)) {
            if (payMoney.signum() > 0 && !VaultBridge.deposit(player, payMoney)) {
                Bukkit.getLogger().severe("[ToriSmpShop] 返金に失敗: " + player.getName()
                        + " に " + payMoney.toPlainString() + " を戻せませんでした (shop=" + shopId + ")");
            }
            Messages.send(player, "deposit-failed");
            return;
        }

        // ===== ⑤ アイテムを一括反映 =====
        inv.setStorageContents(result);

        // ===== 記録（ログ・利用回数）=====
        TradeLogger.log(player, shop);
        UsageTracker.record(shop.getId(), player.getUniqueId());

        // ===== 成功メッセージ =====
        Messages.send(player, "success");
        if (payMoney.signum() > 0) Messages.send(player, "pay", "{money}", MoneyUtil.format(payMoney));
        if (receiveMoney.signum() > 0) Messages.send(player, "receive", "{money}", MoneyUtil.format(receiveMoney));
        Messages.send(player, "owner", "{owner}", shop.getOwnerName());
        Messages.playSound(player, "success-sound");
        jp.matatabi.torismpshop.util.DebugLog.send(player, "取引成立 shop=" + shopId);
    }

    // ===================================================
    // 🧰 ヘルパー
    // ===================================================

    private static ItemStack[] cloneAll(ItemStack[] src) {
        ItemStack[] out = new ItemStack[src.length];
        for (int i = 0; i < src.length; i++) out[i] = src[i] == null ? null : src[i].clone();
        return out;
    }

    /**
     * コピー上から条件を満たすアイテムを必要数だけ差し引く。
     * 足りなければ何も変更せず「不足数」を返す。成功なら 0。
     * エンチャントが少ない（安い）アイテムから先に使う。
     */
    private static int removeFromSim(ItemStack[] sim, TradeItem ti) {
        int need = ti.getAmount();
        List<Integer> matches = new ArrayList<>();
        int have = 0;
        for (int i = 0; i < sim.length; i++) {
            ItemStack s = sim[i];
            if (s == null || s.getType().isAir()) continue;
            if (TradeGui.isSatisfiedBy(s, ti.getItemStack())) {
                matches.add(i);
                have += s.getAmount();
            }
        }
        if (have < need) return need - have;

        matches.sort(Comparator.<Integer>comparingInt(i -> enchantScore(sim[i])).thenComparingInt(i -> i));
        int remaining = need;
        for (int idx : matches) {
            if (remaining <= 0) break;
            ItemStack s = sim[idx];
            if (s.getAmount() <= remaining) {
                remaining -= s.getAmount();
                sim[idx] = null;
            } else {
                s.setAmount(s.getAmount() - remaining);
                remaining = 0;
            }
        }
        return 0;
    }

    private static int enchantScore(ItemStack item) {
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return 0;
        int score = 0;
        for (int lv : meta.getEnchants().values()) score += lv;
        if (meta instanceof EnchantmentStorageMeta store) {
            for (int lv : store.getStoredEnchants().values()) score += lv;
        }
        return score;
    }

    private static String label(TradeItem ti) {
        ItemStack st = ti.getItemStack();
        if (st.hasItemMeta() && st.getItemMeta().hasDisplayName()) {
            return PlainTextComponentSerializer.plainText().serialize(st.getItemMeta().displayName());
        }
        return st.getType().name();
    }

    /** 🌅 GUIを閉じたら記憶をクリア */
    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        if (!GuiHolder.isGui(event.getView().getTopInventory())) return;
        Component title = event.getView().title();
        String titleStr = PlainTextComponentSerializer.plainText().serialize(title);
        if (!titleStr.contains("取引: ")) return;

        if (event.getPlayer() instanceof Player player) {
            TradeGui.clearViewingShopId(player);
        }
    }
}
