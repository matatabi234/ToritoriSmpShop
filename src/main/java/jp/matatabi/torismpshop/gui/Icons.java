package jp.matatabi.torismpshop.gui;

import jp.matatabi.torismpshop.data.ShopData;
import jp.matatabi.torismpshop.data.TradeItem;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;

/** 🎨 GUIアイコン作成の共通部品 */
final class Icons {
    private Icons() {}

    static ItemStack of(Material mat, String name, String... lore) {
        ItemStack item = new ItemStack(mat);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(text(name));
        if (lore.length > 0) {
            List<Component> l = new ArrayList<>();
            for (String s : lore) l.add(text(s));
            meta.lore(l);
        }
        item.setItemMeta(meta);
        return item;
    }

    private static Component text(String s) {
        return Component.text(s).decoration(TextDecoration.ITALIC, false);
    }

    static void fill(Inventory inv) {
        ItemStack glass = of(Material.GRAY_STAINED_GLASS_PANE, " ");
        for (int i = 0; i < inv.getSize(); i++) inv.setItem(i, glass);
    }

    /** 取引1件を表すアイコン（状態・内容つき） */
    static ItemStack shop(ShopData shop, String... footer) {
        List<String> lore = new ArrayList<>();
        lore.add("§6支払い:");
        for (TradeItem t : shop.getPayItems()) lore.add("§f  ・" + label(t));
        lore.add("§a受取:");
        for (TradeItem t : shop.getReceiveItems()) lore.add("§f  ・" + label(t));
        if (!shop.getCategory().isEmpty()) lore.add("§7カテゴリ: §f" + shop.getCategory());
        var rules = shop.getRules();
        if (rules.stockOn) lore.add("§7在庫: §f" + rules.stock + " 回分");
        if (rules.startAt > 0) lore.add("§7開始: §f" + jp.matatabi.torismpshop.data.TradeRules.format(rules.startAt));
        if (rules.endAt > 0) lore.add("§7終了: §f" + jp.matatabi.torismpshop.data.TradeRules.format(rules.endAt));
        if (!rules.requiredPerm.isEmpty()) lore.add("§7必要な権限: §f" + rules.requiredPerm);
        if (rules.randomHours > 0) lore.add("§dランダム変動: " + rules.randomHours + " 時間ごと");
        if (!rules.commands.isEmpty()) lore.add("§bコマンド特典: " + rules.commands.size() + " 件");
        lore.add("§7出品者: §f" + shop.getOwnerName());
        lore.add("");
        for (String f : footer) lore.add(f);
        Material mat = shop.getReceiveItems().isEmpty() ? Material.BARRIER : shop.getReceiveItems().get(0).getMaterial();
        return of(mat, (shop.isEnabled() ? "§a【有効】" : "§c【無効】") + " §e" + shop.label(),
                lore.toArray(new String[0]));
    }

    static String label(TradeItem t) {
        if (t.isMoney()) return "お金 " + jp.matatabi.torismpshop.data.MoneyUtil.format(t.getMoney());
        return t.getMaterial().name() + " x" + t.getAmount();
    }
}
