package jp.matatabi.torismpshop.data;

import jp.matatabi.torismpshop.util.AsyncWriter;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;

import java.io.File;

/** 🚨 緊急停止（全取引を一括停止）。再起動しても state.yml に残る */
public final class Lockdown {
    private static File file;
    private static volatile boolean active;
    private static volatile String reason = "";

    private Lockdown() {}

    public static void init(Plugin plugin) {
        file = new File(plugin.getDataFolder(), "state.yml");
        YamlConfiguration cfg = jp.matatabi.torismpshop.util.SafeYaml.load(file);
        if (cfg == null) {   // 状態が分からないときは安全側（停止）にする
            active = true;
            reason = "state.yml が読めません";
            return;
        }
        active = cfg.getBoolean("lockdown.active", false);
        reason = cfg.getString("lockdown.reason", "");
    }

    public static boolean isActive() { return active; }
    public static String reason() { return reason.isEmpty() ? "メンテナンス中" : reason; }

    public static synchronized void set(boolean on, String why) {
        active = on;
        reason = why == null ? "" : why;
        YamlConfiguration cfg = new YamlConfiguration();
        cfg.set("lockdown.active", active);
        cfg.set("lockdown.reason", reason);
        AsyncWriter.writeAtomic(file, cfg.saveToString());
        Discord.send("lockdown", on ? "🚨 緊急停止ON: " + reason() : "✅ 緊急停止を解除");
    }
}
