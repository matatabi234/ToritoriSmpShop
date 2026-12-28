package jp.matatabi.torismpshop.data;

import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;

/** 💬 messages.yml のメッセージ（項目ごとに表示ON/OFF・色を変更できる） */
public final class Messages {
    private static volatile YamlConfiguration config = new YamlConfiguration();

    private Messages() {}

    public static void load(Plugin plugin) {
        File file = new File(plugin.getDataFolder(), "messages.yml");
        jp.matatabi.torismpshop.util.ConfigUpdater.update(plugin, "messages.yml");
        YamlConfiguration loaded = YamlConfiguration.loadConfiguration(file);
        // 書き忘れた項目は、jar 内の初期値を使う
        try (InputStream in = plugin.getResource("messages.yml")) {
            if (in != null) {
                try (Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                    loaded.setDefaults(YamlConfiguration.loadConfiguration(reader));
                }
            }
        } catch (IOException e) {
            e.printStackTrace();
        }
        config = loaded;
    }

    /** @param pairs "{money}", "1,000" のように、置き換える文字と値を交互に渡す */
    public static void send(Player player, String key, String... pairs) {
        if (!config.getBoolean(key + ".enabled", true)) return;
        String text = config.getString(key + ".text");
        if (text == null || text.isEmpty()) return;
        text = text.replace('§', '&');
        for (int i = 0; i + 1 < pairs.length; i += 2) text = text.replace(pairs[i], pairs[i + 1].replace('§', '&'));
        player.sendMessage(LegacyComponentSerializer.legacyAmpersand().deserialize(text));
    }

    /** GUIの説明文に使う色付きの文（enabled に関係なく返す。文がなければ null） */
    public static net.kyori.adventure.text.Component component(String key, String... pairs) {
        String text = config.getString(key + ".text");
        if (text == null || text.isEmpty()) return null;
        text = text.replace('§', '&');
        for (int i = 0; i + 1 < pairs.length; i += 2) text = text.replace(pairs[i], pairs[i + 1].replace('§', '&'));
        return LegacyComponentSerializer.legacyAmpersand().deserialize(text);
    }

    public static void playSound(Player player, String key) {
        if (!config.getBoolean(key + ".enabled", true)) return;
        String name = config.getString(key + ".name", "");
        if (name.isEmpty()) return;
        player.playSound(player.getLocation(), name,
                (float) config.getDouble(key + ".volume", 1.0), (float) config.getDouble(key + ".pitch", 1.0));
    }
}
