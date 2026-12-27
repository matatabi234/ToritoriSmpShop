package jp.matatabi.torismpshop.data;

import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * 商品（ShopData）の保存・読み込み処理（shops.yml）
 *
 * 🛡️ 保存方式:
 *  - メモリ上の shops を「唯一の正」とする
 *  - メインスレッドで YAML 文字列を作り、専用の1本スレッドでファイルへ書く
 *    → 連続保存しても順番に1つずつ書かれるので、他の保存を上書きして消すことがない
 *  - 一時ファイルに書いてから置き換えるので、途中で落ちても壊れにくい
 */
public class ShopStorage {

    private static Plugin plugin;
    private static File shopsFile;

    private static final List<ShopData> shops = new java.util.concurrent.CopyOnWriteArrayList<>();

    private static ExecutorService writer;

    /** ごみ箱の中身（削除した取引） */
    public record Deleted(ShopData shop, long deletedAt) {}
    private static final List<Deleted> trash = new java.util.concurrent.CopyOnWriteArrayList<>();

    /** shops.yml が壊れている間は true（上書きを止める） */
    private static volatile boolean blocked;
    /** 読めなかった取引はそのまま書き戻して、消えないようにする */
    private static final List<Map<?, ?>> unreadable = new java.util.concurrent.CopyOnWriteArrayList<>();

    public static boolean isBlocked() { return blocked; }

