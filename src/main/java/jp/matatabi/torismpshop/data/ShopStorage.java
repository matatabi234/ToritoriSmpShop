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
        boolean removed = shops.removeIf(s -> s.getId().equals(id));
        if (!removed) {
            plugin.getLogger().warning("削除対象が見つからない: " + id);
            return;
        }
        BindStore.removeShop(id);
        UsageTracker.reset(id);
        writeAsync("商品を削除 (id=" + id + ")");
    }

    /** 現在のメモリ内容をファイルへ書く（YAML化はここ=メインスレッド、書き込みだけ別スレッド） */
    private static void writeAsync(String reason) {
        final String yaml;
        try {
            YamlConfiguration config = new YamlConfiguration();
            List<Map<String, Object>> list = new ArrayList<>();
            for (ShopData s : shops) list.add(s.toMap());
            config.set("shops", list);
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
        shops.clear();

        YamlConfiguration config = YamlConfiguration.loadConfiguration(shopsFile);
        List<Map<?, ?>> list = config.getMapList("shops");

        for (Map<?, ?> map : list) {
            try {
                YamlConfiguration temp = new YamlConfiguration();
                for (Map.Entry<?, ?> entry : map.entrySet()) {
                    temp.set(entry.getKey().toString(), entry.getValue());
                }
                shops.add(ShopData.fromSection(temp));
            } catch (Exception e) {
                plugin.getLogger().warning("ショップの読み込みに失敗（スキップ）: " + e.getMessage());
            }
        }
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
