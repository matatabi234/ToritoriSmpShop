package jp.matatabi.torismpshop.gui;

import jp.matatabi.torismpshop.data.ShopData;
import jp.matatabi.torismpshop.data.ShopStorage;
import jp.matatabi.torismpshop.data.UsageTracker;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;

import java.util.function.Consumer;

/** ⚙ 取引の設定（有効/無効・回数制限・クールダウン・利用回数リセット） */
public final class ShopSettingsGui {
    private ShopSettingsGui() {}

    public static void open(Player player, ShopData shop) {
        String id = shop.getId();
        Inventory inv = GuiHolder.create(45, Component.text("§8⚙ 取引の設定"), e -> {
            switch (e.getRawSlot()) {
                case 4 -> { }
                case 11 -> change(player, id, s -> s.setEnabled(!s.isEnabled()));
                case 13 -> change(player, id, s -> s.setLimitOn(!s.isLimitOn()));
                case 15 -> change(player, id, s -> s.setCooldownOn(!s.isCooldownOn()));
                case 22 -> editNumber(player, id, true);
                case 24 -> editNumber(player, id, false);
                case 31 -> {
                    ShopData now = manageable(player, id);
                    if (now != null) UsageResetGui.open(player, now, 0);
                }
                case 40 -> ShopListGui.open(player);
                default -> { }
            }
        });
        Icons.fill(inv);
        inv.setItem(4, Icons.shop(shop));
        inv.setItem(11, toggle(shop.isEnabled(), "取引の状態", "有効", "無効"));
        inv.setItem(13, toggle(shop.isLimitOn(), "回数制限", "ON", "OFF"));
        inv.setItem(15, toggle(shop.isCooldownOn(), "クールダウン", "ON", "OFF"));
        inv.setItem(22, Icons.of(Material.PAPER, "§e回数: 1人 " + shop.getLimitPerPlayer() + " 回",
                shop.isLimitOn() ? "§a適用中" : "§7今は OFF（設定すると ON になるよ）", "§e▶ クリックで変更"));
        inv.setItem(24, Icons.of(Material.CLOCK, "§eクールダウン: " + shop.getCooldownSec() + " 秒",
                shop.isCooldownOn() ? "§a適用中" : "§7今は OFF（設定すると ON になるよ）", "§e▶ クリックで変更"));
        inv.setItem(31, Icons.of(Material.MILK_BUCKET, "§b♻ 利用回数のリセット", "§7プレイヤーを選んで、または全員"));
        inv.setItem(40, Icons.of(Material.OAK_DOOR, "§e⬅ 取引一覧へ"));
        player.openInventory(inv);
    }

    private static org.bukkit.inventory.ItemStack toggle(boolean on, String name, String onText, String offText) {
        return Icons.of(on ? Material.LIME_DYE : Material.GRAY_DYE,
                "§f" + name + ": " + (on ? "§a§l" + onText : "§c§l" + offText), "§e▶ クリックで切り替え");
    }

    private static ShopData manageable(Player player, String id) {
        ShopData shop = ShopStorage.getById(id);
        if (shop == null || !shop.canManage(player)) {
            player.sendMessage("§cこの取引は変更できないよ💦");
            player.closeInventory();
            return null;
        }
        return shop;
    }

    private static void change(Player player, String id, Consumer<ShopData> action) {
        ShopData shop = manageable(player, id);
        if (shop == null) return;
        action.accept(shop);
        ShopStorage.save(shop);
        open(player, shop);
    }

    private static void editNumber(Player player, String id, boolean limit) {
        ShopData shop = manageable(player, id);
        if (shop == null) return;
        NumberGui.open(player, limit ? "§8回数の設定" : "§8クールダウン秒の設定", limit ? "回" : "秒",
                limit ? new int[]{1, 2, 5, 10, 50, 100, 1000} : new int[]{1, 10, 30, 60, 600, 3600, 86400},
                limit ? shop.getLimitPerPlayer() : shop.getCooldownSec(),
                value -> change(player, id, s -> {
                    if (limit) {
                        s.setLimitPerPlayer(value);
                        s.setLimitOn(value > 0);
                    } else {
                        s.setCooldownSec(value);
                        s.setCooldownOn(value > 0);
                    }
                }),
                () -> {
                    ShopData now = manageable(player, id);
                    if (now != null) open(player, now);
                });
    }
}
