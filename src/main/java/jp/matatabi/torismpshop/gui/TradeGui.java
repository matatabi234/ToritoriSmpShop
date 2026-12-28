package jp.matatabi.torismpshop.gui;

import jp.matatabi.torismpshop.data.ShopData;
import jp.matatabi.torismpshop.data.TradeItem;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.*;

/**
 * 🌅 取引画面GUI
 * プレイヤーが他のプレイヤーの取引をクリックしたときに開く画面
 */
public class TradeGui {

    public static final String TITLE_PREFIX = "§1取引: ";

    // ===== スロット定数 =====
    // 💰 支払うアイテム表示エリア
    public static final int PAY_START = 0;
    public static final int PAY_END = 17;      // 0〜17 (18スロット)

    // 🔄 装飾ライン
    public static final int DECO_START = 18;
    public static final int DECO_END = 26;     // 18〜26

    // 🎁 受け取るアイテム表示エリア
    public static final int RECEIVE_START = 27;
    public static final int RECEIVE_END = 44;  // 27〜44 (18スロット)

    // ボタン
    public static final int SLOT_BACK = 45;    // ⬅ 戻る
    public static final int SLOT_CONFIRM = 49; // ✅ 取引実行
    public static final int SLOT_CANCEL = 53;  // ❌ キャンセル
    // まとめて取引が許可されているときのボタン（1回 / 5回 / 10回 / 自由）
    private static final int[] BULK_SLOTS = {48, 49, 50};
    private static final int[] BULK_TIMES = {1, 5, 10};
    public static final int SLOT_CUSTOM = 51;

    /** 1度にまとめられる回数の上限 */
    public static int maxTimes() {
        int max = jp.matatabi.torismpshop.ToriSmpShop.getInstance().getConfig().getInt("bulk.max-times", 100);
        return Math.max(1, Math.min(2304, max));
    }

    /** クリックした枠が何回分のボタンか（ボタンでなければ 0） */
    public static int timesAt(ShopData shop, int slot) {
        if (!shop.isBulk()) return slot == SLOT_CONFIRM ? 1 : 0;
        for (int i = 0; i < BULK_SLOTS.length; i++) {
            if (BULK_SLOTS[i] == slot) return Math.min(BULK_TIMES[i], maxTimes());
        }
        return 0;
    }

    /** 取引ボタンを、今取引できるかどうかに合わせて描き直す */
    public static void renderButtons(Inventory gui, Player player, ShopData base) {
        ShopData shop = base.current();
        if (!shop.isBulk()) {
            gui.setItem(SLOT_CONFIRM, tradeButton(player, shop, 1, "取引実行"));
            return;
        }
        for (int i = 0; i < BULK_SLOTS.length; i++) {
            int times = timesAt(shop, BULK_SLOTS[i]);
            gui.setItem(BULK_SLOTS[i], tradeButton(player, shop, times, times + " 回取引"));
        }
        gui.setItem(SLOT_CUSTOM, Icons.of(Material.PAPER, "§e§l⌨ 回数を指定",
                "§7最大 " + maxTimes() + " 回まで", "§e▶ クリックで入力"));
    }

