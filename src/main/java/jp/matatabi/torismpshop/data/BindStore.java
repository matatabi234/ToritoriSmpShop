package jp.matatabi.torismpshop.data;

import jp.matatabi.torismpshop.util.AsyncWriter;
import org.bukkit.block.Block;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** 🔗 NPC(エンティティ)・ブロックと取引IDの紐付け（binds.yml）。看板は従来どおり看板自身に保存。 */
public final class BindStore {
    private static File file;
    private static final Map<UUID, String> entities = new ConcurrentHashMap<>();
    private static final Map<String, String> blocks = new ConcurrentHashMap<>();

    private BindStore() {}

    public static synchronized void init(Plugin plugin) {
        file = new File(plugin.getDataFolder(), "binds.yml");
        entities.clear();
        blocks.clear();
        if (!file.exists()) return;
        YamlConfiguration cfg = jp.matatabi.torismpshop.util.SafeYaml.load(file);
        if (cfg == null) return;
        for (String s : cfg.getStringList("entities")) {
            int i = s.lastIndexOf('=');
            if (i < 0) continue;
            try {
                entities.put(UUID.fromString(s.substring(0, i)), s.substring(i + 1));
            } catch (IllegalArgumentException ignored) {
            }
        }
        for (String s : cfg.getStringList("blocks")) {
            int i = s.lastIndexOf('=');
            if (i > 0) blocks.put(s.substring(0, i), s.substring(i + 1));
        }
    }

    public static String key(Block b) {
        return b.getWorld().getName() + "|" + b.getX() + "|" + b.getY() + "|" + b.getZ();
    }

    public static List<String> blockKeys() { return new ArrayList<>(blocks.keySet()); }
    public static String entityShop(UUID id) { return entities.get(id); }
    public static String blockShop(Block b) { return blocks.get(key(b)); }

    public static synchronized void bindEntity(UUID id, String shopId) { entities.put(id, shopId); save(); }
    public static synchronized boolean unbindEntity(UUID id) { boolean r = entities.remove(id) != null; if (r) save(); return r; }
    public static synchronized void bindBlock(Block b, String shopId) { blocks.put(key(b), shopId); save(); }
    public static synchronized boolean unbindBlock(Block b) { boolean r = blocks.remove(key(b)) != null; if (r) save(); return r; }

    /** 取引が削除されたときに、その取引への紐付けも消す */
    public static synchronized void removeShop(String shopId) {
        boolean a = entities.values().removeIf(shopId::equals);
        boolean b = blocks.values().removeIf(shopId::equals);
        if (a || b) save();
    }

    private static void save() {
        if (file == null) return;
        YamlConfiguration cfg = new YamlConfiguration();
        List<String> e = new ArrayList<>();
        entities.forEach((k, v) -> e.add(k + "=" + v));
        List<String> b = new ArrayList<>();
        blocks.forEach((k, v) -> b.add(k + "=" + v));
        cfg.set("entities", e);
        cfg.set("blocks", b);
        AsyncWriter.writeAtomic(file, cfg.saveToString());
    }
}
