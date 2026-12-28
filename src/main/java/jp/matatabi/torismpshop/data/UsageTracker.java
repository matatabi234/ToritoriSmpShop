package jp.matatabi.torismpshop.data;

import jp.matatabi.torismpshop.util.AsyncWriter;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** 🔁 プレイヤーごとの取引回数・最終利用時刻（usage.yml） */
public final class UsageTracker {
    private static File file;
    /** shopId → (player → [回数, 最終利用ms]) */
    private static final Map<String, Map<UUID, long[]>> data = new ConcurrentHashMap<>();

    /** shopId → 全体で使われた回数 */
    private static final Map<String, Long> totals = new ConcurrentHashMap<>();
    /** shopId → 定期リセットの今の区間の開始時刻 */
    private static final Map<String, Long> windows = new ConcurrentHashMap<>();

    private UsageTracker() {}

    public static synchronized void init(Plugin plugin) {
        file = new File(plugin.getDataFolder(), "usage.yml");
        data.clear();
        totals.clear();
        windows.clear();
        if (!file.exists()) return;
        YamlConfiguration cfg = jp.matatabi.torismpshop.util.SafeYaml.load(file);
        if (cfg == null) return;
        ConfigurationSection t = cfg.getConfigurationSection("total");
        if (t != null) for (String id : t.getKeys(false)) totals.put(id, t.getLong(id));
        ConfigurationSection w = cfg.getConfigurationSection("window");
        if (w != null) for (String id : w.getKeys(false)) windows.put(id, w.getLong(id));
        ConfigurationSection root = cfg.getConfigurationSection("usage");
        if (root == null) return;
        for (String shopId : root.getKeys(false)) {
            ConfigurationSection sec = root.getConfigurationSection(shopId);
            if (sec == null) continue;
            Map<UUID, long[]> m = new ConcurrentHashMap<>();
            for (String u : sec.getKeys(false)) {
                try {
                    m.put(UUID.fromString(u), new long[]{sec.getLong(u + ".count"), sec.getLong(u + ".last")});
                } catch (IllegalArgumentException ignored) {
                }
            }
            data.put(shopId, m);
        }
    }

    /** 定期リセットの時刻を過ぎていたら回数を戻す（使うときに確認するので、タイマーは使わない） */
    public static synchronized void roll(ShopData shop) {
        TradeRules r = shop.getRules();
        if (!r.resetActive()) return;
        long start = r.windowStart(System.currentTimeMillis());
        Long last = windows.get(shop.getId());
        if (last != null && start <= last) return;
        if (last != null) {
            if (r.resetsPlayers()) {
                Map<UUID, long[]> m = data.get(shop.getId());
                if (m != null) m.values().forEach(e -> e[0] = 0);   // クールダウンの時刻は残す
            }
            if (r.resetsServer()) totals.remove(shop.getId());
        }
        windows.put(shop.getId(), start);
        save();
    }

    /** リセットの設定を変えたときに、今の区間から数え始める（その場では戻さない） */
    public static synchronized void initWindow(ShopData shop) {
        TradeRules r = shop.getRules();
        if (r.resetActive()) windows.put(shop.getId(), r.windowStart(System.currentTimeMillis()));
        else windows.remove(shop.getId());
        save();
    }

    public static long total(String shopId) {
        return totals.getOrDefault(shopId, 0L);
    }

    public static synchronized void resetTotal(String shopId) {
        if (totals.remove(shopId) != null) save();
    }

    /** times 回取引できないときは {メッセージキー, 置換文字, 値}、OKなら null */
    public static String[] check(ShopData shop, UUID player, int times) {
        roll(shop);
        if (shop.getRules().stockOn) {
            long left = shop.getRules().stock - total(shop.getId());
            if (left <= 0) return new String[]{"stock-out"};
            if (times > left) return new String[]{"stock-remaining", "{remaining}", String.valueOf(left)};
        }
        int limit = shop.effectiveLimit();
        int cooldown = shop.effectiveCooldown();
        if (limit <= 0 && cooldown <= 0) return null;
        long[] e = data.getOrDefault(shop.getId(), Map.of()).get(player);
        long count = e == null ? 0 : e[0];
        if (limit > 0 && count >= limit) return new String[]{"limit-reached", "{limit}", String.valueOf(limit)};
        if (limit > 0 && count + times > limit) {
            return new String[]{"limit-remaining", "{remaining}", String.valueOf(limit - count)};
        }
        if (cooldown > 0 && e != null) {
            long left = cooldown * 1000L - (System.currentTimeMillis() - e[1]);
            if (left > 0) return new String[]{"cooldown", "{seconds}", String.valueOf((left + 999) / 1000)};
        }
        return null;
    }

    public static synchronized void record(ShopData shop, UUID player, int times) {
        roll(shop);
        long[] e = data.computeIfAbsent(shop.getId(), k -> new ConcurrentHashMap<>())
                .computeIfAbsent(player, k -> new long[]{0, 0});
        e[0] += times;
        e[1] = System.currentTimeMillis();
        totals.merge(shop.getId(), (long) times, Long::sum);
        save();
    }

    public static synchronized void reset(String shopId) {
        if (data.remove(shopId) != null) save();
    }

    public static synchronized void reset(String shopId, UUID player) {
        Map<UUID, long[]> m = data.get(shopId);
        if (m != null && m.remove(player) != null) save();
    }

    /** この取引を使ったことがあるプレイヤーと利用回数 */
    public static Map<UUID, Long> counts(String shopId) {
        Map<UUID, Long> out = new java.util.LinkedHashMap<>();
        data.getOrDefault(shopId, Map.of()).forEach((u, e) -> out.put(u, e[0]));
        return out;
    }

    private static void save() {
        if (file == null) return;
        YamlConfiguration cfg = new YamlConfiguration();
        for (Map.Entry<String, Map<UUID, long[]>> s : data.entrySet()) {
            for (Map.Entry<UUID, long[]> p : s.getValue().entrySet()) {
                String path = "usage." + s.getKey() + "." + p.getKey();
                cfg.set(path + ".count", p.getValue()[0]);
                cfg.set(path + ".last", p.getValue()[1]);
            }
        }
        totals.forEach((id, n) -> cfg.set("total." + id, n));
        windows.forEach((id, n) -> cfg.set("window." + id, n));
        AsyncWriter.writeAtomic(file, cfg.saveToString());
    }
}
