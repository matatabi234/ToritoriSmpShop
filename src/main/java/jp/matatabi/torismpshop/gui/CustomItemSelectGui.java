package jp.matatabi.torismpshop.gui;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;

public class CustomItemSelectGui {

    public static final String TITLE = "§b➕ カスタムアイテム追加";

    // スロット定数
    public static final int SLOT_ITEM = 11;      // 🎁 アイテム設定
    public static final int SLOT_AMOUNT = 13;    // 🔢 個数設定
    public static final int SLOT_CONFIRM = 15;   // ✅ 決定
    public static final int SLOT_CANCEL = 22;    // ❌ キャンセル

    /**
     * GUI を開く
     */
    public static void open(Player player) {
        NewItemSession.setCustomMode(player, true);

        Inventory gui = GuiHolder.create(27, Component.text(TITLE));

        // ===== 🎁 アイテム設定 =====
        gui.setItem(SLOT_ITEM, createItemButton(player));

        // ===== 🔢 個数設定 =====
        gui.setItem(SLOT_AMOUNT, createAmountButton(player));

        // ===== ✅ 決定 =====
        gui.setItem(SLOT_CONFIRM, createConfirmButton(player));

        // ===== ❌ キャンセル =====
        gui.setItem(SLOT_CANCEL, createCancelButton());

        // ガラス板の設定
        ItemStack glass = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
        ItemMeta meta = glass.getItemMeta();
        meta.setDisplayName(" "); // 名前を消す
        glass.setItemMeta(meta);

        for (int i = 0; i < gui.getSize(); i++) {
            // 除外対象のスロットかチェック
            if (i == SLOT_ITEM || i == SLOT_CONFIRM || i == SLOT_CANCEL || i == SLOT_AMOUNT) {
                continue; // 除外対象ならスキップ
            }

            // それ以外にガラス板を設置
            gui.setItem(i, glass);
        }

        player.openInventory(gui);
    }

    /**
     * 🎁 アイテム設定ボタン
     */
    static ItemStack createItemButton(Player player) {
        ItemStack tempItem = NewItemSession.getTempItem(player);

        // 1. アイテムが未選択ならバリアを表示、選択済みならtempItemのクローンを作成
        ItemStack item;
        if (tempItem == null || tempItem.getType() == Material.AIR) {
            item = new ItemStack(Material.BARRIER);
            ItemMeta meta = item.getItemMeta();
            meta.displayName(Component.text("§c§l🎁 アイテム: 未設定")
                    .decoration(TextDecoration.ITALIC, false));
            meta.lore(List.of(
                    Component.text("§7下のインベントリの登録したいアイテムを").decoration(TextDecoration.ITALIC, false),
                    Component.text("§7クリックしてね（実物は減らないよ）").decoration(TextDecoration.ITALIC, false)));
            item.setItemMeta(meta);
        } else {
            // 💡 ここでクローンすることで、エンチャント・カスタム名・Loreを全て引き継ぐ！
            item = tempItem.clone();
        }

        return item;
    }

    /**
     * 🔢 個数設定ボタン
     */
    private static ItemStack createAmountButton(Player player) {
        int amount = NewItemSession.getTempAmount(player);

        ItemStack item = new ItemStack(Material.PAPER, Math.min(amount, 64));
        ItemMeta meta = item.getItemMeta();

        meta.displayName(Component.text("§e§l🔢 個数: " + amount + " 個")
                .decoration(TextDecoration.ITALIC, false));

        List<Component> lore = new ArrayList<>();
        lore.add(Component.text("").decoration(TextDecoration.ITALIC, false));
        lore.add(Component.text("§7取引で使う個数を決めるよ").decoration(TextDecoration.ITALIC, false));
        lore.add(Component.text("").decoration(TextDecoration.ITALIC, false));
        lore.add(Component.text("§e▶ クリックでチャット入力").decoration(TextDecoration.ITALIC, false));
        meta.lore(lore);

        item.setItemMeta(meta);
        return item;
    }

    /**
     * ✅ 決定ボタン（追加 or 更新）
     */
    private static ItemStack createConfirmButton(Player player) {
        boolean isEditing = NewItemSession.getEditingIndex(player) >= 0;

        ItemStack item = new ItemStack(Material.LIME_CONCRETE);
        ItemMeta meta = item.getItemMeta();

        if (isEditing) {
            meta.displayName(Component.text("§a§l✅ 更新")
                    .decoration(TextDecoration.ITALIC, false));
        } else {
            meta.displayName(Component.text("§a§l✅ 決定")
                    .decoration(TextDecoration.ITALIC, false));
        }

        List<Component> lore = new ArrayList<>();
        lore.add(Component.text("").decoration(TextDecoration.ITALIC, false));
        if (isEditing) {
            lore.add(Component.text("§7このアイテムの内容を更新するよ").decoration(TextDecoration.ITALIC, false));
        } else {
            lore.add(Component.text("§7このアイテムをリストに追加するよ").decoration(TextDecoration.ITALIC, false));
        }
        lore.add(Component.text("").decoration(TextDecoration.ITALIC, false));
        lore.add(Component.text("§e▶ クリックで確定").decoration(TextDecoration.ITALIC, false));
        meta.lore(lore);

        item.setItemMeta(meta);
        return item;
    }

    /**
     * ❌ キャンセルボタン
     */
    private static ItemStack createCancelButton() {
        ItemStack item = new ItemStack(Material.RED_CONCRETE);
        ItemMeta meta = item.getItemMeta();

        meta.displayName(Component.text("§c§l❌ キャンセル")
                .decoration(TextDecoration.ITALIC, false));

        List<Component> lore = new ArrayList<>();
        lore.add(Component.text("").decoration(TextDecoration.ITALIC, false));
        lore.add(Component.text("§7追加せずに戻るよ").decoration(TextDecoration.ITALIC, false));
        lore.add(Component.text("").decoration(TextDecoration.ITALIC, false));
        lore.add(Component.text("§e▶ クリックで戻る").decoration(TextDecoration.ITALIC, false));
        meta.lore(lore);

        item.setItemMeta(meta);
        return item;
    }
}
