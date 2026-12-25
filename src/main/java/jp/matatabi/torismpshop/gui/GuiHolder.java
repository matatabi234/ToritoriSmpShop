package jp.matatabi.torismpshop.gui;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

/**
 * 🛡️ このプラグインのGUI目印。
 * タイトル文字列ではなく Holder で判定するので、金床で名前を付けたチェスト等では反応しない。
 */
public final class GuiHolder implements InventoryHolder {

    private Inventory inventory;

    private GuiHolder() {}

    /** GUI用インベントリを作る（Bukkit.createInventory(null,...) の代わりに使う） */
    public static Inventory create(int size, Component title) {
        GuiHolder holder = new GuiHolder();
        Inventory inv = Bukkit.createInventory(holder, size, title);
        holder.inventory = inv;
        return inv;
    }

    public static boolean isGui(Inventory inv) {
        return inv != null && inv.getHolder(false) instanceof GuiHolder;
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }
}
