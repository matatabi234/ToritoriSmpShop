package jp.matatabi.torismpshop.gui;

import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * チャット入力を傍受するリスナー
 * 個数入力モード中のプレイヤーの発言をキャッチする
 */
public class ChatInputListener implements Listener {

    // メインクラスの参照（GUIを開き直すのに必要）
    private final org.bukkit.plugin.Plugin plugin;
    private static final Map<UUID, Long> lastProcessedTime = new HashMap<>();
    public ChatInputListener(org.bukkit.plugin.Plugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onChat(AsyncChatEvent event) {
        Player player = event.getPlayer();

        // 🌅 ===== 検索入力モード =====
        if (NewItemSession.isWaitingSearchInput(player)) {
            // 2. 二重発火ガード (500ms以内は無視)
            long currentTime = System.currentTimeMillis();
            Long lastTime = lastProcessedTime.get(player.getUniqueId());
            if (lastTime != null && (currentTime - lastTime) < 500) {
                event.setCancelled(true); // 2回目は即座に消す
                return;
            }

            // 3. 処理開始時間を記録
            lastProcessedTime.put(player.getUniqueId(), currentTime);

            // 4. フラグを即座に折る (LunaChat にこれ以上の処理をさせない)
            NewItemSession.stopAmountInput(player);

            event.setCancelled(true);

            // 6. メッセージ取得と処理
            String message = PlainTextComponentSerializer.plainText().serialize(event.message());

            // モード解除
            NewItemSession.stopWaitingSearchInput(player);

            // ===== キャンセル =====
            if (message.equalsIgnoreCase("cancel")) {
                player.sendMessage("§c❌ 検索キャンセルしたよ");
                Bukkit.getScheduler().runTask(plugin, () -> ItemSelectGui.open(player, 0));
                return;
            }

            // ===== 空文字チェック =====
            if (message.trim().isEmpty()) {
                player.sendMessage("§c❌ 検索ワードを入力してね！");
                Bukkit.getScheduler().runTask(plugin, () -> ItemSelectGui.open(player, 0));
                return;
            }

            // ===== 検索ワード保存 =====
            NewItemSession.setSearchQuery(player, message.trim());
            player.sendMessage("§a🔍 「" + message.trim() + "」で検索するよ〜🌅");

            // アイテム選択GUIを開き直す（0ページ目から）
            Bukkit.getScheduler().runTask(plugin, () -> ItemSelectGui.open(player, 0));
            return;
        }

        // 入力待ちモードじゃなければ無視
        if (!NewItemSession.isAmountInput(player)) return;

        // チャットをキャンセル（他の人に見せない＆LunaChatの以降の処理を止める）
        event.setCancelled(true);

        // メッセージを文字列化（最速タイミングなので綺麗な生データが取れます）
        String message = PlainTextComponentSerializer.plainText().serialize(event.message());

        // モード解除
        NewItemSession.stopAmountInput(player);

        // ===== キャンセル =====
        if (message.equalsIgnoreCase("cancel")) {
            player.sendMessage("§c❌ キャンセルしたよ");
            // ItemAddGui を開き直す（メインスレッドで！）
            Bukkit.getScheduler().runTask(plugin, () -> ItemAddGui.open(player));
            return;
        }

        // ===== 数字チェック =====
        int amount;
        try {
            // 1. 前後の空白を削除
            String cleanedMessage = message.trim();

            // 2. 全角数字を半角数字に変換（全角で入力しちゃった人への優しさ）
            cleanedMessage = extractFirstNumber(cleanedMessage);

            // 3. 数字以外の見えない文字やゴミを完全に排除 (正規表現)
            cleanedMessage = cleanedMessage.replaceAll("[^0-9]", "");

            // 変換後の文字列が空っぽになってしまったらエラーにする
            if (cleanedMessage.isEmpty()) {
                throw new NumberFormatException();
            }

            amount = Integer.parseInt(cleanedMessage);
        } catch (NumberFormatException e) {
            // 💡 デバッグ用: コンソールに実際にどんな文字列が届いていたか出力する（原因特定に便利）
            Bukkit.getLogger().warning("[ToriSmpShop] 数字変換に失敗した文字列: [" + message + "]");

            player.sendMessage("§c❌ 数字を入力してね！（例: 64）");
            Bukkit.getScheduler().runTask(plugin, () -> ItemAddGui.open(player));
            return;
        }

        // ===== 範囲チェック =====
        if (amount < 1) {
            player.sendMessage("§c❌ 1個以上にしてね！");
            Bukkit.getScheduler().runTask(plugin, () -> ItemAddGui.open(player));
            return;
        }
        if (amount > 3456) {  // 54スロット × 64個 = インベントリ最大
            player.sendMessage("§c❌ 3456個までにしてね！（インベントリ超えちゃう）");
            Bukkit.getScheduler().runTask(plugin, () -> ItemAddGui.open(player));
            return;
        }

        // ===== 一時保存（tempAmount へ）=====
        NewItemSession.setTempAmount(player, amount);
        player.sendMessage("§a✅ 個数を " + amount + " 個に設定したよ！");

        // ItemAddGui を開き直す（メインスレッドで！）
        Bukkit.getScheduler().runTask(plugin, () -> ItemAddGui.open(player));
    }
    // 数字以外の文字が来たらその時点でループを強制終了するメソッド
    private String extractFirstNumber(String s) {
        StringBuilder sb = new StringBuilder();

        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);

            // 全角数字を半角に変換
            if (c >= '０' && c <= '９') {
                sb.append((char) (c - '０' + '0'));
            }
            // 半角数字ならそのまま追加
            else if (c >= '0' && c <= '9') {
                sb.append(c);
            }
            // 🔥 【重要】数字以外の文字（カッコ、全角記号など）が来たら即座に終了！
            else {
                // 文字列の先頭から見ていて、既に数字が1つでも取れているなら、
                // それ以外の文字が来た時点で解析を打ち切る
                if (sb.length() > 0) {
                    break;
                }
                // まだ数字が1つも取れていない間（例えば先頭の空白など）は無視して次へ
                continue;
            }
        }

        return sb.toString();
    }
}
