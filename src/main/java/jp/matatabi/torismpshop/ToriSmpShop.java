package jp.matatabi.torismpshop;

import jp.matatabi.torismpshop.data.*;
import jp.matatabi.torismpshop.gui.*;
import jp.matatabi.torismpshop.command.ShopCommands;
import jp.matatabi.torismpshop.util.AsyncWriter;
import org.bukkit.Bukkit;
import org.bukkit.configuration.serialization.ConfigurationSerialization;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

public final class ToriSmpShop extends JavaPlugin {

    private static ToriSmpShop instance;

    @Override
    public void onEnable() {
        instance = this;
        ConfigurationSerialization.registerClass(TradeItem.class);
        ConfigurationSerialization.registerClass(PlayerConfig.class);

        // 🌅 起動時に必ず呼ぶ！
        ItemSelectGui.initialize(this);
        AsyncWriter.init();
        ShopStorage.initialize(this);
        BindStore.init(this);
        UsageTracker.init(this);
        jp.matatabi.torismpshop.util.ConfigUpdater.update(this, "config.yml");
        reloadConfig();
        Messages.load(this);
        TradeLogger.init(this);
        History.init(this);
        Discord.init(this);
        Lockdown.init(this);
        ShopStorage.loadAll();
        BackupManager.init(this);
        PlayerSettingsManager.init(this);
        // 🛡️ 最初に登録：GUIでのクリック/ドラッグを全部止める + 退出時の掃除
        getServer().getPluginManager().registerEvents(new GuiGuardListener(), this);
        getServer().getPluginManager().registerEvents(new MainMenuListener(), this);
        getServer().getPluginManager().registerEvents(new ItemSelectListener(), this);
        getServer().getPluginManager().registerEvents(new NewItemListener(), this);
        getServer().getPluginManager().registerEvents(new ChatInputListener(this), this);
        getServer().getPluginManager().registerEvents(new TradeItemListListener(), this);
        getServer().getPluginManager().registerEvents(new ItemAddListener(), this);
        getServer().getPluginManager().registerEvents(new ShopListListener(), this);
        getServer().getPluginManager().registerEvents(new TradeListener(), this);
        getServer().getPluginManager().registerEvents(new SignBindListener(), this);
        getServer().getPluginManager().registerEvents(new BindGuiListener(), this);
        getServer().getPluginManager().registerEvents(new CustomItemSelectGuiListener(), this);
        getServer().getPluginManager().registerEvents(new TypeSelectListener(), this);
        getServer().getPluginManager().registerEvents(new MoneyListener(), this);
        getServer().getPluginManager().registerEvents(new EntryListener(), this);
        getServer().getPluginManager().registerEvents(new UnbindListener(), this);

        // 🧭 コマンド登録（plugin.yml 方式なので onEnable で行う → PlugMan で再読み込み可能）
        registerCommands();

        getLogger().info("ToriSmpShop が起動したよ！");

        Bukkit.getOnlinePlayers().forEach(p -> p.getScheduler().run(this, t -> p.updateCommands(), null));
    }

    private void registerCommands() {
        ShopCommands handler = new ShopCommands();
        for (String name : new String[]{"torishop", "tgui", "tbind", "tunbind", "tsettings", "toffline", "treload", "topen"}) {
            org.bukkit.command.PluginCommand c = getCommand(name);
            if (c == null) {
                getLogger().severe("plugin.yml にコマンドが無いよ: " + name);
                continue;
            }
            c.setExecutor(handler);
            c.setTabCompleter(handler);
        }
    }

    @Override
    public void onDisable() {
        // 開いている GUI を閉じる（再読み込み時に古い GUI が残らないように）
        if (Bukkit.isPrimaryThread()) {
            for (Player p : Bukkit.getOnlinePlayers()) {
                try {
                    if (GuiHolder.isGui(p.getOpenInventory().getTopInventory())) p.closeInventory();
                } catch (Throwable ignored) {
                }
            }
        }
        // 再読み込みのとき古いコマンドが残らないよう、このプラグインのコマンドを外す
        try {
            Bukkit.getCommandMap().getKnownCommands().values().removeIf(
                    c -> c instanceof org.bukkit.command.PluginCommand pc && pc.getPlugin() == this);
        } catch (Throwable t) {
            getLogger().warning("コマンドの登録解除に失敗: " + t.getMessage());
        }
        // 溜まっている shops.yml の書き込みを終わらせる
        Bukkit.getAsyncScheduler().cancelTasks(this);
        ShopStorage.shutdown();
        History.close();
        AsyncWriter.shutdown();
        // 再読み込み時に二重登録にならないよう解除
        ConfigurationSerialization.unregisterClass(TradeItem.class);
        ConfigurationSerialization.unregisterClass(PlayerConfig.class);
        getLogger().info("ToriSmpShop を停止したよ〜");
    }

    /**
     * プラグインのインスタンスを取得（他クラスから使う用）
     */
    public static ToriSmpShop getInstance() {
        return instance;
    }

}