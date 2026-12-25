package jp.matatabi.torismpshop.economy;

import net.milkbowl.vault.economy.Economy;
import net.milkbowl.vault.economy.EconomyResponse;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.RegisteredServiceProvider;

import java.math.BigDecimal;

/**
 * 💰 Vault（Legacy API）経由でお金を扱う窓口。
 * Economy 型はこのクラスの中だけで使う（Vault が無くても他のクラスが壊れないように）。
 * 経済プラグインは起動順で後から登録されることがあるので、毎回その場で取得する。
 */
public final class VaultBridge {

    private VaultBridge() {}

    private static Economy get() {
        try {
            if (Bukkit.getPluginManager().getPlugin("Vault") == null) return null;
            RegisteredServiceProvider<Economy> rsp =
                    Bukkit.getServicesManager().getRegistration(Economy.class);
            return rsp == null ? null : rsp.getProvider();
        } catch (Throwable t) {
            return null;
        }
    }

    /** 経済プラグインが使えるか */
    public static boolean isAvailable() {
        try {
            return get() != null;
        } catch (Throwable t) {
            return false;
        }
    }

    /** 指定額を持っているか */
    public static boolean has(OfflinePlayer player, BigDecimal amount) {
        try {
            Economy eco = get();
            return eco != null && eco.has(player, amount.doubleValue());
        } catch (Throwable t) {
            return false;
        }
    }

    /** 引き出し。成功なら true */
    public static boolean withdraw(OfflinePlayer player, BigDecimal amount) {
        try {
            Economy eco = get();
            if (eco == null) return false;
            EconomyResponse r = eco.withdrawPlayer(player, amount.doubleValue());
            return r != null && r.transactionSuccess();
        } catch (Throwable t) {
            return false;
        }
    }

    /** 入金。成功なら true */
    public static boolean deposit(OfflinePlayer player, BigDecimal amount) {
        try {
            Economy eco = get();
            if (eco == null) return false;
            EconomyResponse r = eco.depositPlayer(player, amount.doubleValue());
            return r != null && r.transactionSuccess();
        } catch (Throwable t) {
            return false;
        }
    }
}
