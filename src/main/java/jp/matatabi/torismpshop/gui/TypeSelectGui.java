package jp.matatabi.torismpshop.gui;

import jp.matatabi.torismpshop.economy.VaultBridge;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;

/** ➕ 追加するのは「アイテム」か「お金」かを選ぶGUI */
public class TypeSelectGui {

    public static final String TITLE = "§b➕ 追加する種類を選ぼう";

    public static final int SLOT_ITEM = 11;
    public static final int SLOT_MONEY = 15;
    public static final int SLOT_BACK = 22;

    public static void open(Player player) {
        Inventory gui = GuiHolder.create(27, Component.text(TITLE));

        gui.setItem(SLOT_ITEM, button(Material.CHEST, "§a§l🎁 アイテム", "§7アイテムを取引に追加するよ", "", "§e▶ クリックで選ぶ"));

        boolean eco = false;
        try { eco = VaultBridge.isAvailable(); } catch (Throwable ignored) { }
        gui.setItem(SLOT_MONEY, button(Material.GOLD_INGOT, "§6§l💰 お金", "§7Vault経由のお金を取引に追加するよ",
                eco ? "§a経済プラグイン: 検出OK" : "§c経済プラグイン未検出（設定はできるけど取引はできないよ）",
                "", "§e▶ クリックで選ぶ"));

        gui.setItem(SLOT_BACK, button(Material.ARROW, "§7§l⬅ 戻る", "§7リストに戻るよ"));
        player.openInventory(gui);
    }

    private static ItemStack button(Material mat, String name, String... lore) {
        ItemStack item = new ItemStack(mat);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Component.text(name).decoration(TextDecoration.ITALIC, false));
        List<Component> l = new ArrayList<>();
        for (String s : lore) l.add(Component.text(s).decoration(TextDecoration.ITALIC, false));
        meta.lore(l);
        item.setItemMeta(meta);
        return item;
    }
}
