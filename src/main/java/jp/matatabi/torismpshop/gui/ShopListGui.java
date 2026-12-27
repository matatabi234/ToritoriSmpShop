package jp.matatabi.torismpshop.gui;

import jp.matatabi.torismpshop.data.ShopData;
import jp.matatabi.torismpshop.data.ShopStorage;
import jp.matatabi.torismpshop.data.TradeItem;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.*;

/**
 * 🏪 取引一覧GUI
 * 登録済みの全ショップを表示する
 */
public class ShopListGui {

    // ===== スロット定数 =====
    public static final int SLOT_PREV_PAGE = 45;
    public static final int SLOT_EDIT_MODE = 47;
    public static final int SLOT_HOME = 49;
    public static final int SLOT_SORT = 46;
    public static final int SLOT_SEARCH = 51;
    public static final int SLOT_FILTER = 48;
    public static final int SLOT_CATEGORY = 50;
    public static final int SLOT_TRASH = 52;
    public static final int SLOT_NEXT_PAGE = 53;

    // 商品表示エリア（9〜35 = 27個）
    public static final int ITEMS_PER_PAGE = 27;
    public static final int SLOT_ITEM_START = 9;
    public static final int SLOT_ITEM_END = 35;

    // ===== プレイヤーの状態管理 =====
    // 現在のページ
    private static final Map<UUID, Integer> currentPage = new java.util.concurrent.ConcurrentHashMap<>();
    // 編集モードON/OFF
    private static final Map<UUID, Boolean> editMode = new java.util.concurrent.ConcurrentHashMap<>();
    // スロット → ショップID のマッピング（クリック時に使う）
    private static final Map<UUID, Map<Integer, String>> slotToShopId = new java.util.concurrent.ConcurrentHashMap<>();

    // 並べ替え・検索の状態（プレイヤーごと）
    private static final String[] SORT_NAMES = {"新しい順", "古い順", "出品者名順"};
    private static final Map<UUID, Integer> sortMode = new java.util.concurrent.ConcurrentHashMap<>();
    private static final Map<UUID, String> searchQuery = new java.util.concurrent.ConcurrentHashMap<>();
    private static final Set<UUID> waitingSearch = java.util.concurrent.ConcurrentHashMap.newKeySet();

    private static final String[] FILTER_NAMES = {"すべて", "有効のみ", "無効のみ"};
    private static final Map<UUID, Integer> filterMode = new java.util.concurrent.ConcurrentHashMap<>();
    public static void cycleFilter(Player p) {
        filterMode.merge(p.getUniqueId(), 1, (a, b) -> (a + 1) % FILTER_NAMES.length);
        currentPage.put(p.getUniqueId(), 0);
    }

    private static final Map<UUID, String> categoryFilter = new java.util.concurrent.ConcurrentHashMap<>();
    public static void cycleCategory(Player p) {
        List<String> list = categories();
        String current = categoryFilter.getOrDefault(p.getUniqueId(), "");
        int next = list.indexOf(current) + 1;
        if (next < list.size()) categoryFilter.put(p.getUniqueId(), list.get(next));
        else categoryFilter.remove(p.getUniqueId());
        currentPage.put(p.getUniqueId(), 0);
    }
    private static List<String> categories() {
        return jp.matatabi.torismpshop.ToriSmpShop.getInstance().getConfig().getStringList("categories");
    }

    public static boolean isWaitingSearch(Player p) { return waitingSearch.contains(p.getUniqueId()); }
    public static void startSearch(Player p) { waitingSearch.add(p.getUniqueId()); }
    public static void stopSearch(Player p) { waitingSearch.remove(p.getUniqueId()); }
    public static void setSearch(Player p, String q) {
        if (q == null || q.isBlank()) searchQuery.remove(p.getUniqueId());
        else searchQuery.put(p.getUniqueId(), q.trim());
        currentPage.put(p.getUniqueId(), 0);
    }
    public static void cycleSort(Player p) {
        sortMode.merge(p.getUniqueId(), 1, (a, b) -> (a + 1) % SORT_NAMES.length);
        currentPage.put(p.getUniqueId(), 0);
    }

