package jp.matatabi.torismpshop.gui;

import jp.matatabi.torismpshop.data.ShopData;
import jp.matatabi.torismpshop.data.ShopStorage;
import jp.matatabi.torismpshop.data.TradeRules;
import jp.matatabi.torismpshop.data.UsageTracker;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.function.Consumer;

/** ⚙ 取引の設定（ページ切り替え式） */
public final class ShopSettingsGui {
    private ShopSettingsGui() {}

    private static final String[] PAGES = {"基本", "取引ルール", "在庫とリセット", "期間と権限"};
    private static final Material[] TAB_ICONS = {Material.NAME_TAG, Material.EMERALD, Material.CHEST, Material.CLOCK};
    private static final int TAB_START = 36;
    private static final int SLOT_BACK = 44;

    public static void open(Player player, ShopData shop) {
        open(player, shop, 0);
    }

    public static void open(Player player, ShopData shop, int page) {
        String id = shop.getId();
        Inventory inv = GuiHolder.create(45, Component.text("§8⚙ 取引の設定: " + PAGES[page]), e -> {
            int slot = e.getRawSlot();
            if (slot >= TAB_START && slot < TAB_START + PAGES.length) {
                ShopData now = manageable(player, id);
                if (now != null) open(player, now, slot - TAB_START);
            } else if (slot == SLOT_BACK) {
                ShopListGui.open(player);
            } else {
                switch (page) {
                    case 0 -> clickBasic(player, id, slot);
                    case 1 -> clickRules(player, id, slot);
                    case 2 -> clickStock(player, id, slot);
                    default -> clickPeriod(player, id, slot);
                }
            }
        });
        Icons.fill(inv);
        inv.setItem(4, Icons.shop(shop));
        switch (page) {
            case 0 -> drawBasic(inv, shop);
            case 1 -> drawRules(inv, shop);
            case 2 -> drawStock(inv, shop);
            default -> drawPeriod(inv, shop);
        }
        for (int i = 0; i < PAGES.length; i++) {
            inv.setItem(TAB_START + i, i == page
                    ? Icons.of(Material.LIME_STAINED_GLASS_PANE, "§a§l▶ " + PAGES[i], "§7今のページ")
                    : Icons.of(TAB_ICONS[i], "§f" + PAGES[i], "§e▶ クリックで切り替え"));
        }
        inv.setItem(SLOT_BACK, Icons.of(Material.OAK_DOOR, "§e⬅ 取引一覧へ"));
        player.openInventory(inv);
    }

    // ===================== 基本 =====================
    private static void drawBasic(Inventory inv, ShopData shop) {
        inv.setItem(20, toggle(shop.isEnabled(), "取引の状態", "有効", "無効"));
        inv.setItem(22, Icons.of(Material.NAME_TAG, "§e名前: " + shop.label(), "§e▶ クリックで変更"));
        inv.setItem(24, Icons.of(Material.BOOKSHELF, "§eカテゴリ: " + (shop.getCategory().isEmpty() ? "なし" : shop.getCategory()),
                "§e▶ クリックで次のカテゴリへ", "§7種類は config.yml の categories で変更"));
        inv.setItem(31, Icons.of(Material.WRITABLE_BOOK, "§b📄 この取引を複製", "§7同じ内容を停止中の状態で作るよ"));
    }

    private static void clickBasic(Player player, String id, int slot) {
        switch (slot) {
            case 20 -> change(player, id, 0, s -> s.setEnabled(!s.isEnabled()));
            case 22 -> ask(player, id, 0, "§e取引の名前をチャットで入力してね（24文字まで / 「-」で名前を消す）", input -> {
                if (input.length() > 24) throw new IllegalArgumentException("名前は24文字までだよ");
                return s -> s.setName(input.equals("-") ? "" : input);
            });
            case 24 -> change(player, id, 0, s -> s.setCategory(nextCategory(s.getCategory())));
            case 31 -> duplicate(player, id);
            default -> { }
        }
    }

    // ===================== 取引ルール =====================
    private static void drawRules(Inventory inv, ShopData shop) {
        inv.setItem(19, toggle(shop.isBulk(), "まとめて取引", "許可", "不許可"));
        String mode = shop.getRules().confirmMode;
        inv.setItem(21, Icons.of(mode.equals("on") ? Material.LIME_DYE : mode.equals("high") ? Material.YELLOW_DYE : Material.GRAY_DYE,
                "§f最終確認: " + (mode.equals("on") ? "§a§lON" : mode.equals("high") ? "§e§l高額のみ" : "§c§lOFF"),
                "§7高額の基準は config.yml の confirm.money-threshold", "§e▶ クリックで OFF → 高額のみ → ON"));
        inv.setItem(23, toggle(shop.isLimitOn(), "回数制限（1人）", "ON", "OFF"));
        inv.setItem(25, toggle(shop.isCooldownOn(), "クールダウン", "ON", "OFF"));
        inv.setItem(28, Icons.of(Material.MILK_BUCKET, "§b♻ 利用回数のリセット", "§7プレイヤーを選んで、または全員"));
        inv.setItem(32, Icons.of(Material.PAPER, "§e回数: 1人 " + shop.getLimitPerPlayer() + " 回",
                shop.isLimitOn() ? "§a適用中" : "§7今は OFF（設定すると ON になるよ）", "§e▶ クリックで変更"));
        inv.setItem(34, Icons.of(Material.CLOCK, "§eクールダウン: " + shop.getCooldownSec() + " 秒",
                shop.isCooldownOn() ? "§a適用中" : "§7今は OFF（設定すると ON になるよ）", "§e▶ クリックで変更"));
    }

