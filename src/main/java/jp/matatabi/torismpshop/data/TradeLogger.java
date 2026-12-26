package jp.matatabi.torismpshop.data;

import jp.matatabi.torismpshop.util.AsyncWriter;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/** 🧾 取引ログ（plugins/ToriSmpShop/trades.log に1取引1行で追記） */
public final class TradeLogger {
    private static File file;
    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private TradeLogger() {}

    public static void init(Plugin plugin) {
        file = new File(plugin.getDataFolder(), "trades.log");
    }

    public static void log(Player player, ShopData shop) {
        if (file == null) return;
        String line = FMT.format(LocalDateTime.now())
                + " | " + player.getName() + " (" + player.getUniqueId() + ")"
                + " | shop=" + shop.getId() + " owner=" + shop.getOwnerName()
                + " | pay: " + describe(shop.getPayItems())
                + " | receive: " + describe(shop.getReceiveItems());
        AsyncWriter.append(file, line);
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