    private static List<ShopData> visibleShops(Player p) {
        List<ShopData> list = ShopStorage.getAll();
        int filter = filterMode.getOrDefault(p.getUniqueId(), 0);
        if (filter != 0) list.removeIf(sd -> sd.isEnabled() != (filter == 1));
        String cat = categoryFilter.get(p.getUniqueId());
        if (cat != null) list.removeIf(sd -> !sd.getCategory().equals(cat));
        String q = searchQuery.get(p.getUniqueId());
        if (q != null) {
            String lq = q.toLowerCase(Locale.ROOT);
            list.removeIf(sd -> !matches(sd, lq));
        }
        switch (sortMode.getOrDefault(p.getUniqueId(), 0)) {
            case 0 -> list.sort(Comparator.comparingLong(ShopData::getCreatedAt).reversed());
            case 1 -> list.sort(Comparator.comparingLong(ShopData::getCreatedAt));
            default -> list.sort(Comparator.comparing((ShopData sd) -> sd.getOwnerName().toLowerCase(Locale.ROOT))
                    .thenComparingLong(ShopData::getCreatedAt));
        }
        return list;
    }

    private static boolean matches(ShopData sd, String lq) {
        if (sd.getName().toLowerCase(Locale.ROOT).contains(lq)) return true;
        if (sd.getOwnerName().toLowerCase(Locale.ROOT).contains(lq) || sd.getId().toLowerCase(Locale.ROOT).startsWith(lq)) return true;
        List<TradeItem> all = new ArrayList<>(sd.getPayItems());
        all.addAll(sd.getReceiveItems());
        for (TradeItem t : all) {
            if (t.isMoney()) {
                if ("お金".contains(lq) || "money".contains(lq)) return true;
                continue;
            }
            ItemStack st = t.getItemStack();
            if (st.getType().name().toLowerCase(Locale.ROOT).contains(lq.replace(' ', '_'))) return true;
            ItemMeta m = st.getItemMeta();
            if (m != null && m.hasDisplayName() && net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
                    .plainText().serialize(m.displayName()).toLowerCase(Locale.ROOT).contains(lq)) return true;
        }
        return false;
    }

    /**
     * GUIを開く
     */
    public static void open(Player player) {
        openPage(player, currentPage.getOrDefault(player.getUniqueId(), 0));
    }