    private static ItemStack tradeButton(Player player, ShopData shop, int times, String title) {
        TradePlan plan = TradePlan.check(player, shop, times);
        ItemStack item = new ItemStack(plan.ok() ? Material.LIME_CONCRETE : Material.GRAY_CONCRETE);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(Component.text((plan.ok() ? "§a§l✅ " : "§7§l✖ ") + title)
                    .decoration(TextDecoration.ITALIC, false));
            List<Component> lore = new ArrayList<>();
            if (plan.pay().signum() > 0) lore.add(line("§7支払い: §6" + jp.matatabi.torismpshop.data.MoneyUtil.format(plan.pay())));
            if (plan.receive().signum() > 0) lore.add(line("§7受け取り: §6" + jp.matatabi.torismpshop.data.MoneyUtil.format(plan.receive())));
            if (plan.discount() > 0) lore.add(line("§d割引 " + plan.discount() + "% 適用中"));
            if (shop.getRules().stockOn) {
                long left = Math.max(0, shop.getRules().stock
                        - jp.matatabi.torismpshop.data.UsageTracker.total(shop.getId()));
                lore.add(line("§7在庫の残り: §f" + left + " 回分"));
            }
            if (shop.getRules().endAt > 0) {
                lore.add(line("§7終了: §f" + jp.matatabi.torismpshop.data.TradeRules.format(shop.getRules().endAt)));
            }
            if (!shop.getRules().commands.isEmpty()) lore.add(line("§b⭐ コマンド特典つき"));
            if (shop.getNextChange() > 0) {
                lore.add(line("§7内容の切り替え: §f" + jp.matatabi.torismpshop.data.TradeRules.format(shop.getNextChange())));
            }
            if (plan.ok()) {
                lore.add(line("§a今すぐ取引できるよ"));
                lore.add(line("§e▶ クリックで実行"));
            } else {
                for (String[] m : plan.problems()) {
                    Component reason = jp.matatabi.torismpshop.data.Messages.component(
                            m[0], Arrays.copyOfRange(m, 1, m.length));
                    if (reason != null) lore.add(reason.decoration(TextDecoration.ITALIC, false));
                }
            }
            meta.lore(lore);
            item.setItemMeta(meta);
        }
        return item;
    }

    private static Component line(String text) {
        return Component.text(text).decoration(TextDecoration.ITALIC, false);
    }

    // 🌅 表示中の ShopData を記憶（クリック時に使う）
    private static final Map<UUID, String> viewingShopId = new java.util.concurrent.ConcurrentHashMap<>();
    // 🛡️ 画面を開いた時点の内容の署名（開いたあとに編集されたら実行を止める）
    private static final Map<UUID, String> viewingSignature = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * 取引GUI を開く
     */
    public static void open(Player player, ShopData base) {
        ShopData shop = base.current();   // ランダム変動があれば今の内容
        if (jp.matatabi.torismpshop.data.Lockdown.isActive()) {
            jp.matatabi.torismpshop.data.Messages.send(player, "lockdown",
                    "{reason}", jp.matatabi.torismpshop.data.Lockdown.reason());
            return;
        }
        // ⏸ 停止中の取引は、管理できる人以外は開けない
        if (!shop.isEnabled() && !shop.canManage(player)) {
            jp.matatabi.torismpshop.data.Messages.send(player, "disabled");
            return;
        }
        // 期間外は、設定で許可されていなければ内容を見せない
        int period = shop.getRules().period(System.currentTimeMillis());
        if (!shop.canManage(player)) {
            if (period < 0 && !shop.getRules().showBefore) {
                jp.matatabi.torismpshop.data.Messages.send(player, "not-started", "{time}",
                        jp.matatabi.torismpshop.data.TradeRules.format(shop.getRules().startAt));
                return;
            }
            if (period > 0 && !shop.getRules().showAfter) {
                jp.matatabi.torismpshop.data.Messages.send(player, "ended");
                return;
            }
        }
        jp.matatabi.torismpshop.util.DebugLog.send(player, "取引画面を開く shop=" + shop.getId());
        String title = TITLE_PREFIX + shop.getOwnerName();
        Inventory gui = GuiHolder.create(54, Component.text(title));

        // ===== 💰 支払うアイテム表示 =====
        placeItems(gui, shop.getPayItems(), PAY_START, PAY_END, true);

        // ===== 🔄 装飾ライン（交換マーク） =====
        for (int i = DECO_START; i <= DECO_END; i++) {
            if (i == 22) {
                // 中央に矢印
                gui.setItem(i, createArrow(shop.label()));
            } else {
                gui.setItem(i, createGlassPane());
            }
        }

        // ===== 🎁 受け取るアイテム表示 =====
        placeItems(gui, shop.getReceiveItems(), RECEIVE_START, RECEIVE_END, false);

        // ===== ⬅ 戻る =====
        gui.setItem(SLOT_BACK, createBackButton());

        // ===== ✅ 取引ボタン（取引できるかも表示）=====
        renderButtons(gui, player, shop);

        // ===== ❌ キャンセル =====
        gui.setItem(SLOT_CANCEL, createCancelButton());

        player.openInventory(gui);

        // 🛡️ openInventory のあとに記憶する（前のGUIの close で消されないように）
        viewingShopId.put(player.getUniqueId(), shop.getId());
        viewingSignature.put(player.getUniqueId(), shop.signature());
    }

    private static void placeItems(Inventory gui, List<TradeItem> items, int startSlot, int endSlot, boolean pay) {
        int slot = startSlot;
        for (TradeItem shopItem : items) {
            if (slot > endSlot) break;

            // 💰 お金エントリ
            if (shopItem.isMoney()) {
                gui.setItem(slot, MoneyGui.icon(shopItem.getMoney(), pay));
                slot++;
                continue;
            }

            // 💡 1. 保存された ItemStack をクローンして取得（これでエンチャントやNBTが全て引き継がれる！）
            ItemStack display = shopItem.getItemStack().clone();
            int amount = shopItem.getAmount();

            // 💡 2. 表示用のメタデータ調整
            ItemMeta meta = display.getItemMeta();
            if (meta != null) {
                // 元々の表示名があればそれを活かしつつ、個数情報を追記するスタイルに変更
                if (amount <= 64) {
                    display.setAmount(amount);
                    // 必要なら名前を調整
                } else {
                    display.setAmount(1); // 64個超えは見た目を1にしてLoreで補足
                    List<Component> lore = meta.hasLore() ? meta.lore() : new ArrayList<>();
                    lore.add(Component.text("§7━━━━━━━━━━━━━").decoration(TextDecoration.ITALIC, false));
                    lore.add(Component.text("§e§l個数: §f§l" + amount + " 個").decoration(TextDecoration.ITALIC, false));
                    lore.add(Component.text("§7━━━━━━━━━━━━━").decoration(TextDecoration.ITALIC, false));
                    meta.lore(lore);
                }
                display.setItemMeta(meta);
            }

            gui.setItem(slot, display);
            slot++;
        }
    }

    /**
     * 🔄 交換矢印（中央）
     */
    private static ItemStack createArrow(String shopName) {
        ItemStack item = new ItemStack(Material.ARROW);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(Component.text("§6§l🔄 " + shopName)
                    .decoration(TextDecoration.ITALIC, false));
            List<Component> lore = new ArrayList<>();
            lore.add(Component.text("§7上のアイテムを払うと").decoration(TextDecoration.ITALIC, false));
            lore.add(Component.text("§7下のアイテムが手に入るよ").decoration(TextDecoration.ITALIC, false));
            meta.lore(lore);
            item.setItemMeta(meta);
        }
        return item;
    }

    /**
     * 装飾ガラスパネル
     */
    private static ItemStack createGlassPane() {
        ItemStack item = new ItemStack(Material.YELLOW_STAINED_GLASS_PANE);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(Component.text(" ").decoration(TextDecoration.ITALIC, false));
            item.setItemMeta(meta);
        }
        return item;
    }

    /**
     * ⬅ 戻るボタン
     */
    private static ItemStack createBackButton() {
        ItemStack item = new ItemStack(Material.ARROW);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(Component.text("§7§l⬅ 戻る")
                    .decoration(TextDecoration.ITALIC, false));
            List<Component> lore = new ArrayList<>();
            lore.add(Component.text("§7一覧に戻るよ").decoration(TextDecoration.ITALIC, false));
            meta.lore(lore);
            item.setItemMeta(meta);
        }
        return item;
    }

    /**
     * ❌ キャンセルボタン
     */
    private static ItemStack createCancelButton() {
        ItemStack item = new ItemStack(Material.RED_CONCRETE);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(Component.text("§c§l❌ キャンセル")
                    .decoration(TextDecoration.ITALIC, false));
            List<Component> lore = new ArrayList<>();
            lore.add(Component.text("§7取引せずに閉じるよ").decoration(TextDecoration.ITALIC, false));
            meta.lore(lore);
            item.setItemMeta(meta);
        }
        return item;
    }

    /**
     * 🌅 表示中の ShopID を取得（Listener 用）
     */
    public static String getViewingShopId(Player player) {
        return viewingShopId.get(player.getUniqueId());
    }

    /**
     * 🌅 表示中の ShopID をクリア
     */
    public static void clearViewingShopId(Player player) {
        viewingShopId.remove(player.getUniqueId());
        viewingSignature.remove(player.getUniqueId());
    }

    /** 画面を開いた時点の内容署名 */
    public static String getViewingSignature(Player player) {
        return viewingSignature.get(player.getUniqueId());
    }

    /**
     * 🌅 支払い判定：プレイヤーのアイテムが、設定された条件を「満たすか」
     *
     * 判定するもの:
     *   ① 同じ種類のアイテム
     *   ② 設定されたエンチャントを「同じレベル以上」で持っている（エンチャント本の保存エンチャントも対象）
     *   ③ 不壊が設定されていれば、不壊であること
     *   ④ カスタムモデルデータが設定されていれば、同じ値であること
     *
     * 判定しないもの（わざと）:
     *   名前・Lore・耐久値など。
     *   → サーバー側で値段表示などのLoreが付くアイテムでも、条件を満たせば交換できるようにするため。
     */
    public static boolean isSatisfiedBy(ItemStack playerItem, ItemStack requiredItem) {
        if (playerItem == null || requiredItem == null) return false;
        if (playerItem.getType() != requiredItem.getType()) return false;

        ItemMeta rMeta = requiredItem.getItemMeta();
        if (rMeta == null) return true;               // 条件がメタ無し＝種類だけ合えばOK
        ItemMeta pMeta = playerItem.getItemMeta();
        if (pMeta == null) {
            // プレイヤー側にメタが無い＝条件のメタ要素を何も持っていない
            return rMeta.getEnchants().isEmpty() && !rMeta.isUnbreakable() && !rMeta.hasCustomModelData()
                    && !hasStoredEnchants(rMeta);
        }

        // ② 通常のエンチャント（以上）
        for (Map.Entry<Enchantment, Integer> e : rMeta.getEnchants().entrySet()) {
            if (pMeta.getEnchantLevel(e.getKey()) < e.getValue()) return false;
        }
        // ② エンチャント本の保存エンチャント（以上）
        if (rMeta instanceof EnchantmentStorageMeta rStore) {
            for (Map.Entry<Enchantment, Integer> e : rStore.getStoredEnchants().entrySet()) {
                if (!(pMeta instanceof EnchantmentStorageMeta pStore)) return false;
                if (pStore.getStoredEnchantLevel(e.getKey()) < e.getValue()) return false;
            }
        }
        // ③ 不壊
        if (rMeta.isUnbreakable() && !pMeta.isUnbreakable()) return false;

        // ④ カスタムモデルデータ
        if (rMeta.hasCustomModelData()) {
            if (!pMeta.hasCustomModelData()) return false;
            if (pMeta.getCustomModelData() != rMeta.getCustomModelData()) return false;
        }
        return true;
    }

    private static boolean hasStoredEnchants(ItemMeta meta) {
        return meta instanceof EnchantmentStorageMeta store && store.hasStoredEnchants();
    }
}
