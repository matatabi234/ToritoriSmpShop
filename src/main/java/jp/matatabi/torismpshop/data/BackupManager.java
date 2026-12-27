package jp.matatabi.torismpshop.data;

import jp.matatabi.torismpshop.util.AsyncWriter;
import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** 💾 データの自動バックアップ（backups/日時.zip）。タイミングは config.yml の backup で指定 */
public final class BackupManager {
    private static final String[] FILES = {"shops.yml", "trash.yml", "binds.yml", "usage.yml",
            "player_settings.yml", "state.yml", "config.yml", "messages.yml"};
    private static final DateTimeFormatter NAME = DateTimeFormatter.ofPattern("yyyy-MM-dd_HHmmss");
    private static final DateTimeFormatter HM = DateTimeFormatter.ofPattern("HH:mm");

    private static volatile boolean enabled;
    private static volatile int intervalHours;
    private static volatile List<String> dailyTimes = List.of();
    private static volatile int keep;

    private static long lastInterval = System.currentTimeMillis();
    private static String lastDaily = "";

    private BackupManager() {}

    public static void init(Plugin plugin) {
        configure(plugin);
        lastInterval = System.currentTimeMillis();
        if (enabled && plugin.getConfig().getBoolean("backup.on-startup", true)) backup(plugin);
        // 30秒ごとに時刻を確認する（Folia対応のため非同期スケジューラを使う）
        Bukkit.getAsyncScheduler().runAtFixedRate(plugin, t -> tick(plugin), 30, 30, TimeUnit.SECONDS);
    }

    public static void configure(Plugin plugin) {
        enabled = plugin.getConfig().getBoolean("backup.enabled", true);
        intervalHours = Math.max(0, plugin.getConfig().getInt("backup.every-hours", 0));
        dailyTimes = plugin.getConfig().getStringList("backup.daily-at");
        keep = Math.max(0, plugin.getConfig().getInt("backup.keep", 14));
    }

    private static synchronized void tick(Plugin plugin) {
        if (!enabled) return;
        boolean run = false;
        long now = System.currentTimeMillis();
        if (intervalHours > 0 && now - lastInterval >= intervalHours * 3_600_000L) {
            lastInterval = now;
            run = true;
        }
        LocalDateTime time = LocalDateTime.now();
        String hm = HM.format(time);
        String stamp = time.toLocalDate() + " " + hm;
        if (dailyTimes.contains(hm) && !stamp.equals(lastDaily)) {
            lastDaily = stamp;
            run = true;
        }
        if (run) backup(plugin);
    }

    /** 今すぐバックアップする（書き込みスレッドで実行） */
    public static void backup(Plugin plugin) {
        File data = plugin.getDataFolder();
        AsyncWriter.submit(() -> {
            try {
                File dir = new File(data, "backups");
                Files.createDirectories(dir.toPath());
                String base = NAME.format(LocalDateTime.now());
                File out = new File(dir, base + ".zip");
                for (int n = 2; out.exists(); n++) out = new File(dir, base + "-" + n + ".zip");
                try (OutputStream os = Files.newOutputStream(out.toPath()); ZipOutputStream zip = new ZipOutputStream(os)) {
                    for (String name : FILES) {
                        File f = new File(data, name);
                        if (!f.isFile()) continue;
                        zip.putNextEntry(new ZipEntry(name));
                        Files.copy(f.toPath(), zip);
                        zip.closeEntry();
                    }
                }
                prune(dir);
                plugin.getLogger().info("バックアップを作成したよ: " + out.getName());
            } catch (IOException e) {
                plugin.getLogger().warning("バックアップに失敗: " + e.getMessage());
            }
        });
    }

    private static void prune(File dir) throws IOException {
        // 壊れている間のバックアップで、正常な古いバックアップが押し出されないようにする
        if (keep <= 0 || jp.matatabi.torismpshop.util.ConfigUpdater.isConfigBroken() || ShopStorage.isBlocked()) return;
        File[] files = dir.listFiles((d, n) -> n.matches("\\d{4}-\\d{2}-\\d{2}_.*\\.zip"));
        if (files == null || files.length <= keep) return;
        Arrays.sort(files, java.util.Comparator.comparingLong(File::lastModified));
        for (int i = 0; i < files.length - keep; i++) Files.delete(files[i].toPath());
    }
}
