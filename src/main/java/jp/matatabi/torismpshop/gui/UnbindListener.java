package jp.matatabi.torismpshop.gui;

import com.destroystokyo.paper.event.block.BlockDestroyEvent;
import jp.matatabi.torismpshop.data.BindStore;
import org.bukkit.block.Block;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.EntityRemoveEvent;

import java.util.List;

/** 💥 紐付け先が壊れた・倒されたら紐付けを解除する */
public class UnbindListener implements Listener {

    private static void unbind(Block b) {
        BindStore.unbindBlock(b);
    }

    private static void unbindAll(List<Block> blocks) {
        for (Block b : blocks) unbind(b);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) { unbind(e.getBlock()); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDestroy(BlockDestroyEvent e) { unbind(e.getBlock()); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBurn(BlockBurnEvent e) { unbind(e.getBlock()); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onFlow(BlockFromToEvent e) {
        if (e.getToBlock().getType().name().endsWith("_PRESSURE_PLATE")) unbind(e.getToBlock());
    }

    /** 知らないうちに消えた場所に別のブロックを置いたとき（WorldEdit などの後） */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) { unbind(e.getBlock()); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent e) { unbindAll(e.blockList()); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent e) { unbindAll(e.blockList()); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onExtend(BlockPistonExtendEvent e) { unbindAll(e.getBlocks()); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onRetract(BlockPistonRetractEvent e) { unbindAll(e.getBlocks()); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEntityChange(EntityChangeBlockEvent e) {
        if (e.getTo().isAir()) unbind(e.getBlock());
    }

    /** NPC: 倒された場合だけ解除（チャンクのアンロードなどでは解除しない） */
    @EventHandler
    public void onEntityRemove(EntityRemoveEvent e) {
        EntityRemoveEvent.Cause cause = e.getCause();
        if (cause == EntityRemoveEvent.Cause.DEATH || cause == EntityRemoveEvent.Cause.EXPLODE) {
            BindStore.unbindEntity(e.getEntity().getUniqueId());
        }
    }
}
