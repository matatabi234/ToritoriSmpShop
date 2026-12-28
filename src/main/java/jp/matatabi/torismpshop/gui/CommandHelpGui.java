package jp.matatabi.torismpshop.gui;

import jp.matatabi.torismpshop.data.CommandRewards;
import jp.matatabi.torismpshop.data.ShopData;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;

import java.util.List;

/** ❓ コマンド特典で使える置き換え文字の説明 */
final class CommandHelpGui {
    private CommandHelpGui() {}

    static void open(Player player, ShopData shop) {
        String id = shop.getId();
        List<CommandRewards.Placeholder> list = CommandRewards.PLACEHOLDERS;
        Inventory inv = GuiHolder.create(36, Component.text("§8❓ コマンドの使い方"), e -> {
            int slot = e.getRawSlot();
            if (slot >= 0 && slot < list.size()) {
                String example = list.get(slot).example();
                player.closeInventory();
                player.sendMessage(Component.text("例（クリックでコピー）: ", NamedTextColor.GRAY)
                        .append(Component.text(example, NamedTextColor.AQUA)
                                .clickEvent(ClickEvent.copyToClipboard(example))));
                player.sendMessage("§7設定に戻るには /torishop menu " + id);
            } else if (slot == 31) {
                ShopData now = ShopSettingsGui.manageable(player, id);
                if (now != null) ShopSettingsGui.open(player, now, 5);
            }
        });
        for (int i = 0; i < list.size(); i++) {
            CommandRewards.Placeholder p = list.get(i);
            inv.setItem(i, Icons.of(Material.OAK_SIGN, "§b" + p.token(),
                    "§f" + p.description(),
                    "§7あなたの場合: §e" + CommandRewards.fill(p.token(), player, shop, 5),
                    "§7例: §f" + p.example(),
                    "§e▶ クリックで例をチャットに出す"));
        }
        inv.setItem(27, Icons.of(Material.BOOK, "§e基本のルール",
                "§7・先頭の / は付けずに入力",
                "§7・コンソールから実行されるよ",
                "§7・座標の指定はオーバーワールド扱いになるよ",
                "§7・まとめて取引は、回数分くり返し実行",
                "§7・{times} {paid} {received} を含むと1回だけ実行"));
        inv.setItem(31, Icons.of(Material.OAK_DOOR, "§e⬅ コマンド設定へ戻る"));
        player.openInventory(inv);
    }
}