    private static void clickRules(Player player, String id, int slot) {
        switch (slot) {
            case 19 -> change(player, id, 1, s -> s.setBulk(!s.isBulk()));
            case 21 -> change(player, id, 1, s -> s.getRules().confirmMode =
                    next(s.getRules().confirmMode, "off", "high", "on"));
            case 23 -> change(player, id, 1, s -> s.setLimitOn(!s.isLimitOn()));
            case 25 -> change(player, id, 1, s -> s.setCooldownOn(!s.isCooldownOn()));
            case 28 -> {
                ShopData now = manageable(player, id);
                if (now != null) UsageResetGui.open(player, now, 0);
            }
            case 32 -> number(player, id, 1, "§8回数の設定", "回", new int[]{1, 2, 5, 10, 50, 100, 1000},
                    s -> s.getLimitPerPlayer(), (s, v) -> {
                        s.setLimitPerPlayer(v);
                        s.setLimitOn(v > 0);
                    });
            case 34 -> number(player, id, 1, "§8クールダウン秒の設定", "秒", new int[]{1, 10, 30, 60, 600, 3600, 86400},
                    s -> s.getCooldownSec(), (s, v) -> {
                        s.setCooldownSec(v);
                        s.setCooldownOn(v > 0);
                    });
            default -> { }
        }
    }

    // ===================== 在庫とリセット =====================
    private static void drawStock(Inventory inv, ShopData shop) {
        TradeRules r = shop.getRules();
        UsageTracker.roll(shop);
        inv.setItem(19, toggle(r.stockOn, "全体の在庫", "使う", "無制限"));
        inv.setItem(28, Icons.of(Material.CHEST, "§e在庫: " + r.stock + " 回分",
                "§7残り: §f" + Math.max(0, r.stock - UsageTracker.total(shop.getId())), "§e▶ クリックで設定（残りも満タンに）"));
        inv.setItem(30, Icons.of(Material.HOPPER, "§b♻ 在庫を満タンにする"));
        String target = switch (r.resetTarget) {
            case "player" -> "個人の回数";
            case "server" -> "全体の在庫";
            case "both" -> "両方";
            default -> "しない";
        };
        inv.setItem(23, Icons.of(Material.COMPASS, "§e定期リセット: " + target, "§e▶ クリックで切り替え"));
        inv.setItem(25, Icons.of(Material.REPEATER, "§eリセット間隔: " + r.resetHours + " 時間",
                "§724 = 毎日 / 168 = 毎週", "§e▶ クリックで変更"));
        inv.setItem(34, Icons.of(Material.CLOCK,
                "§e基準の日時: " + (r.resetBase == 0 ? "0:00" : TradeRules.format(r.resetBase)),
                r.resetActive() ? "§7次のリセット: §f" + TradeRules.format(
                        r.windowStart(System.currentTimeMillis()) + r.resetHours * 3_600_000L) : "§7今はリセットしないよ",
                "§e▶ クリックで変更"));
    }

    private static void clickStock(Player player, String id, int slot) {
        switch (slot) {
            case 19 -> change(player, id, 2, s -> s.getRules().stockOn = !s.getRules().stockOn);
            case 28 -> number(player, id, 2, "§8全体の在庫", "回分", new int[]{1, 5, 10, 50, 100, 1000, 10000},
                    s -> s.getRules().stock, (s, v) -> {
                        s.getRules().stock = v;
                        s.getRules().stockOn = v > 0;
                        UsageTracker.resetTotal(s.getId());
                    });
            case 30 -> change(player, id, 2, s -> UsageTracker.resetTotal(s.getId()));
            case 23 -> change(player, id, 2, s -> {
                s.getRules().resetTarget = next(s.getRules().resetTarget, "none", "player", "server", "both");
                UsageTracker.initWindow(s);
            });
            case 25 -> number(player, id, 2, "§8リセット間隔", "時間", new int[]{1, 6, 12, 24, 168},
                    s -> s.getRules().resetHours, (s, v) -> {
                        s.getRules().resetHours = v;
                        UsageTracker.initWindow(s);
                    });
            case 34 -> ask(player, id, 2, "§e基準の日時を入力してね（例: 04:00 / 2026-01-05 04:00 / 「-」で0:00に戻す）", input -> {
                long base = input.equals("-") ? 0 : TradeRules.parseTime(input);
                return s -> {
                    s.getRules().resetBase = base;
                    UsageTracker.initWindow(s);
                };
            });
            default -> { }
        }
    }

