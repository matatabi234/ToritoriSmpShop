package jp.matatabi.torismpshop.gui;

import jp.matatabi.torismpshop.data.ShopData;
import jp.matatabi.torismpshop.data.ShopStorage;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;

import java.util.List;

/** 👆 コマンドの対象になる取引を選ぶGUI */
public final class ShopPickerGui {
    private static final int PER_PAGE = 45;

    public enum Purpose {
        BIND_NPC("NPCに紐づける取引"), BIND_BLOCK("ブロックに紐づける取引"),
        ENABLE("有効にする取引"), DISABLE("無効にする取引"),
        SETTINGS("設定する取引"), RESET("回数をリセットする取引");

        private final String title;
        Purpose(String title) { this.title = title; }
    }

    private ShopPickerGui() {}

    public static void open(Player player, Purpose purpose) {
        open(player, purpose, 0);
    }

    private static void open(Player player, Purpose purpose, int requestedPage) {
        List<ShopData> shops = ShopStorage.getAll();
        shops.removeIf(s -> !s.canManage(player)
                || (purpose == Purpose.ENABLE && s.isEnabled())
                || (purpose == Purpose.DISABLE && !s.isEnabled()));
        int pages = Math.max(1, (shops.size() + PER_PAGE - 1) / PER_PAGE);
        int page = Math.max(0, Math.min(requestedPage, pages - 1));
        int start = page * PER_PAGE;

        Inventory inv = GuiHolder.create(54, Component.text("§5👆 " + purpose.title), e -> {
            int slot = e.getRawSlot();
            if (slot == 45) open(player, purpose, page - 1);
            else if (slot == 49) player.closeInventory();
            else if (slot == 53) open(player, purpose, page + 1);
            else if (slot < PER_PAGE && start + slot < shops.size()) {
                select(player, purpose, shops.get(start + slot).getId(), page);
            }
        });
        for (int i = 0; i < PER_PAGE && start + i < shops.size(); i++) {
            inv.setItem(i, Icons.shop(shops.get(start + i), "§e▶ クリックで選択"));
        }
        if (shops.isEmpty()) inv.setItem(22, Icons.of(Material.BARRIER, "§7対象の取引が無いよ"));
        if (page > 0) inv.setItem(45, Icons.of(Material.ARROW, "§e⬅ 前のページ"));
        inv.setItem(49, Icons.of(Material.BARRIER, "§c❌ 閉じる"));
        if (page < pages - 1) inv.setItem(53, Icons.of(Material.ARROW, "§e次のページ ➡"));
        player.openInventory(inv);
    }

    private static void select(Player player, Purpose purpose, String id, int page) {
        ShopData shop = ShopStorage.getById(id);
        if (shop == null || !shop.canManage(player)) {
            open(player, purpose, page);
            return;
        }
        switch (purpose) {
            case BIND_NPC, BIND_BLOCK -> {
                player.closeInventory();
                boolean npc = purpose == Purpose.BIND_NPC;
                EntryListener.start(player, npc ? EntryListener.Kind.BIND_ENTITY : EntryListener.Kind.BIND_BLOCK, id);
                player.sendMessage(npc ? "§a🔗 60秒以内に、紐付けたいNPCを右クリックしてね"
                        : "§a🔗 60秒以内に、紐付けたいブロックを右クリックしてね（感圧板もOK）");
            }
            case ENABLE, DISABLE -> {
                shop.setEnabled(purpose == Purpose.ENABLE);
                ShopStorage.save(shop);
                player.sendMessage(purpose == Purpose.ENABLE ? "§a▶ 取引を有効にしたよ" : "§e⏸ 取引を無効にしたよ");
                open(player, purpose, page);
            }
            case SETTINGS -> ShopSettingsGui.open(player, shop);
            case RESET -> UsageResetGui.open(player, shop, 0);
        }
    }
}