    public static void initialize(Plugin pl) {
        plugin = pl;
        shopsFile = new File(plugin.getDataFolder(), "shops.yml");
        writer = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "ToriSmpShop-Writer");
            t.setDaemon(true);
            return t;
        });

        if (!plugin.getDataFolder().exists()) {
            plugin.getDataFolder().mkdirs();
        }
        if (!shopsFile.exists()) {
            try {
                shopsFile.createNewFile();
                plugin.getLogger().info("shops.yml を新規作成したよ🌅");
            } catch (IOException e) {
                plugin.getLogger().severe("shops.yml の作成に失敗: " + e.getMessage());
            }
        }
    }

    /** プラグイン停止時：溜まっている書き込みを終わらせる */
    public static void shutdown() {
        if (writer == null) return;
        writer.shutdown();
        try {
            if (!writer.awaitTermination(10, TimeUnit.SECONDS)) {
                plugin.getLogger().warning("shops.yml の書き込みが時間内に終わらなかったよ");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** 🌅 保存（同じIDなら上書き、無ければ追加）※メインスレッドから呼ぶ */
    public static synchronized void save(ShopData shop) {
        boolean replaced = false;
        for (int i = 0; i < shops.size(); i++) {
            if (shops.get(i).getId().equals(shop.getId())) {
                shops.set(i, shop);
                replaced = true;
                break;
            }
        }
        if (!replaced) shops.add(shop);
        writeAsync("商品を" + (replaced ? "更新" : "保存") + " (id=" + shop.getId() + ")");
    }

    /** ID指定で削除（メモリ・ファイル両方）※メインスレッドから呼ぶ */
    public static synchronized void delete(String id) {
        ShopData target = getById(id);
        if (target == null) {
            plugin.getLogger().warning("削除対象が見つからない: " + id);
            return;
        }
        // 紐付けと利用回数は、ごみ箱から完全に消すまで残す（復元したら元どおり使える）
        trash.add(0, new Deleted(target, System.currentTimeMillis()));
        shops.remove(target);
        writeTrash();
        writeAsync("商品を削除 (id=" + id + ")");
    }

    public static List<Deleted> getTrash() {
        return new ArrayList<>(trash);
    }

    /** ごみ箱から戻す */
    public static synchronized boolean restore(String id) {
        for (Deleted d : trash) {
            if (!d.shop().getId().equals(id)) continue;
            if (getById(id) == null) shops.add(d.shop());
            trash.remove(d);
            writeAsync("商品を復元 (id=" + id + ")");
            writeTrash();
            return true;
        }
        return false;
    }

    private static void writeTrash() {
        List<Map<String, Object>> list = new ArrayList<>();
        for (Deleted d : trash) {
            Map<String, Object> m = d.shop().toMap();
            m.put("deleted_at", d.deletedAt());
            list.add(m);
        }
        YamlConfiguration config = new YamlConfiguration();
        config.set("shops", list);
        String yaml = config.saveToString();
        writer.execute(() -> {
            try {
                File tmp = new File(shopsFile.getParentFile(), "trash.yml.tmp");
                Files.writeString(tmp.toPath(), yaml, StandardCharsets.UTF_8);
                Files.move(tmp.toPath(), new File(shopsFile.getParentFile(), "trash.yml").toPath(),
                        StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException e) {
                plugin.getLogger().severe("trash.yml の保存に失敗: " + e.getMessage());
            }
        });
    }

    /** ごみ箱の読み込み。保存期間(trash.keep-days)を過ぎたものは完全に削除する */
    private static void loadTrash() {
        trash.clear();
        File file = new File(shopsFile.getParentFile(), "trash.yml");
        if (!file.exists()) return;
        int days = plugin.getConfig().getInt("trash.keep-days", 30);
        long limit = days <= 0 || jp.matatabi.torismpshop.util.ConfigUpdater.isConfigBroken() ? 0 : System.currentTimeMillis() - days * 86_400_000L;
        boolean purged = false;
        YamlConfiguration stored = jp.matatabi.torismpshop.util.SafeYaml.load(file);
        if (stored == null) return;
        for (Map<?, ?> map : stored.getMapList("shops")) {
            try {
                YamlConfiguration temp = new YamlConfiguration();
                for (Map.Entry<?, ?> entry : map.entrySet()) temp.set(entry.getKey().toString(), entry.getValue());
                ShopData shop = ShopData.fromSection(temp);
                long at = temp.getLong("deleted_at");
                if (at < limit) {
                    BindStore.removeShop(shop.getId());
                    UsageTracker.reset(shop.getId());
                    purged = true;
                } else {
                    trash.add(new Deleted(shop, at));
                }
            } catch (Exception e) {
                plugin.getLogger().warning("ごみ箱の読み込みに失敗（スキップ）: " + e.getMessage());
                jp.matatabi.torismpshop.util.SafeYaml.copyAside(file, "old");
            }
        }
        if (purged) writeTrash();
    }

    /** 現在のメモリ内容をファイルへ書く（YAML化はここ=メインスレッド、書き込みだけ別スレッド） */
    private static void writeAsync(String reason) {
        if (blocked) {
            plugin.getLogger().severe("shops.yml が壊れているので保存できないよ（" + reason + "）");
            return;
        }
        final String yaml;
        try {
            YamlConfiguration config = new YamlConfiguration();
            List<Map<String, Object>> list = new ArrayList<>();
            for (ShopData s : shops) list.add(s.toMap());
            List<Object> all = new ArrayList<>(list);
            all.addAll(unreadable);
            config.set("shops", all);
            yaml = config.saveToString();
        } catch (Exception e) {
            plugin.getLogger().severe("shops.yml のデータ作成に失敗: " + e.getMessage());
            e.printStackTrace();
            return;
        }

        writer.execute(() -> {
            try {
                File tmp = new File(shopsFile.getParentFile(), "shops.yml.tmp");
                Files.writeString(tmp.toPath(), yaml, StandardCharsets.UTF_8);
                try {
                    Files.move(tmp.toPath(), shopsFile.toPath(),
                            StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                } catch (java.nio.file.AtomicMoveNotSupportedException ex) {
                    Files.move(tmp.toPath(), shopsFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
                }
            } catch (IOException e) {
                plugin.getLogger().severe("shops.yml の保存に失敗(" + reason + "): " + e.getMessage());
                e.printStackTrace();
            }
        });
    }

    /** shops.yml から全ショップを読み込む（壊れた1件があっても他は読む） */
    public static synchronized void loadAll() {
        YamlConfiguration config = jp.matatabi.torismpshop.util.SafeYaml.load(shopsFile);
        blocked = config == null;
        if (blocked) {
            plugin.getLogger().severe("shops.yml を直すまで保存を止めるよ。直したら /torishop reload してね");
            return;
        }
        shops.clear();
        unreadable.clear();
        boolean legacy = false;
        List<Map<?, ?>> list = config.getMapList("shops");

        for (Map<?, ?> map : list) {
            try {
                YamlConfiguration temp = new YamlConfiguration();
                for (Map.Entry<?, ?> entry : map.entrySet()) {
                    temp.set(entry.getKey().toString(), entry.getValue());
                }
                shops.add(ShopData.fromSection(temp));
                for (String side : new String[]{"pay", "receive"}) {
                    for (Object o : temp.getList(side, List.of())) {
                        if (o instanceof Map<?, ?>) legacy = true;
                    }
                }
            } catch (Exception e) {
                unreadable.add(map);
                plugin.getLogger().warning("読めない取引があるよ（ファイルには残すよ）: " + e.getMessage());
            }
        }
        if (legacy || !unreadable.isEmpty()) jp.matatabi.torismpshop.util.SafeYaml.copyAside(shopsFile, "old");
        loadTrash();
        plugin.getLogger().info(shops.size() + " 件のショップを読み込んだよ🌅");
    }

    /** リロード（loadAll と同じ処理） */
    public static void reload() {
        loadAll();
    }

    public static List<ShopData> getAll() {
        return new ArrayList<>(shops);
    }

    public static int size() {
        return shops.size();
    }

    /**
     * ID または ID の先頭部分（8文字以上）で検索する。
     * 前方一致は1件に絞れたときだけ返す（NPCのコマンドに短いIDを書けるように）。
     */
    public static ShopData findByIdOrPrefix(String idOrPrefix) {
        if (idOrPrefix == null) return null;
        ShopData exact = getById(idOrPrefix);
        if (exact != null) return exact;
        if (idOrPrefix.length() < 8) return null;
        String lower = idOrPrefix.toLowerCase();
        ShopData found = null;
        for (ShopData shop : shops) {
            if (shop.getId().toLowerCase().startsWith(lower)) {
                if (found != null) return null;   // 複数ヒット → あいまいなので無効
                found = shop;
            }
        }
        return found;
    }

    public static ShopData getById(String id) {
        for (ShopData shop : shops) {
            if (shop.getId().equals(id)) return shop;
        }
        return null;
    }
}
