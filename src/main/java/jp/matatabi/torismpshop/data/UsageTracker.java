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

    private UsageTracker() {}

    public static synchronized void init(Plugin plugin) {
        file = new File(plugin.getDataFolder(), "usage.yml");
        data.clear();
        if (!file.exists()) return;
        YamlConfiguration cfg = jp.matatabi.torismpshop.util.SafeYaml.load(file);
        if (cfg == null) return;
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

    /** times 回取引できないときは {メッセージキー, 置換文字, 値}、OKなら null */
    public static String[] check(ShopData shop, UUID player, int times) {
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

    public static synchronized void record(String shopId, UUID player, int times) {
        long[] e = data.computeIfAbsent(shopId, k -> new ConcurrentHashMap<>())
                .computeIfAbsent(player, k -> new long[]{0, 0});
        e[0] += times;
        e[1] = System.currentTimeMillis();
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
        AsyncWriter.writeAtomic(file, cfg.saveToString());
    }
}
