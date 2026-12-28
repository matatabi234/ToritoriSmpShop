package jp.matatabi.torismpshop.data;

import org.bukkit.entity.Player;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.Map;

/** 📏 取引ごとのルール（確認・在庫・定期リセット・期間・権限） */
public final class TradeRules {
    public static final String[] KEYS = {"confirm_mode", "stock_on", "stock", "reset_target", "reset_hours",
            "reset_base", "start_at", "end_at", "show_before", "show_after", "required_perm", "discounts"};

    public String confirmMode = "off";     // off / high / on
    public boolean stockOn;                // サーバー全体の在庫を使うか
    public int stock;                      // 全体で取引できる回数
    public String resetTarget = "none";    // none / player / server / both
    public int resetHours;                 // 何時間ごとにリセットするか
    public long resetBase;                 // 基準の日時(ms)。0 = 0時基準
    public long startAt;                   // 開始日時(ms)。0 = なし
    public long endAt;                     // 終了日時(ms)。0 = なし
    public boolean showBefore;             // 開始前に内容を見せるか
    public boolean showAfter;              // 終了後に内容を見せるか
    public String requiredPerm = "";       // 利用に必要な権限
    public String discounts = "";          // "権限:割引%,権限:割引%"

    public Map<String, Object> toMap() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("confirm_mode", confirmMode);
        m.put("stock_on", stockOn);
        m.put("stock", stock);
        m.put("reset_target", resetTarget);
        m.put("reset_hours", resetHours);
        m.put("reset_base", resetBase);
        m.put("start_at", startAt);
        m.put("end_at", endAt);
        m.put("show_before", showBefore);
        m.put("show_after", showAfter);
        m.put("required_perm", requiredPerm);
        m.put("discounts", discounts);
        return m;
    }

    public static TradeRules from(Map<String, Object> m) {
        TradeRules r = new TradeRules();
        if (m.get("confirm_mode") instanceof String s) r.confirmMode = s;
        else if (Boolean.TRUE.equals(m.get("confirm"))) r.confirmMode = "on";   // 前の版の設定
        if (m.get("stock_on") instanceof Boolean b) r.stockOn = b;
        if (m.get("stock") instanceof Number n) r.stock = Math.max(0, n.intValue());
        if (m.get("reset_target") instanceof String s) r.resetTarget = s;
        if (m.get("reset_hours") instanceof Number n) r.resetHours = Math.max(0, n.intValue());
        if (m.get("reset_base") instanceof Number n) r.resetBase = n.longValue();
        if (m.get("start_at") instanceof Number n) r.startAt = n.longValue();
        if (m.get("end_at") instanceof Number n) r.endAt = n.longValue();
        if (m.get("show_before") instanceof Boolean b) r.showBefore = b;
        if (m.get("show_after") instanceof Boolean b) r.showAfter = b;
        if (m.get("required_perm") instanceof String s) r.requiredPerm = s;
        if (m.get("discounts") instanceof String s) r.discounts = s;
        return r;
    }

    public TradeRules copy() {
        return from(toMap());
    }

    // ===== 期間 =====
    /** -1 = 開始前 / 0 = 期間内 / 1 = 終了後 */
    public int period(long now) {
        if (startAt > 0 && now < startAt) return -1;
        if (endAt > 0 && now >= endAt) return 1;
        return 0;
    }

    // ===== 定期リセット =====
    public boolean resetActive() {
        return resetHours > 0 && !resetTarget.equals("none");
    }

    public boolean resetsPlayers() {
        return resetTarget.equals("player") || resetTarget.equals("both");
    }

    public boolean resetsServer() {
        return resetTarget.equals("server") || resetTarget.equals("both");
    }

    /** 今の区間が始まった時刻 */
    public long windowStart(long now) {
        long base = resetBase != 0 ? resetBase
                : LocalDate.of(2000, 1, 1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli();
        long length = resetHours * 3_600_000L;
        return base + Math.floorDiv(now - base, length) * length;
    }

    // ===== 権限 =====
    /** OPというだけでは通さず、実際に権限が設定されている人だけ true */
    private static boolean granted(Player p, String perm) {
        return p.isPermissionSet(perm) && p.hasPermission(perm);
    }

    public boolean allowed(Player p) {
        return requiredPerm.isEmpty() || granted(p, requiredPerm);
    }

    /** このプレイヤーの割引率（一番大きいもの） */
    public int discountFor(Player p) {
        int best = 0;
        for (Map.Entry<String, Integer> e : parseDiscounts(discounts).entrySet()) {
            if (e.getValue() > best && granted(p, e.getKey())) best = e.getValue();
        }
        return best;
    }

    /** 書式がおかしければ IllegalArgumentException */
    public static Map<String, Integer> parseDiscounts(String text) {
        Map<String, Integer> out = new LinkedHashMap<>();
        for (String part : text.split(",")) {
            String t = part.trim();
            if (t.isEmpty()) continue;
            int colon = t.lastIndexOf(':');
            if (colon <= 0) throw new IllegalArgumentException("「権限:割引%」の形で入力してね: " + t);
            int pct;
            try {
                pct = Integer.parseInt(t.substring(colon + 1).replace("%", "").trim());
            } catch (NumberFormatException ex) {
                throw new IllegalArgumentException("割引%は数字で入力してね: " + t);
            }
            if (pct < 1 || pct > 100) throw new IllegalArgumentException("割引は 1〜100% だよ: " + t);
            out.put(t.substring(0, colon).trim(), pct);
        }
        return out;
    }

    // ===== 日時の入力と表示 =====
    private static final DateTimeFormatter FULL = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    public static String format(long ms) {
        return FULL.format(LocalDateTime.ofInstant(Instant.ofEpochMilli(ms), ZoneId.systemDefault()));
    }

    /** "2026-01-05 04:00" / "01-05 04:00"（今年）/ "04:00"（今日） */
    public static long parseTime(String input) {
        String s = input.trim();
        LocalDate today = LocalDate.now();
        try {
            LocalDateTime t;
            if (s.length() <= 5) t = today.atTime(LocalTime.parse(s, DateTimeFormatter.ofPattern("H:mm")));
            else if (s.length() <= 11) t = LocalDateTime.parse(today.getYear() + "-" + s, FULL);
            else t = LocalDateTime.parse(s, FULL);
            return t.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
        } catch (DateTimeParseException ex) {
            throw new IllegalArgumentException("日時は 2026-01-05 04:00 の形で入力してね");
        }
    }
}