    /**
     * 指定ページを開く
     */
    public static void openPage(Player player, int page) {
        List<ShopData> allShops = visibleShops(player);
        int totalPages = Math.max(1, (int) Math.ceil(allShops.size() / (double) ITEMS_PER_PAGE));

        // ページ範囲チェック
        if (page < 0) page = 0;
        if (page >= totalPages) page = totalPages - 1;
        currentPage.put(player.getUniqueId(), page);

        // インベントリ作成
        boolean isEdit = editMode.getOrDefault(player.getUniqueId(), false);
        String title = isEdit
                ? "§4✏️ 取引一覧 (編集モード) §8[" + (page + 1) + "/" + totalPages + "]"
                : "§1🏪 取引一覧 §8[" + (page + 1) + "/" + totalPages + "]";
        Inventory inv = GuiHolder.create(54, Component.text(title));

        // ===== 区切りガラス（0-8 と 36-44） =====
        ItemStack glass = createGlass();
        for (int i = 0; i < 9; i++) inv.setItem(i, glass);
        for (int i = 36; i < 45; i++) inv.setItem(i, glass);

        // ===== 商品配置 =====
        Map<Integer, String> slotMap = new HashMap<>();
        int startIndex = page * ITEMS_PER_PAGE;
        int endIndex = Math.min(startIndex + ITEMS_PER_PAGE, allShops.size());

        for (int i = startIndex; i < endIndex; i++) {
            ShopData shop = allShops.get(i);
            int slot = SLOT_ITEM_START + (i - startIndex);
            inv.setItem(slot, createShopIcon(shop, isEdit));
            slotMap.put(slot, shop.getId());
        }
        slotToShopId.put(player.getUniqueId(), slotMap);

        // ===== 下段ボタン =====
        // ⬅ 前ページ
        if (page > 0) {
            inv.setItem(SLOT_PREV_PAGE, createButton(
                    Material.ARROW,
                    Component.text("⬅ 前のページ", NamedTextColor.YELLOW),
                    List.of(Component.text("ページ " + page + " へ", NamedTextColor.GRAY))
            ));
        } else {
            inv.setItem(SLOT_PREV_PAGE, createGlass());
        }

        // ✏️ 編集モード切替
        inv.setItem(SLOT_EDIT_MODE, createButton(
                isEdit ? Material.REDSTONE_TORCH : Material.WRITABLE_BOOK,
                isEdit
                        ? Component.text("✏️ 編集モード: ON", NamedTextColor.RED)
                        : Component.text("✏️ 編集モード: OFF", NamedTextColor.GREEN),
                List.of(
                        Component.text("クリックで切り替え", NamedTextColor.GRAY),
                        Component.text(""),
                        isEdit
                                ? Component.text("編集モード中:", NamedTextColor.RED)
                                : Component.text("通常モード:", NamedTextColor.GREEN),
                        isEdit
                                ? Component.text("  左クリック: 編集", NamedTextColor.GRAY)
                                : Component.text("  クリック: 詳細表示", NamedTextColor.GRAY),
                        isEdit
                                ? Component.text("  右クリック: 削除 / Shift+左: NPC用コマンド", NamedTextColor.GRAY)
                                : Component.text("", NamedTextColor.GRAY)
                )
        ));

        // ↕ 並べ替え
        inv.setItem(SLOT_SORT, createButton(Material.HOPPER,
                Component.text("↕ 並び順: " + SORT_NAMES[sortMode.getOrDefault(player.getUniqueId(), 0)], NamedTextColor.AQUA),
                List.of(Component.text("クリックで切り替え", NamedTextColor.GRAY))));

        // 🔍 検索
        String q = searchQuery.get(player.getUniqueId());
        inv.setItem(SLOT_SEARCH, createButton(Material.COMPASS,
                Component.text(q == null ? "🔍 検索" : "🔍 検索中: " + q, NamedTextColor.AQUA),
                List.of(Component.text("左クリック: 出品者・アイテム名・IDで検索", NamedTextColor.GRAY),
                        Component.text("右クリック: 検索を解除", NamedTextColor.GRAY),
                        Component.text("該当: " + allShops.size() + " 件", NamedTextColor.DARK_GRAY))));

        // 状態の絞り込み
        int filter = filterMode.getOrDefault(player.getUniqueId(), 0);
        inv.setItem(SLOT_FILTER, createButton(
                filter == 1 ? Material.LIME_DYE : filter == 2 ? Material.GRAY_DYE : Material.WHITE_DYE,
                Component.text("状態: " + FILTER_NAMES[filter], NamedTextColor.AQUA),
                List.of(Component.text("クリックで すべて → 有効 → 無効", NamedTextColor.GRAY))));

        inv.setItem(SLOT_CATEGORY, createButton(Material.BOOKSHELF,
                Component.text("カテゴリ: " + categoryFilter.getOrDefault(player.getUniqueId(), "すべて"), NamedTextColor.AQUA),
                List.of(Component.text("クリックで切り替え", NamedTextColor.GRAY))));
        inv.setItem(SLOT_TRASH, createButton(Material.CAULDRON,
                Component.text("♻ ごみ箱", NamedTextColor.AQUA),
                List.of(Component.text("削除した取引を復元", NamedTextColor.GRAY))));

        // 🏠 メインGUIに戻る
        inv.setItem(SLOT_HOME, createButton(
                Material.OAK_DOOR,
                Component.text("🏠 メインへ戻る", NamedTextColor.AQUA),
                List.of(Component.text("クリックでメインGUIへ", NamedTextColor.GRAY))
        ));

        // ➡ 次ページ
        if (page < totalPages - 1) {
            inv.setItem(SLOT_NEXT_PAGE, createButton(
                    Material.ARROW,
                    Component.text("➡ 次のページ", NamedTextColor.YELLOW),
                    List.of(Component.text("ページ " + (page + 2) + " へ", NamedTextColor.GRAY))
            ));
        } else {
            inv.setItem(SLOT_NEXT_PAGE, createGlass());
        }

        player.openInventory(inv);
    }

