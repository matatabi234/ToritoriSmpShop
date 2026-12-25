package jp.matatabi.torismpshop.gui;

import jp.matatabi.torismpshop.data.MoneyUtil;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * 💰 お金設定GUI
 * ボタンで増減 or チャットで入力（1k / 2.5m / 1万 など）
 */
public class MoneyGui {

    public static final String TITLE = "§6💰 お金設定";

    public static final int SIZE = 45;
    public static final int SLOT_DISPLAY = 4;
    public static final int SLOT_PLUS_START = 10;    // 10〜16
    public static final int SLOT_MINUS_START = 19;   // 19〜25
    public static final int SLOT_CHAT = 29;
    public static final int SLOT_CLEAR = 33;
    public static final int SLOT_CANCEL = 38;
    public static final int SLOT_CONFIRM = 42;

    /** ボタンの増減量（左から順に） */
    public static final long[] STEPS = {1, 10, 100, 1_000, 10_000, 100_000, 1_000_000};

    public static void open(Player player) {
        Inventory gui = GuiHolder.create(SIZE, Component.text(TITLE));

        ItemStack glass = named(Material.GRAY_STAINED_GLASS_PANE, " ");
        for (int i = 0; i < SIZE; i++) gui.setItem(i, glass);

        gui.setItem(SLOT_DISPLAY, createDisplay(NewItemSession.getTempMoney(player)));

        for (int i = 0; i < STEPS.length; i++) {
            String label = MoneyUtil.formatShort(BigDecimal.valueOf(STEPS[i]));
            gui.setItem(SLOT_PLUS_START + i,
                    named(Material.LIME_STAINED_GLASS_PANE, "§a§l+" + label, "§7クリックで増やす"));
            gui.setItem(SLOT_MINUS_START + i,
                    named(Material.RED_STAINED_GLASS_PANE, "§c§l-" + label, "§7クリックで減らす"));
        }

        gui.setItem(SLOT_CHAT, named(Material.PAPER, "§e§l⌨ チャットで入力",
                "§7例: §f1000 §7/ §f1k §7/ §f2.5m §7/ §f1万",
                "§7単位: k=千 m=百万 b=十億 t=兆 / 万 億 兆",
                "", "§e▶ クリックで入力開始"));
        gui.setItem(SLOT_CLEAR, named(Material.BARRIER, "§c§l0に戻す"));
        gui.setItem(SLOT_CANCEL, named(Material.RED_CONCRETE, "§c§l❌ キャンセル", "§7設定せずに戻るよ"));

        boolean editing = NewItemSession.getEditingIndex(player) >= 0;
        gui.setItem(SLOT_CONFIRM, named(Material.LIME_CONCRETE,
                editing ? "§a§l✅ 更新" : "§a§l✅ 決定", "§7この金額をリストに" + (editing ? "反映" : "追加") + "するよ"));

        player.openInventory(gui);
    }

    /** 現在金額の表示アイテム */
    public static ItemStack createDisplay(BigDecimal amount) {
        return named(Material.GOLD_INGOT,
                "§6§l💰 金額: " + MoneyUtil.format(amount),
                "§7(" + MoneyUtil.formatShort(amount) + ")",
                "", "§7下のボタンで増減 / チャットで直接入力できるよ");
    }

    /** 取引画面・リストで使うお金アイコン */
    public static ItemStack icon(BigDecimal amount, boolean pay, String... extraLore) {
        List<String> lore = new ArrayList<>();
        lore.add(pay ? "§7お客が払うお金" : "§7お客が受け取るお金");
        lore.add("§7(" + MoneyUtil.formatShort(amount) + ")");
        for (String l : extraLore) lore.add(l);
        return named(Material.GOLD_INGOT, "§6§l💰 " + MoneyUtil.format(amount), lore.toArray(new String[0]));
    }

    private static ItemStack named(Material mat, String name, String... lore) {
        ItemStack item = new ItemStack(mat);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Component.text(name).decoration(TextDecoration.ITALIC, false));
        if (lore.length > 0) {
            List<Component> l = new ArrayList<>();
            for (String s : lore) l.add(Component.text(s).decoration(TextDecoration.ITALIC, false));
            meta.lore(l);
        }
        item.setItemMeta(meta);
        return item;
    }
}
