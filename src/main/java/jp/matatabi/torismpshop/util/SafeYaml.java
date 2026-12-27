package jp.matatabi.torismpshop.util;

import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/** 🛟 読めないファイルを空として扱って上書きしないための読み込み */
public final class SafeYaml {
    private SafeYaml() {}

    /** 読めれば内容、壊れていれば控え(.broken-日時)を作って null */
    public static YamlConfiguration load(File file) {
        YamlConfiguration cfg = new YamlConfiguration();
        if (!file.exists()) return cfg;
        try {
            cfg.load(file);
            return cfg;
        } catch (Exception e) {
            Bukkit.getLogger().severe("[ToriSmpShop] " + file.getName() + " が読めないよ: " + e.getMessage());
            copyAside(file, "broken");
            return null;
        }
    }

    /** 元ファイルの控えを「名前.タグ-日時」で残す */
    public static void copyAside(File file, String tag) {
        String stamp = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").format(LocalDateTime.now());
        File copy = new File(file.getParentFile(), file.getName() + "." + tag + "-" + stamp);
        if (copy.exists()) return;
        try {
            Files.copy(file.toPath(), copy.toPath());
            Bukkit.getLogger().warning("[ToriSmpShop] 控えを保存したよ: " + copy.getName());
        } catch (IOException e) {
            Bukkit.getLogger().severe("[ToriSmpShop] 控えの保存に失敗: " + e.getMessage());
        }
    }
}