    // ===================== 期間と権限 =====================
    private static void drawPeriod(Inventory inv, ShopData shop) {
        TradeRules r = shop.getRules();
        inv.setItem(19, Icons.of(Material.LIME_BANNER, "§e開始: " + time(r.startAt), "§e▶ クリックで変更"));
        inv.setItem(21, Icons.of(Material.RED_BANNER, "§e終了: " + time(r.endAt), "§e▶ クリックで変更"));
        inv.setItem(28, toggle(r.showBefore, "開始前に内容を", "見せる", "見せない"));
        inv.setItem(30, toggle(r.showAfter, "終了後に内容を", "見せる", "見せない"));
        inv.setItem(23, Icons.of(Material.TRIPWIRE_HOOK,
                "§e必要な権限: " + (r.requiredPerm.isEmpty() ? "なし" : r.requiredPerm),
                "§7例: group.vip", "§e▶ クリックで変更"));
        inv.setItem(25, Icons.of(Material.GOLD_NUGGET,
                "§e割引: " + (r.discounts.isEmpty() ? "なし" : r.discounts),
                "§7お金の支払いだけ安くなるよ", "§7例: group.vip:10,group.mvp:20", "§e▶ クリックで変更"));
    }

    private static void clickPeriod(Player player, String id, int slot) {
        switch (slot) {
            case 19, 21 -> {
                boolean start = slot == 19;
                ask(player, id, 3, "§e" + (start ? "開始" : "終了")
                        + "日時を入力してね（例: 2026-01-05 04:00 / 「-」でなし・サーバーの時刻）", input -> {
                    long at = input.equals("-") ? 0 : TradeRules.parseTime(input);
                    return s -> {
                        TradeRules r = s.getRules();
                        long from = start ? at : r.startAt;
                        long to = start ? r.endAt : at;
                        if (from > 0 && to > 0 && to <= from) {
                            player.sendMessage("§c終了は開始より後にしてね");
                            return;
                        }
                        r.startAt = from;
                        r.endAt = to;
                    };
                });
            }
            case 28 -> change(player, id, 3, s -> s.getRules().showBefore = !s.getRules().showBefore);
            case 30 -> change(player, id, 3, s -> s.getRules().showAfter = !s.getRules().showAfter);
            case 23 -> ask(player, id, 3, "§e必要な権限を入力してね（例: group.vip / 「-」でなし）", input -> {
                if (input.contains(" ")) throw new IllegalArgumentException("権限に空白は使えないよ");
                return s -> s.getRules().requiredPerm = input.equals("-") ? "" : input;
            });
            case 25 -> ask(player, id, 3, "§e割引を入力してね（例: group.vip:10,group.mvp:20 / 「-」でなし）", input -> {
                String value = input.equals("-") ? "" : input.replace(" ", "");
                TradeRules.parseDiscounts(value);
                return s -> s.getRules().discounts = value;
            });
            default -> { }
        }
    }

    // ===================== 共通 =====================
    private static String time(long ms) {
        return ms == 0 ? "なし" : TradeRules.format(ms);
    }

    private static String next(String current, String... values) {
        for (int i = 0; i < values.length; i++) {
            if (values[i].equals(current)) return values[(i + 1) % values.length];
        }
        return values[0];
    }

    private interface Input {
        /** 入力がおかしければ IllegalArgumentException */
        Consumer<ShopData> parse(String text);
    }

    /** チャット入力を受けて変更し、同じページに戻る */
    private static void ask(Player player, String id, int page, String message, Input input) {
        if (manageable(player, id) == null) return;
        ChatPrompt.ask(player, message, text -> {
            Consumer<ShopData> action = s -> { };
            if (!text.equalsIgnoreCase("cancel")) {
                try {
                    action = input.parse(text.trim());
                } catch (IllegalArgumentException ex) {
                    player.sendMessage("§c❌ " + ex.getMessage());
                }
            }
            change(player, id, page, action);
        });
    }

    private static void number(Player player, String id, int page, String title, String unit, int[] steps,
                               java.util.function.ToIntFunction<ShopData> current,
                               java.util.function.ObjIntConsumer<ShopData> apply) {
        ShopData shop = manageable(player, id);
        if (shop == null) return;
        NumberGui.open(player, title, unit, steps, current.applyAsInt(shop),
                value -> change(player, id, page, s -> apply.accept(s, value)),
                () -> {
                    ShopData now = manageable(player, id);
                    if (now != null) open(player, now, page);
                });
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
        UsageTracker.initWindow(copy);
        player.sendMessage("§a📄 複製したよ！今は停止中だから、内容を確認してから有効にしてね");
        open(player, copy);
    }

    /** なし → 1番目 → … → 最後 → なし */
    private static String nextCategory(String current) {
        java.util.List<String> list = jp.matatabi.torismpshop.ToriSmpShop.getInstance().getConfig().getStringList("categories");
        int next = list.indexOf(current) + 1;
        return next < list.size() ? list.get(next) : "";
    }

    private static ItemStack toggle(boolean on, String name, String onText, String offText) {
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

    private static void change(Player player, String id, int page, Consumer<ShopData> action) {
        ShopData shop = manageable(player, id);
        if (shop == null) return;
        action.accept(shop);
        ShopStorage.save(shop);
        open(player, shop, page);
    }
}
