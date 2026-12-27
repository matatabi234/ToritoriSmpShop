package jp.matatabi.torismpshop.gui;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import jp.matatabi.torismpshop.ToriSmpShop;
import jp.matatabi.torismpshop.data.BindStore;
import jp.matatabi.torismpshop.data.ShopData;
import jp.matatabi.torismpshop.data.ShopStorage;
import net.kyori.adventure.text.Component;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** ✨ 紐付け済みのNPC・ブロックを、実行した本人にだけパーティクルで表示する */
public final class BindViewer {
    private static final double RANGE = 32;
    private static final Map<UUID, ScheduledTask> viewing = new ConcurrentHashMap<>();

    private BindViewer() {}

    /** 表示のON/OFFを切り替える。ONになったら true */
    public static boolean toggle(Player player) {
        if (viewing.containsKey(player.getUniqueId())) {
            stop(player);
            return false;
        }
        ScheduledTask task = player.getScheduler().runAtFixedRate(ToriSmpShop.getInstance(),
                t -> show(player), () -> viewing.remove(player.getUniqueId()), 1L, 10L);
        if (task != null) viewing.put(player.getUniqueId(), task);
        return task != null;
    }

    public static void stop(Player player) {
        ScheduledTask task = viewing.remove(player.getUniqueId());
        if (task != null) task.cancel();
    }

    private static void show(Player player) {
        // ブロック: 8つの角と真上に光の柱
        String world = player.getWorld().getName();
        for (String key : BindStore.blockKeys()) {
            String[] k = key.split("\\|");
            if (k.length != 4 || !k[0].equals(world)) continue;
            int x = Integer.parseInt(k[1]), y = Integer.parseInt(k[2]), z = Integer.parseInt(k[3]);
            double dx = x - player.getLocation().getX(), dz = z - player.getLocation().getZ();
            if (dx * dx + dz * dz > RANGE * RANGE) continue;
            for (int i = 0; i < 8; i++) {
                point(player, x + (i & 1), y + ((i >> 1) & 1), z + ((i >> 2) & 1));
            }
            for (double h = 1.2; h <= 2.4; h += 0.3) point(player, x + 0.5, y + h, z + 0.5);
        }
        // NPC: 頭上に光の柱
        for (Entity e : player.getNearbyEntities(RANGE, RANGE, RANGE)) {
            if (BindStore.entityShop(e.getUniqueId()) == null) continue;
            var loc = e.getLocation();
            for (double h = 0.3; h <= 1.5; h += 0.3) point(player, loc.getX(), loc.getY() + e.getHeight() + h, loc.getZ());
        }
        // 見ているものの紐付け先をアクションバーに表示
        String shopId = null;
        Entity target = player.getTargetEntity(8);
        if (target != null) shopId = BindStore.entityShop(target.getUniqueId());
        if (shopId == null) {
            Block block = player.getTargetBlockExact(8);
            if (block != null) shopId = BindStore.blockShop(block);
        }
        if (shopId != null) {
            ShopData shop = ShopStorage.getById(shopId);
            player.sendActionBar(Component.text("§b紐付け: §f取引 #" + shopId.substring(0, Math.min(8, shopId.length()))
                    + (shop == null ? "" : " §7(" + shop.getOwnerName() + ")")));
        }
    }

    private static void point(Player player, double x, double y, double z) {
        player.spawnParticle(Particle.END_ROD, x, y, z, 1, 0, 0, 0, 0);
    }
}
