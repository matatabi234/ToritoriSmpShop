package jp.matatabi.torismpshop.command;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.CommandSender;

/** 📖 ページ分けしたヘルプ。コマンドをクリックするとチャット欄に入力される */
final class HelpPages {
    private record Line(String command, String description, String shortcut) {}
    private record Page(String title, Line[] lines) {}

    private static final Page[] PAGES = {
            new Page("基本", new Line[]{
                    new Line("/torishop gui", "管理画面を開く", "/tgui"),
                    new Line("/torishop settings <setself|setshowall> <MCID> <true|false>", "プレイヤー設定", "/tsettings , /tset"),
                    new Line("/torishop offline settings <setself|setshowall> <MCID> <true|false>", "オフラインの人の設定", "/toffline , /toff"),
                    new Line("/torishop reload", "設定を再読み込み", "/treload , /trl"),
                    new Line("/torishop trash", "削除した取引を復元", null),
                    new Line("/torishop backup", "今すぐバックアップ", null),
                    new Line("/torishop lockdown <on|off> [理由]", "緊急停止（専用権限）", null),
                    new Line("/torishop log [プレイヤー]", "取引ログを見る", null),
                    new Line("/torishop stats", "統計を見る", null),
                    new Line("/torishop discordtest", "Discord通知のテスト", null),
                    new Line("/torishop showdebugs", "デバッグ表示 ON/OFF（自分だけ）", null),
            }),
            new Page("紐づけ・取引の入口", new Line[]{
                    new Line("/torishop bind [ID 表示名]", "看板に紐づけ", "/tbind"),
                    new Line("/torishop bind name <名前>", "看板の表示名を変更", "/tbind name"),
                    new Line("/torishop unbind", "看板の紐づけを解除", "/tunbind"),
                    new Line("/torishop bindnpc [ID]", "NPCに紐づけ", null),
                    new Line("/torishop bindblock [ID]", "ブロック・感圧板に紐づけ", null),
                    new Line("/torishop unbindnpc", "NPCの紐づけを解除", null),
                    new Line("/torishop unbindblock", "ブロックの紐づけを解除", null),
                    new Line("/torishop showbinds", "紐づけ先を表示 ON/OFF（自分だけ）", null),
                    new Line("/topen <ID> <プレイヤー>", "取引画面を開く（NPCコマンド用）", null),
            }),
            new Page("取引の設定（[ID]は省略すると画面で選べる）", new Line[]{
                    new Line("/torishop enable [ID]", "取引を有効にする", null),
                    new Line("/torishop disable [ID]", "取引を無効にする", null),
                    new Line("/torishop menu [ID]", "取引の設定画面", null),
                    new Line("/torishop limit [ID] [回数] [秒]", "回数制限・クールダウン", null),
                    new Line("/torishop resetusage [ID] [プレイヤー]", "利用回数をリセット", null),
            }),
    };

    private HelpPages() {}

    static int count() {
        return PAGES.length;
    }

    static void show(CommandSender s, int number) {
        int page = Math.max(1, Math.min(number, PAGES.length));
        Page p = PAGES[page - 1];
        s.sendMessage(Component.text("=== ToriSmpShop ヘルプ " + page + "/" + PAGES.length + "：" + p.title() + " ===",
                NamedTextColor.GOLD));
        s.sendMessage(Component.text("/torishop は /tshop でもOK。コマンドをクリックすると入力欄に入るよ", NamedTextColor.DARK_GRAY));
        for (Line l : p.lines()) {
            Component hover = Component.text(l.description() + "\nクリックで入力欄に表示", NamedTextColor.YELLOW);
            Component row = Component.text(l.command(), NamedTextColor.AQUA)
                    .clickEvent(ClickEvent.suggestCommand(l.command()))
                    .hoverEvent(HoverEvent.showText(hover))
                    .append(Component.text(" - " + l.description(), NamedTextColor.GRAY));
            if (l.shortcut() != null) {
                String first = l.shortcut().split(" ,")[0];
                row = row.append(Component.text(" (短縮: " + l.shortcut() + ")", NamedTextColor.GREEN)
                        .clickEvent(ClickEvent.suggestCommand(first))
                        .hoverEvent(HoverEvent.showText(Component.text("クリックで " + first + " を入力欄に表示"))));
            }
            s.sendMessage(row);
        }
        s.sendMessage(nav("◀ 前へ", page - 1, page > 1)
                .append(Component.text("   " + page + " / " + PAGES.length + "   ", NamedTextColor.WHITE))
                .append(nav("次へ ▶", page + 1, page < PAGES.length)));
    }

    private static Component nav(String label, int target, boolean active) {
        if (!active) return Component.text(label, NamedTextColor.DARK_GRAY);
        return Component.text(label, NamedTextColor.YELLOW)
                .clickEvent(ClickEvent.runCommand("/torishop help " + target))
                .hoverEvent(HoverEvent.showText(Component.text("/torishop help " + target)));
    }
}