    // ===================================================
    // 🎁 商品アイコン作成
    // ===================================================
    private static ItemStack createShopIcon(ShopData shop, boolean isEdit) {
        // 代表アイコン = 受取リストの1個目のマテリアル
        List<TradeItem> receiveItems = shop.getReceiveItems();
        Material iconMat = (receiveItems.isEmpty())
                ? Material.BARRIER
                : receiveItems.get(0).getMaterial();

        ItemStack icon = new ItemStack(iconMat);
        ItemMeta meta = icon.getItemMeta();

        // タイトル
        String shortId = shop.getId().substring(0, 8);
        meta.displayName(Component.text(shop.isEnabled() ? "【有効】 " : "【無効】 ",
                        shop.isEnabled() ? NamedTextColor.GREEN : NamedTextColor.RED)
                .append(Component.text(shop.label(), NamedTextColor.YELLOW))
                .decoration(TextDecoration.ITALIC, false));

        // Lore組み立て
        List<Component> lore = new ArrayList<>();
        lore.add(Component.text("━━━━━━━━━━━━", NamedTextColor.DARK_GRAY)
                .decoration(TextDecoration.ITALIC, false));

        // 支払い
        lore.add(Component.text("💰 支払い:", NamedTextColor.GOLD)
                .decoration(TextDecoration.ITALIC, false));
        for (TradeItem t : shop.getPayItems()) {
            lore.add(Component.text("  ・" + Icons.label(t),
                    NamedTextColor.WHITE).decoration(TextDecoration.ITALIC, false));
        }

        // 受取
        lore.add(Component.text("🎁 受取:", NamedTextColor.GREEN)
                .decoration(TextDecoration.ITALIC, false));
        for (TradeItem t : shop.getReceiveItems()) {
            lore.add(Component.text("  ・" + Icons.label(t),
                    NamedTextColor.WHITE).decoration(TextDecoration.ITALIC, false));
        }

        lore.add(Component.text("━━━━━━━━━━━━", NamedTextColor.DARK_GRAY)
                .decoration(TextDecoration.ITALIC, false));

        if (shop.effectiveLimit() > 0 || shop.effectiveCooldown() > 0) {
            lore.add(Component.text("制限: 1人" + (shop.effectiveLimit() > 0 ? shop.effectiveLimit() + "回" : "無制限")
                    + " / CD " + shop.effectiveCooldown() + "秒", NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false));
        }

        if (!shop.getCategory().isEmpty()) {
            lore.add(Component.text("カテゴリ: " + shop.getCategory(), NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false));
        }

        // 出品者
        lore.add(Component.text("出品者: ", NamedTextColor.GRAY)
                .append(Component.text(shop.getOwnerName(), NamedTextColor.WHITE))
                .decoration(TextDecoration.ITALIC, false));

        lore.add(Component.text(""));

        // モード別の操作説明
        if (isEdit) {
            lore.add(Component.text("⚠️ 編集モード中", NamedTextColor.RED).decoration(TextDecoration.ITALIC, false));
            lore.add(Component.text("左クリック: 編集", NamedTextColor.YELLOW).decoration(TextDecoration.ITALIC, false));
            lore.add(Component.text("右クリック: 削除", NamedTextColor.RED).decoration(TextDecoration.ITALIC, false));
            lore.add(Component.text("Shift+左: NPC用コマンド", NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false));
        } else {
            lore.add(Component.text("▶ 左クリック: 詳細（閲覧のみ）", NamedTextColor.YELLOW).decoration(TextDecoration.ITALIC, false));
            lore.add(Component.text("▶ 右クリック: 設定（有効/無効・制限）", NamedTextColor.AQUA).decoration(TextDecoration.ITALIC, false));
        }
        lore.add(Component.text("Shift+右: 設定", NamedTextColor.DARK_GRAY).decoration(TextDecoration.ITALIC, false));

        meta.lore(lore);
        icon.setItemMeta(meta);
        return icon;
    }

    // ===================================================
    // 🔧 ヘルパー
    // ===================================================
    private static ItemStack createGlass() {
        ItemStack glass = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
        ItemMeta meta = glass.getItemMeta();
        meta.displayName(Component.text(" "));
        glass.setItemMeta(meta);
        return glass;
    }

    private static ItemStack createButton(Material mat, Component name, List<Component> lore) {
        ItemStack item = new ItemStack(mat);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(name.decoration(TextDecoration.ITALIC, false));

        // Lore の斜体解除
        List<Component> cleanLore = new ArrayList<>();
        for (Component c : lore) {
            cleanLore.add(c.decoration(TextDecoration.ITALIC, false));
        }
        meta.lore(cleanLore);

        item.setItemMeta(meta);
        return item;
    }

    // ===================================================
    // 🎯 外部から呼ぶ用（Listenerから）
    // ===================================================

    /**
     * スロット番号から ShopID を取得
     */
    public static String getShopIdBySlot(Player player, int slot) {
        Map<Integer, String> slotMap = slotToShopId.get(player.getUniqueId());
        if (slotMap == null) return null;
        return slotMap.get(slot);
    }

    /**
     * 現在のページ番号を取得
     */
    public static int getCurrentPage(Player player) {
        return currentPage.getOrDefault(player.getUniqueId(), 0);
    }

    /**
     * 編集モード切替
     */
    public static void toggleEditMode(Player player) {
        UUID uuid = player.getUniqueId();
        editMode.put(uuid, !editMode.getOrDefault(uuid, false));
    }

    /**
     * 編集モード中か？
     */
    public static boolean isEditMode(Player player) {
        return editMode.getOrDefault(player.getUniqueId(), false);
    }

    /**
     * セッションクリア（GUIを閉じる時など）
     */
    public static void clearSession(Player player) {
        UUID uuid = player.getUniqueId();
        currentPage.remove(uuid);
        editMode.remove(uuid);
        slotToShopId.remove(uuid);
        sortMode.remove(uuid);
        filterMode.remove(uuid);
        categoryFilter.remove(uuid);
        searchQuery.remove(uuid);
        waitingSearch.remove(uuid);
    }
}