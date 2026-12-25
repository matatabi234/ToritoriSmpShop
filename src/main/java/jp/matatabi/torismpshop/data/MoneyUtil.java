package jp.matatabi.torismpshop.data;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.util.Locale;

/**
 * 💰 金額の解析・表示ユーティリティ（Bukkit非依存）
 * 対応: 1000 / 1,000 / 1k / 2.5k / 1m / 3b / 1t / 1万 / 1.5億 / 全角数字 / 先頭の $ ¥
 */
public final class MoneyUtil {

    private MoneyUtil() {}

    public static final BigDecimal MIN = new BigDecimal("0.01");
    public static final BigDecimal MAX = new BigDecimal("1000000000000"); // 1兆

    /** 解析失敗用の例外（メッセージはそのままプレイヤーに見せてよい） */
    public static class MoneyParseException extends Exception {
        public MoneyParseException(String message) {
            super(message);
        }
    }

    /**
     * 文字列を金額に変換する。小数点以下は2桁まで（切り捨て）。
     * 0以下・上限超えは例外。
     */
    public static BigDecimal parse(String input) throws MoneyParseException {
        if (input == null) throw new MoneyParseException("入力が空だよ");

        // 全角→半角、空白・カンマ・通貨記号を除去
        StringBuilder sb = new StringBuilder();
        for (char c : input.trim().toCharArray()) {
            if (c >= '０' && c <= '９') c = (char) (c - '０' + '0');
            else if (c == '．') c = '.';
            else if (c == '，' || c == ',' || c == '_' || c == ' ' || c == '　') continue;
            else if (c == '$' || c == '¥' || c == '￥') continue;
            sb.append(c);
        }
        String s = sb.toString().toLowerCase(Locale.ROOT);
        if (s.isEmpty()) throw new MoneyParseException("金額を入力してね（例: 1000 / 1k / 2.5m）");

        // 末尾の単位を判定
        BigDecimal multiplier = BigDecimal.ONE;
        String number = s;
        String[][] units = {
                {"k", "1000"}, {"m", "1000000"}, {"b", "1000000000"}, {"t", "1000000000000"},
                {"千", "1000"}, {"万", "10000"}, {"億", "100000000"}, {"兆", "1000000000000"}
        };
        for (String[] u : units) {
            if (s.endsWith(u[0])) {
                multiplier = new BigDecimal(u[1]);
                number = s.substring(0, s.length() - u[0].length());
                break;
            }
        }
        if (!number.matches("\\d+(\\.\\d+)?|\\.\\d+")) {
            throw new MoneyParseException("数字として読めなかったよ（例: 1000 / 1k / 2.5m / 1万）");
        }
        if (number.length() > 30) throw new MoneyParseException("桁が大きすぎるよ");

        BigDecimal value = new BigDecimal(number).multiply(multiplier).setScale(2, RoundingMode.DOWN);
        if (value.compareTo(MIN) < 0) throw new MoneyParseException("金額は " + format(MIN) + " 以上にしてね");
        if (value.compareTo(MAX) > 0) throw new MoneyParseException("金額は " + format(MAX) + " までだよ");
        return value;
    }

    /** 範囲内に丸める（ボタン操作用） */
    public static BigDecimal clamp(BigDecimal v) {
        if (v == null) return BigDecimal.ZERO;
        if (v.compareTo(MAX) > 0) return MAX;
        if (v.signum() < 0) return BigDecimal.ZERO;
        return v.setScale(2, RoundingMode.DOWN);
    }

    /** 表示用: 1,234 / 1,234.5 */
    public static String format(BigDecimal v) {
        if (v == null) return "0";
        DecimalFormat df = new DecimalFormat("#,##0.##");
        return df.format(v);
    }

    /** 表示用の短縮形: 1.5k / 2m（読みやすさ用） */
    public static String formatShort(BigDecimal v) {
        if (v == null) return "0";
        String[] suffix = {"", "k", "m", "b", "t"};
        BigDecimal x = v;
        int i = 0;
        BigDecimal thousand = new BigDecimal(1000);
        while (x.compareTo(thousand) >= 0 && i < suffix.length - 1) {
            x = x.divide(thousand, 4, RoundingMode.DOWN);
            i++;
        }
        return new DecimalFormat("#,##0.##").format(x) + suffix[i];
    }
}
