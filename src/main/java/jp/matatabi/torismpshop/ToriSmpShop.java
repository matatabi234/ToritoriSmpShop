package jp.matatabi.torismpshop;

import jp.matatabi.torismpshop.data.*;
import jp.matatabi.torismpshop.gui.*;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import jp.matatabi.torismpshop.command.AdminShopCommand;
import jp.matatabi.torismpshop.command.AdminShopShortcutCommand;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandMap;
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
        ShopStorage.initialize(this);
        PlayerSettingsManager.init(this);
        ShopStorage.loadAll();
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

        // 🧭 コマンド登録（plugin.yml 方式なので onEnable で行う → PlugMan で再読み込み可能）
        registerCommands();

        getLogger().info("ToriSmpShop が起動したよ！");

        Bukkit.getOnlinePlayers().forEach(p -> p.getScheduler().run(this, t -> p.updateCommands(), null));
    }

    @SuppressWarnings("UnstableApiUsage")
    private void registerCommands() {
        getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS, event -> {
            var adminShopNode = AdminShopCommand.build();
            event.registrar().register(adminShopNode, "取引ショップの管理コマンド", java.util.List.of("tshop"));
            AdminShopShortcutCommand.buildAllShortcuts(adminShopNode).forEach(shortcut ->
                    event.registrar().register(shortcut.node(), shortcut.description(), shortcut.aliases()));
        });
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
        try {
            CommandMap commandMap = Bukkit.getCommandMap();

            // 登録したメインコマンド、エイリアス、ショートカットコマンドをすべて指定
            String[] myCommands = {
                    "torishop", "tshop",   // メインコマンドと大元の登録時エイリアス
                    "tgui", "tbind", "tunbind",  // 各種ショートカットコマンド
                    "tsettings", "toffline",
                    "treload"
            };

            for (String cmdLabel : myCommands) {
                org.bukkit.command.Command command = commandMap.getCommand(cmdLabel);
                if (command != null) {
                    // コマンドマップから完全に登録解除する
                    command.unregister(commandMap);
                }
            }
            getLogger().info("ToriSmpShop のコマンドを正常に登録解除したよ！");
        } catch (Exception e) {
            getLogger().warning("コマンドの登録解除中にエラーが発生したよ（リロード時）");
            e.printStackTrace();
        }
        // 溜まっている shops.yml の書き込みを終わらせる
        ShopStorage.shutdown();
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