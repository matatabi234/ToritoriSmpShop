package jp.matatabi.torismpshop.gui;

import jp.matatabi.torismpshop.data.Lockdown;
import jp.matatabi.torismpshop.data.MoneyUtil;
import jp.matatabi.torismpshop.data.PlayerSettingsManager;
import jp.matatabi.torismpshop.data.ShopData;
import jp.matatabi.torismpshop.data.TradeItem;
import jp.matatabi.torismpshop.data.UsageTracker;
import jp.matatabi.torismpshop.economy.VaultBridge;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;
import org.bukkit.inventory.meta.ItemMeta;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * 🧮 取引を times 回まとめて行えるかを調べる（実物には触らない）。
 * 画面の事前表示と実際の実行が、同じ判定を使う。
 *
 * @param problems 取引できない理由（{メッセージキー, 置換文字, 値, ...}）。空なら取引できる
 * @param result   取引後のインベントリ（36枠）。取引できないときは null
 */
public record TradePlan(List<String[]> problems, ItemStack[] result, BigDecimal pay, BigDecimal receive,
                        int discount) {

    public boolean ok() {
        return problems.isEmpty();
    }

    public static TradePlan check(Player player, ShopData shop, int times) {
        int discount = shop.getRules().discountFor(player);
        BigDecimal pay = money(shop.getPayItems(), times);
        if (discount > 0) {
            pay = pay.multiply(BigDecimal.valueOf(100 - discount))
                    .divide(BigDecimal.valueOf(100), 2, java.math.RoundingMode.DOWN);
        }
        BigDecimal receive = money(shop.getReceiveItems(), times);

        if (Lockdown.isActive()) return fail(pay, receive, msg("lockdown", "{reason}", Lockdown.reason()));
        if (!shop.isEnabled()) return fail(pay, receive, msg("disabled"));
        int period = shop.getRules().period(System.currentTimeMillis());
        if (period < 0) {
            return fail(pay, receive, msg("not-started", "{time}",
                    jp.matatabi.torismpshop.data.TradeRules.format(shop.getRules().startAt)));
        }
        if (period > 0) return fail(pay, receive, msg("ended"));
        if (!shop.getRules().allowed(player)) return fail(pay, receive, msg("no-permission"));
        if (!shop.getRules().commands.isEmpty()
                && !jp.matatabi.torismpshop.data.CommandRewards.isSafeName(player.getName())) {
            return fail(pay, receive, msg("command-invalid-name"));
        }
        if (times < 1 || (times > 1 && !shop.isBulk())) return fail(pay, receive, msg("changed"));
        String[] blocked = UsageTracker.check(shop, player.getUniqueId(), times);
        if (blocked != null) return fail(pay, receive, blocked);
        if (shop.getOwnerUuid().equals(player.getUniqueId())
                && !PlayerSettingsManager.get(player.getUniqueId()).isAllowSelfTrade()) {
            return fail(pay, receive, msg("self-trade"));
        }
        if ((pay.signum() > 0 || receive.signum() > 0) && !VaultBridge.isAvailable()) {
            return fail(pay, receive, msg("no-vault"));
        }
        if (pay.signum() > 0 && !VaultBridge.has(player, pay)) {
            return fail(pay, receive, msg("no-money"), msg("need-money", "{money}", MoneyUtil.format(pay)));
        }

        // コピー上で支払い→受け取りを試す（防具・オフハンドは対象外）
        ItemStack[] sim = cloneAll(player.getInventory().getStorageContents());
        for (TradeItem ti : shop.getPayItems()) {
            if (ti.isMoney()) continue;
            int need = total(ti, times);
            int missing = remove(sim, ti, need);
            if (missing > 0) {
                return fail(pay, receive, msg("no-item"), msg("need-item", "{item}", label(ti),
                        "{amount}", String.valueOf(need), "{missing}", String.valueOf(missing)));
            }
        }

        Inventory tmp = Bukkit.createInventory(null, 36);
        tmp.setContents(sim);
        for (TradeItem ti : shop.getReceiveItems()) {
            if (ti.isMoney()) continue;
            ItemStack template = ti.getItemStack();
            int remaining = total(ti, times);
            int max = Math.max(1, template.getMaxStackSize());
            while (remaining > 0) {
                int give = Math.min(remaining, max);
                ItemStack stack = template.clone();
                stack.setAmount(give);
                if (!tmp.addItem(stack).isEmpty()) {
                    return fail(pay, receive, msg("no-space"), msg("no-space-hint"));
                }
                remaining -= give;
            }
        }
        return new TradePlan(List.of(), tmp.getContents(), pay, receive, discount);
    }

    /** times 回分の支払い / 受け取り金額 */
    static BigDecimal money(List<TradeItem> items, int times) {
        BigDecimal sum = BigDecimal.ZERO;
        for (TradeItem t : items) if (t.isMoney()) sum = sum.add(t.getMoney());
        return sum.multiply(BigDecimal.valueOf(times));
    }

    private static int total(TradeItem ti, int times) {
        return (int) Math.min(Integer.MAX_VALUE, (long) ti.getAmount() * times);
    }

    private static String[] msg(String... keyAndPairs) {
        return keyAndPairs;
    }

    private static TradePlan fail(BigDecimal pay, BigDecimal receive, String[]... problems) {
        return new TradePlan(List.of(problems), null, pay, receive, 0);
    }

    private static ItemStack[] cloneAll(ItemStack[] src) {
        ItemStack[] out = new ItemStack[src.length];
        for (int i = 0; i < src.length; i++) out[i] = src[i] == null ? null : src[i].clone();
        return out;
    }

    /**
     * コピー上から条件を満たすアイテムを need 個差し引く。
     * 足りなければ何も変更せず「不足数」を返す。成功なら 0。
     * エンチャントが少ない（安い）アイテムから先に使う。
     */
    private static int remove(ItemStack[] sim, TradeItem ti, int need) {
        List<Integer> matches = new ArrayList<>();
        int have = 0;
        for (int i = 0; i < sim.length; i++) {
            ItemStack s = sim[i];
            if (s == null || s.getType().isAir()) continue;
            if (TradeGui.isSatisfiedBy(s, ti.getItemStack())) {
                matches.add(i);
                have += s.getAmount();
            }
        }
        if (have < need) return need - have;

        matches.sort(Comparator.<Integer>comparingInt(i -> enchantScore(sim[i])).thenComparingInt(i -> i));
        int remaining = need;
        for (int idx : matches) {
            if (remaining <= 0) break;
            ItemStack s = sim[idx];
            if (s.getAmount() <= remaining) {
                remaining -= s.getAmount();
                sim[idx] = null;
            } else {
                s.setAmount(s.getAmount() - remaining);
                remaining = 0;
            }
        }
        return 0;
    }

    private static int enchantScore(ItemStack item) {
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return 0;
        int score = 0;
        for (int lv : meta.getEnchants().values()) score += lv;
        if (meta instanceof EnchantmentStorageMeta store) {
            for (int lv : store.getStoredEnchants().values()) score += lv;
        }
        return score;
    }

    private static String label(TradeItem ti) {
        ItemStack st = ti.getItemStack();
        if (st.hasItemMeta() && st.getItemMeta().hasDisplayName()) {
            return PlainTextComponentSerializer.plainText().serialize(st.getItemMeta().displayName());
        }
        return st.getType().name();
    }
}
