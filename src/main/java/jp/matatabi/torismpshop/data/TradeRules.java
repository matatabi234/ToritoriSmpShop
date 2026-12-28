package jp.matatabi.torismpshop.data;

import org.bukkit.entity.Player;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 📏 取引ごとのルール（確認・在庫・定期リセット・期間・権限） */
public final class TradeRules {
    public static final String[] KEYS = {"confirm_mode", "stock_on", "stock", "reset_target", "reset_hours",
            "reset_base", "start_at", "end_at", "show_before", "show_after", "required_perm", "discounts",
            "random_hours", "random_salt", "pay_pick", "receive_pick", "pay_range", "receive_range",
            "limit_range", "stock_range", "commands"};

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

    // ===== ランダム変動 =====
    public int randomHours;                // 何時間ごとに抽選し直すか（0 = 使わない）
    public int randomSalt;                 // 「今すぐ抽選し直す」で増やす
    public int payPick;                    // 支払いから何種類を抽選するか（0 = 全部）
    public int receivePick;
    public String payRange = "";           // 個数・金額の倍率 "80-120"（%）
    public String receiveRange = "";
    public String limitRange = "";         // 回数制限 "1-5"
    public String stockRange = "";         // 在庫 "10-50"

    /** 取引成立時に実行するコマンド */
    public List<String> commands = new ArrayList<>();

    /** "80-120" や "5" を {最小, 最大} に。空なら null、おかしければ IllegalArgumentException */
    public static int[] parseRange(String text) {
        if (text.isEmpty()) return null;
        String[] parts = text.replace("%", "").split("-", -1);
        try {
            int min = Integer.parseInt(parts[0].trim());
            int max = parts.length > 1 ? Integer.parseInt(parts[1].trim()) : min;
            if (parts.length > 2 || min < 1 || max < min || max > 100000) throw new NumberFormatException();
            return new int[]{min, max};
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("「最小-最大」の形で入力してね（例: 80-120）");
        }
    }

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
        m.put("random_hours", randomHours);
        m.put("random_salt", randomSalt);
        m.put("pay_pick", payPick);
        m.put("receive_pick", receivePick);
        m.put("pay_range", payRange);
        m.put("receive_range", receiveRange);
        m.put("limit_range", limitRange);
        m.put("stock_range", stockRange);
        m.put("commands", new ArrayList<>(commands));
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
        if (m.get("random_hours") instanceof Number n) r.randomHours = Math.max(0, n.intValue());
        if (m.get("random_salt") instanceof Number n) r.randomSalt = n.intValue();
        if (m.get("pay_pick") instanceof Number n) r.payPick = Math.max(0, n.intValue());
        if (m.get("receive_pick") instanceof Number n) r.receivePick = Math.max(0, n.intValue());
        if (m.get("pay_range") instanceof String s) r.payRange = s;
        if (m.get("receive_range") instanceof String s) r.receiveRange = s;
        if (m.get("limit_range") instanceof String s) r.limitRange = s;
        if (m.get("stock_range") instanceof String s) r.stockRange = s;
        if (m.get("commands") instanceof List<?> list) {
            for (Object o : list) r.commands.add(String.valueOf(o));
        }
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
        return windowStart(now, resetHours);
    }

    public long windowStart(long now, int hours) {
        long base = resetBase != 0 ? resetBase
                : LocalDate.of(2000, 1, 1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli();
        long length = hours * 3_600_000L;
        return base + Math.floorDiv(now - base, length) * length;
    }

    // ===== 権限 =====
    /** OPというだけでは通さず、実際に権限が設定されている人だけ true */
    private static boolean granted(Player p, String perm) {
        return p.isPermissionSet(perm) && p.hasPermission(perm);
    }

    public boolean allowed(Player p) {
        List<String> perms = requiredPerms();
        return perms.isEmpty() || perms.stream().anyMatch(x -> granted(p, x));   // どれか1つあればOK
    }

    /** 利用できる権限の一覧（カンマ区切りで保存） */
    public List<String> requiredPerms() {
        List<String> out = new ArrayList<>();
        for (String part : requiredPerm.split(",")) if (!part.isBlank()) out.add(part.trim());
        return out;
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
