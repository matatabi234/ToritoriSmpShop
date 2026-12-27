package jp.matatabi.torismpshop.util;

import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * 🔄 古い config.yml / messages.yml に、新しい版で増えた項目を書き足す。
 * 書いてある値とコメントはそのまま。書き換える前に控え(.bak-日時)を残す。
 */
public final class ConfigUpdater {
    private static volatile boolean configBroken;

    private ConfigUpdater() {}

    /** config.yml が壊れている間は、古いログなどの自動削除をしない */
    public static boolean isConfigBroken() {
        return configBroken;
    }

    public static void update(Plugin plugin, String name) {
        File file = new File(plugin.getDataFolder(), name);
        if (!file.exists()) {
            plugin.saveResource(name, false);
            if (name.equals("config.yml")) configBroken = false;
            return;
        }
        YamlConfiguration user = SafeYaml.load(file);
        if (name.equals("config.yml")) configBroken = user == null;
        if (user == null) return;   // 壊れたファイルは書き換えない

        YamlConfiguration latest = new YamlConfiguration();
        try (InputStream in = plugin.getResource(name)) {
            if (in == null) return;
            try (Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                latest.load(reader);
            }
        } catch (Exception e) {
            e.printStackTrace();
            return;
        }

        List<String> added = new ArrayList<>();
        for (String key : latest.getKeys(true)) {
            if (user.contains(key, true)) continue;
            int dot = key.lastIndexOf('.');
            if (dot >= 0 && !user.isConfigurationSection(key.substring(0, dot))) continue;
            if (latest.isConfigurationSection(key)) {
                user.createSection(key);
            } else {
                user.set(key, latest.get(key));
                added.add(key);
            }
            user.setComments(key, latest.getComments(key));
            user.setInlineComments(key, latest.getInlineComments(key));
        }
        if (added.isEmpty()) return;
        SafeYaml.copyAside(file, "bak");
        try {
            user.save(file);
            plugin.getLogger().info(name + " に新しい項目を追加したよ: " + String.join(", ", added));
        } catch (IOException e) {
            plugin.getLogger().severe(name + " の更新に失敗: " + e.getMessage());
        }
    }
}
