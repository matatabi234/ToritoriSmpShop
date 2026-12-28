package jp.matatabi.torismpshop.gui;

import jp.matatabi.torismpshop.ToriSmpShop;
import jp.matatabi.torismpshop.data.Messages;
import jp.matatabi.torismpshop.data.MoneyUtil;
import jp.matatabi.torismpshop.data.ShopData;
import jp.matatabi.torismpshop.data.ShopStorage;
import jp.matatabi.torismpshop.data.TradeItem;
import jp.matatabi.torismpshop.data.TradeLogger;
import jp.matatabi.torismpshop.data.UsageTracker;
import jp.matatabi.torismpshop.economy.VaultBridge;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.inventory.Inventory;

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

    private static final Map<String, Object> locks = new java.util.concurrent.ConcurrentHashMap<>();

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
        String shopId = TradeGui.getViewingShopId(player);
        if (shopId == null) return;
        ShopData shop = ShopStorage.getById(shopId);
        if (shop == null) {
            Messages.send(player, "not-found");
            TradeGui.clearViewingShopId(player);
            player.closeInventory();
            return;
        }
        String viewed = TradeGui.getViewingSignature(player);
        int times = TradeGui.timesAt(shop, slot);
        if (times > 0) {
            request(player, shopId, viewed, times);
        } else if (shop.isBulk() && slot == TradeGui.SLOT_CUSTOM) {
            askTimes(player, shopId, viewed, 1);
        }
    }

    /** 回数を自分で決める */
    private void askTimes(Player player, String shopId, String viewed, int current) {
        NumberGui.open(player, "§8まとめて取引の回数", "回", new int[]{1, 5, 10, 32, 64}, current,
                "§7何回分まとめて取引するか決めてね",
                value -> request(player, shopId, viewed, Math.min(Math.max(1, value), TradeGui.maxTimes())),
                () -> reopen(player, shopId));
    }

    /** 高額・確認ありの取引は確認画面をはさむ */
    private void request(Player player, String shopId, String viewed, int times) {
        ShopData shop = ShopStorage.getById(shopId);
        if (shop == null) {
            Messages.send(player, "not-found");
            player.closeInventory();
            return;
        }
        shop = shop.current();
        TradePlan plan = TradePlan.check(player, shop, times);
        if (plan.ok() && needsConfirm(shop, plan)) {
            openConfirm(player, shop, viewed, times, plan);
        } else {
            execute(player, shopId, viewed, times);
        }
    }

    private static boolean needsConfirm(ShopData shop, TradePlan plan) {
        String mode = shop.getRules().confirmMode;
        if (mode.equals("on")) return true;
        if (!mode.equals("high")) return false;
        double threshold = ToriSmpShop.getInstance().getConfig().getDouble("confirm.money-threshold", 100000);
        if (threshold <= 0) return false;
        BigDecimal limit = BigDecimal.valueOf(threshold);
        return plan.pay().compareTo(limit) >= 0 || plan.receive().compareTo(limit) >= 0;
    }

    private void openConfirm(Player player, ShopData shop, String viewed, int times, TradePlan plan) {
        String shopId = shop.getId();
        Inventory inv = GuiHolder.create(27, Component.text("§8⚠ 取引の最終確認"), e -> {
            if (e.getRawSlot() == 11) execute(player, shopId, viewed, times);
            else if (e.getRawSlot() == 15) reopen(player, shopId);
        });
        Icons.fill(inv);
        List<String> lore = new ArrayList<>();
        lore.add("§f" + times + " 回分");
        if (plan.discount() > 0) lore.add("§d割引 " + plan.discount() + "% 適用");
        for (TradeItem t : shop.getPayItems()) {
            if (!t.isMoney()) lore.add("§c渡す: §f" + Icons.label(t) + (times > 1 ? " §7(×" + times + ")" : ""));
        }
        if (plan.pay().signum() > 0) lore.add("§c支払う: §6" + MoneyUtil.format(plan.pay()));
        for (TradeItem t : shop.getReceiveItems()) {
            if (!t.isMoney()) lore.add("§a受け取る: §f" + Icons.label(t) + (times > 1 ? " §7(×" + times + ")" : ""));
        }
        if (plan.receive().signum() > 0) lore.add("§a受け取る: §6" + MoneyUtil.format(plan.receive()));
        if (!shop.getRules().commands.isEmpty()) lore.add("§b⭐ コマンド特典つき");
        inv.setItem(13, Icons.of(Material.PAPER, "§e§l" + shop.label(), lore.toArray(new String[0])));
        inv.setItem(11, Icons.of(Material.LIME_CONCRETE, "§a§l✅ この内容で取引する"));
        inv.setItem(15, Icons.of(Material.RED_CONCRETE, "§c§l❌ やめる"));
        player.openInventory(inv);
    }

    private void reopen(Player player, String shopId) {
        player.closeInventory();
        ShopData shop = ShopStorage.getById(shopId);
        if (shop != null) TradeGui.open(player, shop);
    }

    /** 連打を防いで実行し、取引画面の表示を最新にする */
    private void execute(Player player, String shopId, String viewed, int times) {
        long now = System.currentTimeMillis();
        Long last = lastTrade.get(player.getUniqueId());
        if (last != null && now - last < COOLDOWN_MS) return;
        lastTrade.put(player.getUniqueId(), now);
        try {
            synchronized (locks.computeIfAbsent(shopId, k -> new Object())) {
                executeTrade(player, shopId, viewed, times);
            }
        } finally {
            player.updateInventory();
        }
    }

    private void executeTrade(Player player, String shopId, String viewed, int times) {
        ShopData base = ShopStorage.getById(shopId);
        if (base == null) {
            Messages.send(player, "not-found");
            player.closeInventory();
            return;
        }
        ShopData shop = base.current();

        // ① 画面を開いたあとに編集されていないか
        if (viewed == null || !viewed.equals(shop.signature())) {
            Messages.send(player, "changed");
            reopen(player, shopId);
            return;
        }

        // ②③ コピー上で試す
        TradePlan plan = TradePlan.check(player, shop, times);
        if (!plan.ok()) {
            for (String[] m : plan.problems()) {
                Messages.send(player, m[0], java.util.Arrays.copyOfRange(m, 1, m.length));
            }
            if (jp.matatabi.torismpshop.data.Lockdown.isActive() || !shop.isEnabled()) player.closeInventory();
            else refresh(player, shop);
            return;
        }
        BigDecimal payMoney = plan.pay();
        BigDecimal receiveMoney = plan.receive();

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
        player.getInventory().setStorageContents(plan.result());

        // ===== 記録（ログ・利用回数）=====
        TradeLogger.log(player, shop, times, plan.discount(), payMoney, receiveMoney);
        UsageTracker.record(shop, player.getUniqueId(), times);

        jp.matatabi.torismpshop.data.CommandRewards.run(player, shop, times, payMoney, receiveMoney);

        // ===== 成功メッセージ =====
        Messages.send(player, "success");
        if (times > 1) Messages.send(player, "bulk-done", "{times}", String.valueOf(times));
        if (payMoney.signum() > 0) Messages.send(player, "pay", "{money}", MoneyUtil.format(payMoney));
        if (receiveMoney.signum() > 0) Messages.send(player, "receive", "{money}", MoneyUtil.format(receiveMoney));
        Messages.send(player, "owner", "{owner}", shop.getOwnerName());
        Messages.playSound(player, "success-sound");
        jp.matatabi.torismpshop.util.DebugLog.send(player, "取引成立 shop=" + shopId + " x" + times);

        refresh(player, shop);
    }

    /** 取引画面を開いていれば表示だけ更新し、確認画面などから来た場合は取引画面へ戻す */
    private void refresh(Player player, ShopData shop) {
        if (shop.getId().equals(TradeGui.getViewingShopId(player))) {
            TradeGui.renderButtons(player.getOpenInventory().getTopInventory(), player, shop);
        } else {
            reopen(player, shop.getId());
        }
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
