package jp.matatabi.torismpshop.gui;

import jp.matatabi.torismpshop.data.MoneyUtil;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;

import java.util.function.IntConsumer;

/** 🔢 整数の設定GUI（お金設定GUIと同じ操作: ＋－ボタン / チャット入力） */
public final class NumberGui {
    private static final int MAX = 1_000_000_000;

    private NumberGui() {}

    public static void open(Player player, String title, String unit, int[] steps, int value,
                            IntConsumer onConfirm, Runnable onCancel) {
        open(player, title, unit, steps, value, "§70 にすると OFF になるよ", onConfirm, onCancel);
    }

    public static void open(Player player, String title, String unit, int[] steps, int value, String hint,
                            IntConsumer onConfirm, Runnable onCancel) {
        Inventory inv = GuiHolder.create(45, Component.text(title), e -> {
            int slot = e.getRawSlot();
            if (slot >= 10 && slot < 10 + steps.length) {
                open(player, title, unit, steps, clamp((long) value + steps[slot - 10]), hint, onConfirm, onCancel);
            } else if (slot >= 19 && slot < 19 + steps.length) {
                open(player, title, unit, steps, clamp((long) value - steps[slot - 19]), hint, onConfirm, onCancel);
            } else if (slot == 29) {
                ChatPrompt.ask(player, "§e数字をチャットで入力してね（例: 10 / 1k）", input -> {
                    int next = value;
                    if (!input.equalsIgnoreCase("cancel")) {
                        try {
                            next = input.equals("0") ? 0 : clamp(MoneyUtil.parse(input).longValue());
                        } catch (MoneyUtil.MoneyParseException ex) {
                            player.sendMessage("§c❌ " + ex.getMessage());
                        }
                    }
                    open(player, title, unit, steps, next, hint, onConfirm, onCancel);
                });
            } else if (slot == 33) {
                open(player, title, unit, steps, 0, hint, onConfirm, onCancel);
            } else if (slot == 38) {
                onCancel.run();
            } else if (slot == 42) {
                onConfirm.accept(value);
            }
        });
        Icons.fill(inv);
        inv.setItem(4, Icons.of(Material.GOLD_INGOT, "§6§l現在: " + value + " " + unit, hint));
        for (int i = 0; i < steps.length; i++) {
            inv.setItem(10 + i, Icons.of(Material.LIME_STAINED_GLASS_PANE, "§a§l+" + steps[i]));
            inv.setItem(19 + i, Icons.of(Material.RED_STAINED_GLASS_PANE, "§c§l-" + steps[i]));
        }
        inv.setItem(29, Icons.of(Material.PAPER, "§e§l⌨ チャットで入力"));
        inv.setItem(33, Icons.of(Material.BARRIER, "§c§l0に戻す"));
        inv.setItem(38, Icons.of(Material.RED_CONCRETE, "§c§l❌ キャンセル"));
        inv.setItem(42, Icons.of(Material.LIME_CONCRETE, "§a§l✅ 決定"));
        player.openInventory(inv);
    }

    private static int clamp(long v) {
        return (int) Math.max(0, Math.min(MAX, v));
    }
}
