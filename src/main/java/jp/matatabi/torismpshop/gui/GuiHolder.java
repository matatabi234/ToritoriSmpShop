package jp.matatabi.torismpshop.gui;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

import java.util.function.Consumer;

/**
 * 🛡️ このプラグインのGUI目印。
 * タイトル文字列ではなく Holder で判定するので、金床で名前を付けたチェスト等では反応しない。
 * クリック処理を持たせたGUIは GuiGuardListener が呼び出す。
 */
public final class GuiHolder implements InventoryHolder {
    private Inventory inventory;
    private final Consumer<InventoryClickEvent> onClick;

    private GuiHolder(Consumer<InventoryClickEvent> onClick) {
        this.onClick = onClick;
    }

    /** GUI用インベントリを作る（Bukkit.createInventory(null,...) の代わりに使う） */
    public static Inventory create(int size, Component title) {
        return create(size, title, null);
    }

    public static Inventory create(int size, Component title, Consumer<InventoryClickEvent> onClick) {
        GuiHolder holder = new GuiHolder(onClick);
        Inventory inv = Bukkit.createInventory(holder, size, title);
        holder.inventory = inv;
        return inv;
    }

    public static boolean isGui(Inventory inv) {
        return inv != null && inv.getHolder(false) instanceof GuiHolder;
    }

    Consumer<InventoryClickEvent> onClick() {
        return onClick;
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }
}
