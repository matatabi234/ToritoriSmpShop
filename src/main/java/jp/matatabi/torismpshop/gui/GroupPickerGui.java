package jp.matatabi.torismpshop.gui;

import jp.matatabi.torismpshop.data.ShopData;
import jp.matatabi.torismpshop.data.ShopStorage;
import jp.matatabi.torismpshop.data.TradeRules;
import jp.matatabi.torismpshop.util.LuckPermsHook;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 👥 LuckPerms のグループを選んで、利用条件や割引を設定する */
final class GroupPickerGui {
    private GroupPickerGui() {}

    private static final int PER_PAGE = 45;
    private static final int PERIOD_PAGE = 3;

    static void open(Player player, ShopData shop, boolean discount, int page) {
        String id = shop.getId();
        TradeRules rules = shop.getRules();
        Map<String, Integer> discounts = parse(rules.discounts);

        List<String> groups = LuckPermsHook.groups();
        if (groups == null) player.sendMessage("§eLuckPerms のグループを読めないので、手入力してね");
        List<String> perms = new ArrayList<>();
        if (groups != null) for (String g : groups) perms.add("group." + g);
        // 手入力した権限も一覧に出して、ここから直せるようにする
        List<String> chosen = rules.requiredPerms();
        for (String p : discount ? discounts.keySet() : chosen) {
            if (!p.isEmpty() && !perms.contains(p)) perms.add(p);
        }
        int last = Math.max(0, (perms.size() - 1) / PER_PAGE);
        int current = Math.max(0, Math.min(page, last));

        Inventory inv = GuiHolder.create(54, Component.text(discount ? "§8割引するグループ" : "§8利用できるグループ"), e -> {
            int slot = e.getRawSlot();
            int index = current * PER_PAGE + slot;
            if (slot >= 0 && slot < PER_PAGE && index < perms.size()) {
                String perm = perms.get(index);
                if (discount) askPercent(player, id, perm, current);
                else toggle(player, id, perm, current);
            } else if (slot == 45 && current > 0) {
                reopen(player, id, discount, current - 1);
            } else if (slot == 53 && current < last) {
                reopen(player, id, discount, current + 1);
            } else if (slot == 47) {
                ShopSettingsGui.change(player, id, PERIOD_PAGE, s -> {
                    if (discount) s.getRules().discounts = "";
                    else s.getRules().requiredPerm = "";
                });
            } else if (slot == 49) {
                ShopSettingsGui.change(player, id, PERIOD_PAGE, s -> { });
            } else if (slot == 51) {
                if (discount) typeDiscounts(player, id);
                else typePerm(player, id);
            }
        });
        for (int i = 0; i < PER_PAGE && current * PER_PAGE + i < perms.size(); i++) {
            String perm = perms.get(current * PER_PAGE + i);
            Integer pct = discounts.get(perm);
            boolean selected = discount ? pct != null : chosen.contains(perm);
            inv.setItem(i, Icons.of(selected ? Material.EMERALD : Material.PLAYER_HEAD,
                    (selected ? "§a" : "§f") + perm,
                    discount ? "§7割引: §f" + (pct == null ? "なし" : pct + "%") : (selected ? "§a選択中（どれか1つ持っていればOK）" : "§7未選択"),
                    "§e▶ クリックで" + (discount ? "割引%を設定" : selected ? "解除" : "追加")));
        }
        if (current > 0) inv.setItem(45, Icons.of(Material.ARROW, "§e前のページ"));
        if (current < last) inv.setItem(53, Icons.of(Material.ARROW, "§e次のページ"));
        inv.setItem(47, Icons.of(Material.BARRIER, discount ? "§c割引をすべて消す" : "§c条件なしにする"));
        inv.setItem(49, Icons.of(Material.OAK_DOOR, "§e⬅ 設定へ戻る"));
        inv.setItem(51, Icons.of(Material.PAPER, "§e⌨ 手入力", "§7グループ以外の権限も指定できるよ"));
        player.openInventory(inv);
    }

    private static void toggle(Player player, String id, String perm, int page) {
        ShopData shop = ShopSettingsGui.manageable(player, id);
        if (shop == null) return;
        List<String> list = shop.getRules().requiredPerms();
        if (!list.remove(perm)) list.add(perm);
        shop.getRules().requiredPerm = String.join(",", list);
        ShopStorage.save(shop);
        open(player, shop, false, page);
    }

    private static void reopen(Player player, String id, boolean discount, int page) {
        ShopData shop = ShopSettingsGui.manageable(player, id);
        if (shop != null) open(player, shop, discount, page);
    }

    private static void askPercent(Player player, String id, String perm, int page) {
        ShopData shop = ShopSettingsGui.manageable(player, id);
        if (shop == null) return;
        NumberGui.open(player, "§8割引の割合", "%", new int[]{1, 5, 10, 25},
                parse(shop.getRules().discounts).getOrDefault(perm, 0), "§7" + perm + "（0 で割引なし / 最大100）",
                value -> {
                    ShopData now = ShopSettingsGui.manageable(player, id);
                    if (now == null) return;
                    Map<String, Integer> map = parse(now.getRules().discounts);
                    if (value <= 0) map.remove(perm);
                    else map.put(perm, Math.min(100, value));
                    List<String> parts = new ArrayList<>();
                    map.forEach((k, v) -> parts.add(k + ":" + v));
                    ShopSettingsGui.change(player, id, PERIOD_PAGE, s -> s.getRules().discounts = String.join(",", parts));
                    reopen(player, id, true, page);
                },
                () -> reopen(player, id, true, page));
    }

    private static void typePerm(Player player, String id) {
        ShopSettingsGui.ask(player, id, PERIOD_PAGE, "§e必要な権限を入力してね（例: group.vip,group.mvp / 「-」でなし）", input -> {
            if (input.contains(" ")) throw new IllegalArgumentException("権限に空白は使えないよ");
            return s -> s.getRules().requiredPerm = input.equals("-") ? "" : input;
        });
    }

    private static void typeDiscounts(Player player, String id) {
        ShopSettingsGui.ask(player, id, PERIOD_PAGE, "§e割引を入力してね（例: group.vip:10,group.mvp:20 / 「-」でなし）", input -> {
            String value = input.equals("-") ? "" : input.replace(" ", "");
            TradeRules.parseDiscounts(value);
            return s -> s.getRules().discounts = value;
        });
    }

    private static Map<String, Integer> parse(String text) {
        try {
            return new LinkedHashMap<>(TradeRules.parseDiscounts(text));
        } catch (IllegalArgumentException e) {
            return new LinkedHashMap<>();
        }
    }
}
