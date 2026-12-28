package jp.matatabi.torismpshop.data;

import jp.matatabi.torismpshop.util.AsyncWriter;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.zip.GZIPOutputStream;

/**
 * 🧾 取引ログ。サーバーの logs と同じ形式:
 *   logs/latest.log（今日分） → logs/yyyy-MM-dd-N.log.gz（過去分）
 * ファイル操作はすべて AsyncWriter の1本スレッドで順番に行う。
 */
public final class TradeLogger {
    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private static File dir;
    private static volatile boolean enabled = true;
    private static volatile int keepDays = 30;
    private static volatile long maxBytes = 10L * 1024 * 1024;

    private TradeLogger() {}

    /** 起動時: 設定を読み、前回の latest.log を圧縮する */
    public static void init(Plugin plugin) {
        dir = new File(plugin.getDataFolder(), "logs");
        configure(plugin);
        File legacy = new File(plugin.getDataFolder(), "trades.log");   // 旧形式も圧縮して取り込む
        AsyncWriter.submit(() -> {
            rotate(legacy);
            rotate(new File(dir, "latest.log"));
            purgeOld();
        });
    }

    /** config.yml の読み直し（/torishop reload からも呼ぶ） */
    public static void configure(Plugin plugin) {
        jp.matatabi.torismpshop.util.ConfigUpdater.update(plugin, "config.yml");
        plugin.reloadConfig();
        enabled = plugin.getConfig().getBoolean("trade-log.enabled", true);
        keepDays = Math.max(0, plugin.getConfig().getInt("trade-log.keep-days", 30));
        maxBytes = Math.max(0, plugin.getConfig().getLong("trade-log.max-size-mb", 10)) * 1024 * 1024;
    }

    public static void log(Player player, ShopData shop, int times, int discount,
                           java.math.BigDecimal paid, java.math.BigDecimal received) {
        History.record(player.getUniqueId().toString(), player.getName(), shop.getId(), shop.label(), times,
                describe(shop.getPayItems()), describe(shop.getReceiveItems()),
                paid.doubleValue(), received.doubleValue());
        notifyDiscord(player, shop, times, paid, received);
        if (!enabled || dir == null) return;
        String line = FMT.format(LocalDateTime.now())
                + " | " + player.getName() + " (" + player.getUniqueId() + ")"
                + " | shop=" + shop.getId() + " owner=" + shop.getOwnerName()
                + (times > 1 ? " times=" + times : "")
                + (discount > 0 ? " discount=" + discount + "%" : "")
                + (shop.getRules().commands.isEmpty() ? "" : " commands=" + shop.getRules().commands)
                + " | pay: " + describe(shop.getPayItems())
                + " | receive: " + describe(shop.getReceiveItems());
        AsyncWriter.submit(() -> append(line));
    }

    private static void notifyDiscord(Player player, ShopData shop, int times,
                                      java.math.BigDecimal paid, java.math.BigDecimal received) {
        if (!Discord.ready()) return;
        var config = jp.matatabi.torismpshop.ToriSmpShop.getInstance().getConfig();
        double threshold = config.getDouble("discord.large-trade-threshold", 100000);
        boolean large = threshold > 0 && Math.max(paid.doubleValue(), received.doubleValue()) >= threshold;
        String text = player.getName() + " が「" + shop.label() + "」を " + times + " 回取引"
                + (paid.signum() > 0 ? " / 支払い " + paid.toPlainString() : "")
                + (received.signum() > 0 ? " / 受け取り " + received.toPlainString() : "");
        if (config.getBoolean("discord.events.trade", false)) Discord.queue("🛒 " + text);
        else if (large) Discord.send("large-trade", "💰 高額取引: " + text);
    }

    private static void append(String line) {
        try {
            Files.createDirectories(dir.toPath());
            File latest = new File(dir, "latest.log");
            if (latest.exists() && (!dateOf(latest).equals(LocalDate.now())
                    || (maxBytes > 0 && latest.length() >= maxBytes))) {
                rotate(latest);
                purgeOld();
            }
            Files.writeString(latest.toPath(), line + System.lineSeparator(), StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    private static LocalDate dateOf(File f) {
        return Instant.ofEpochMilli(f.lastModified()).atZone(ZoneId.systemDefault()).toLocalDate();
    }

    /** ファイルを logs/日付-連番.log.gz に圧縮して、元を消す */
    private static void rotate(File src) {
        if (!src.isFile() || src.length() == 0) return;
        try {
            Files.createDirectories(dir.toPath());
            LocalDate date = dateOf(src);
            int n = 1;
            File out;
            do {
                out = new File(dir, date + "-" + n++ + ".log.gz");
            } while (out.exists());
            try (OutputStream os = new GZIPOutputStream(Files.newOutputStream(out.toPath()))) {
                Files.copy(src.toPath(), os);
            }
            Files.delete(src.toPath());
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    /** 保存期間を過ぎた圧縮ログを削除する */
    private static void purgeOld() {
        if (keepDays <= 0 || jp.matatabi.torismpshop.util.ConfigUpdater.isConfigBroken()) return;
        File[] files = dir.listFiles((d, name) -> name.endsWith(".log.gz"));
        if (files == null) return;
        LocalDate limit = LocalDate.now().minusDays(keepDays);
        for (File f : files) {
            if (f.getName().length() < 10) continue;
            try {
                if (LocalDate.parse(f.getName().substring(0, 10)).isBefore(limit)) Files.delete(f.toPath());
            } catch (DateTimeParseException ignored) {
            } catch (IOException e) {
                e.printStackTrace();
            }
        }
    }

    private static String describe(List<TradeItem> items) {
        StringBuilder sb = new StringBuilder();
        for (TradeItem t : items) {
            if (sb.length() > 0) sb.append(", ");
            if (t.isMoney()) sb.append('$').append(t.getMoney().toPlainString());
            else sb.append(t.getItemStack().getType().name()).append(" x").append(t.getAmount());
        }
        return sb.length() == 0 ? "-" : sb.toString();
    }
}
