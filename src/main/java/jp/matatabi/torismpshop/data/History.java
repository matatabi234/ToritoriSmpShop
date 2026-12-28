package jp.matatabi.torismpshop.data;

import jp.matatabi.torismpshop.ToriSmpShop;
import jp.matatabi.torismpshop.util.AsyncWriter;
import jp.matatabi.torismpshop.util.ConfigUpdater;
import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * 🗃 ログ閲覧と統計用のデータベース（history.db / Paper に入っている SQLite を使う）。
 * 接続は AsyncWriter の1本スレッドからだけ使う。
 */
public final class History {
    public record Entry(long time, String player, String shopId, String shopName, int times,
                        String pay, String receive, double paid, double received) {}
    public record Rank(String key, String name, long uses, double paid, double received) {}

    private static Connection db;
    private static File file;

    private History() {}

    public static void init(Plugin plugin) {
        file = new File(plugin.getDataFolder(), "history.db");
        AsyncWriter.submit(() -> {
            try {
                Class.forName("org.sqlite.JDBC");
                db = DriverManager.getConnection("jdbc:sqlite:" + file.getAbsolutePath());
                try (Statement s = db.createStatement()) {
                    s.execute("CREATE TABLE IF NOT EXISTS history (time INTEGER, uuid TEXT, player TEXT, shop_id TEXT,"
                            + " shop_name TEXT, times INTEGER, pay TEXT, receive TEXT, paid REAL, received REAL)");
                    s.execute("CREATE INDEX IF NOT EXISTS history_time ON history(time)");
                    s.execute("CREATE TABLE IF NOT EXISTS stats (day TEXT, shop_id TEXT, shop_name TEXT, uuid TEXT,"
                            + " player TEXT, uses INTEGER, paid REAL, received REAL, PRIMARY KEY (day, shop_id, uuid))");
                }
            } catch (ClassNotFoundException | SQLException e) {
                plugin.getLogger().severe("history.db を開けないよ（ログ閲覧と統計は使えません）: " + e.getMessage());
            }
        });
        // 保存期間を過ぎた記録は、起動時と1時間ごとに消す
        Bukkit.getAsyncScheduler().runAtFixedRate(plugin, t -> AsyncWriter.submit(History::purge), 5, 3600, TimeUnit.SECONDS);
    }

    public static void close() {
        AsyncWriter.submit(() -> {
            try {
                if (db != null) db.close();
            } catch (SQLException e) {
                e.printStackTrace();
            }
            db = null;
        });
    }

    static void record(String uuid, String player, String shopId, String shopName, int times,
                       String pay, String receive, double paid, double received) {
        var config = ToriSmpShop.getInstance().getConfig();
        boolean log = config.getBoolean("trade-log.enabled", true);
        boolean stats = config.getBoolean("stats.enabled", true);
        long now = System.currentTimeMillis();
        AsyncWriter.submit(() -> {
            if (db == null) return;
            try {
                if (log) {
                    update("INSERT INTO history VALUES (?,?,?,?,?,?,?,?,?,?)",
                            now, uuid, player, shopId, shopName, times, pay, receive, paid, received);
                }
                if (stats) {
                    update("INSERT INTO stats VALUES (?,?,?,?,?,?,?,?) ON CONFLICT(day, shop_id, uuid) DO UPDATE SET"
                                    + " uses = uses + excluded.uses, paid = paid + excluded.paid,"
                                    + " received = received + excluded.received, shop_name = excluded.shop_name,"
                                    + " player = excluded.player",
                            LocalDate.now().toString(), shopId, shopName, uuid, player, times, paid, received);
                }
            } catch (SQLException e) {
                e.printStackTrace();
            }
        });
    }

    private static void update(String sql, Object... args) throws SQLException {
        try (PreparedStatement p = prepare(sql, args)) {
            p.executeUpdate();
        }
    }

    private static PreparedStatement prepare(String sql, Object... args) throws SQLException {
        PreparedStatement p = db.prepareStatement(sql);
        for (int i = 0; i < args.length; i++) p.setObject(i + 1, args[i]);
        return p;
    }

    private static void purge() {
        if (db == null || ConfigUpdater.isConfigBroken()) return;
        var config = ToriSmpShop.getInstance().getConfig();
        int logDays = config.getInt("trade-log.keep-days", 30);
        int statDays = config.getInt("stats.keep-days", 90);
        try {
            if (logDays > 0) update("DELETE FROM history WHERE time < ?", since(logDays + 1));
            if (statDays > 0) update("DELETE FROM stats WHERE day < ?", LocalDate.now().minusDays(statDays).toString());
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }

    /** 今日を含めて days 日分の開始時刻（0 = 全部） */
    private static long since(int days) {
        if (days <= 0) return 0;
        return LocalDate.now().minusDays(days - 1L).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli();
    }

    /** 新しい順。player / shopId は null なら絞り込まない。結果は IO スレッドで渡す（失敗は null） */
    public static void search(String player, String shopId, int days, int offset, int limit, Consumer<List<Entry>> out) {
        AsyncWriter.submit(() -> {
            List<Entry> list = new ArrayList<>();
            StringBuilder sql = new StringBuilder("SELECT * FROM history WHERE time >= ?");
            List<Object> args = new ArrayList<>();
            args.add(since(days));
            if (player != null) {
                sql.append(" AND player = ? COLLATE NOCASE");
                args.add(player);
            }
            if (shopId != null) {
                sql.append(" AND shop_id = ?");
                args.add(shopId);
            }
            sql.append(" ORDER BY time DESC LIMIT ? OFFSET ?");
            args.add(limit);
            args.add(offset);
            if (db == null) {
                out.accept(null);
                return;
            }
            try (PreparedStatement p = prepare(sql.toString(), args.toArray()); ResultSet r = p.executeQuery()) {
                while (r.next()) {
                    list.add(new Entry(r.getLong("time"), r.getString("player"), r.getString("shop_id"),
                            r.getString("shop_name"), r.getInt("times"), r.getString("pay"), r.getString("receive"),
                            r.getDouble("paid"), r.getDouble("received")));
                }
                out.accept(list);
            } catch (SQLException e) {
                e.printStackTrace();
                out.accept(null);
            }
        });
    }

    /** 取引ごと（またはプレイヤーごと）の合計。回数の多い順に45件 */
    public static void ranking(boolean byPlayer, int days, Consumer<List<Rank>> out) {
        AsyncWriter.submit(() -> {
            if (db == null) {
                out.accept(null);
                return;
            }
            String key = byPlayer ? "uuid" : "shop_id";
            String name = byPlayer ? "player" : "shop_name";
            String sql = "SELECT " + key + ", MAX(" + name + "), SUM(uses), SUM(paid), SUM(received) FROM stats"
                    + " WHERE day >= ? GROUP BY " + key + " ORDER BY SUM(uses) DESC LIMIT 45";
            String from = days <= 0 ? "" : LocalDate.now().minusDays(days - 1L).toString();
            try (PreparedStatement p = prepare(sql, from); ResultSet r = p.executeQuery()) {
                List<Rank> list = new ArrayList<>();
                while (r.next()) {
                    list.add(new Rank(r.getString(1), r.getString(2), r.getLong(3), r.getDouble(4), r.getDouble(5)));
                }
                out.accept(list);
            } catch (SQLException e) {
                e.printStackTrace();
                out.accept(null);
            }
        });
    }
}
