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
                case 20 -> change(player, id, s -> s.setBulk(!s.isBulk()));
                case 42 -> change(player, id, s -> s.setConfirm(!s.isConfirm()));
                case 38 -> duplicate(player, id);
                case 22 -> editNumber(player, id, true);
                case 24 -> editNumber(player, id, false);
                case 31 -> {
                    ShopData now = manageable(player, id);
                    if (now != null) UsageResetGui.open(player, now, 0);
                }
                case 29 -> {
                    if (manageable(player, id) == null) return;
                    ChatPrompt.ask(player, "§e取引の名前をチャットで入力してね（24文字まで / 「-」で名前を消す）", input -> {
                        if (input.equalsIgnoreCase("cancel")) {
                            change(player, id, s -> { });
                        } else if (input.length() > 24) {
                            player.sendMessage("§c名前は24文字までだよ");
                            change(player, id, s -> { });
                        } else {
                            change(player, id, s -> s.setName(input.equals("-") ? "" : input));
                        }
                    });
                }
                case 33 -> change(player, id, s -> s.setCategory(nextCategory(s.getCategory())));
                case 40 -> ShopListGui.open(player);
                default -> { }
            }
        });
        Icons.fill(inv);
        inv.setItem(4, Icons.shop(shop));
        inv.setItem(11, toggle(shop.isEnabled(), "取引の状態", "有効", "無効"));
        inv.setItem(13, toggle(shop.isLimitOn(), "回数制限", "ON", "OFF"));
        inv.setItem(15, toggle(shop.isCooldownOn(), "クールダウン", "ON", "OFF"));
        inv.setItem(20, toggle(shop.isBulk(), "まとめて取引", "許可", "不許可"));
        inv.setItem(42, toggle(shop.isConfirm(), "毎回の最終確認", "ON", "高額のみ"));
        inv.setItem(38, Icons.of(Material.WRITABLE_BOOK, "§b📄 この取引を複製", "§7同じ内容を停止中の状態で作るよ"));
        inv.setItem(22, Icons.of(Material.PAPER, "§e回数: 1人 " + shop.getLimitPerPlayer() + " 回",
                shop.isLimitOn() ? "§a適用中" : "§7今は OFF（設定すると ON になるよ）", "§e▶ クリックで変更"));
        inv.setItem(24, Icons.of(Material.CLOCK, "§eクールダウン: " + shop.getCooldownSec() + " 秒",
                shop.isCooldownOn() ? "§a適用中" : "§7今は OFF（設定すると ON になるよ）", "§e▶ クリックで変更"));
        inv.setItem(31, Icons.of(Material.MILK_BUCKET, "§b♻ 利用回数のリセット", "§7プレイヤーを選んで、または全員"));
        inv.setItem(29, Icons.of(Material.NAME_TAG, "§e名前: " + shop.label(), "§e▶ クリックで変更"));
        inv.setItem(33, Icons.of(Material.BOOKSHELF, "§eカテゴリ: " + (shop.getCategory().isEmpty() ? "なし" : shop.getCategory()),
                "§e▶ クリックで次のカテゴリへ", "§7種類は config.yml の categories で変更"));
        inv.setItem(40, Icons.of(Material.OAK_DOOR, "§e⬅ 取引一覧へ"));
        player.openInventory(inv);
    }

    private static void duplicate(Player player, String id) {
        ShopData shop = manageable(player, id);
        if (shop == null) return;
        if (!player.hasPermission("torismpshop.torishop.admin.gui")) {
            player.sendMessage("§c取引を作る権限がないよ💦");
            return;
        }
        ShopData copy = shop.duplicate(player);
        ShopStorage.save(copy);
        player.sendMessage("§a📄 複製したよ！今は停止中だから、内容を確認してから有効にしてね");
        open(player, copy);
    }

    /** なし → 1番目 → … → 最後 → なし */
    private static String nextCategory(String current) {
        java.util.List<String> list = jp.matatabi.torismpshop.ToriSmpShop.getInstance().getConfig().getStringList("categories");
        int next = list.indexOf(current) + 1;
        return next < list.size() ? list.get(next) : "";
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
