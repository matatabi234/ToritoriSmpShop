package jp.matatabi.torismpshop.gui;

import io.papermc.paper.event.player.AsyncChatEvent;
import jp.matatabi.torismpshop.data.MoneyUtil;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

import java.math.BigDecimal;

/**
 * チャット入力を傍受するリスナー（検索 / 個数 / 金額）
 *
 * 🛡️ チャットは非同期スレッドで届くので、ここでは「入力待ちか判定してキャンセル」だけ行い、
 *    実際の処理（セッション操作・GUI操作）は必ずメインスレッドで行う。
 *    モードは処理の最初に解除するので、二重に届いても2回目は何も起きない。
 */
public class ChatInputListener implements Listener {

    private final org.bukkit.plugin.Plugin plugin;

    public ChatInputListener(org.bukkit.plugin.Plugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onChat(AsyncChatEvent event) {
        Player player = event.getPlayer();
        if (!NewItemSession.isAnyChatInput(player) && !ShopListGui.isWaitingSearch(player)
                && !ChatPrompt.isWaiting(player)) return;

        event.setCancelled(true);
        String message = PlainTextComponentSerializer.plainText().serialize(event.message());
        player.getScheduler().run(plugin, t -> handle(player, message), null);   // プレイヤーのリージョンスレッドで実行（Folia対応）
    }

    // ===== ここから先はメインスレッド =====
    private void handle(Player player, String rawMessage) {
        if (!player.isOnline()) return;
        String message = rawMessage.trim();
        boolean cancel = message.equalsIgnoreCase("cancel");

        // ⌨ 汎用の入力待ち
        var prompt = ChatPrompt.take(player);
        if (prompt != null) {
            prompt.accept(message);
            return;
        }

        // 🔍 取引一覧の検索
        if (ShopListGui.isWaitingSearch(player)) {
            ShopListGui.stopSearch(player);
            if (cancel) player.sendMessage("§c❌ 検索キャンセルしたよ");
            else {
                ShopListGui.setSearch(player, message);
                player.sendMessage("§a🔍 「" + message + "」で絞り込むよ");
            }
            ShopListGui.openPage(player, 0);
            return;
        }

        // 🔍 検索
        if (NewItemSession.isWaitingSearchInput(player)) {
            NewItemSession.stopWaitingSearchInput(player);
            if (cancel) {
                player.sendMessage("§c❌ 検索キャンセルしたよ");
            } else if (message.isEmpty()) {
                player.sendMessage("§c❌ 検索ワードを入力してね！");
            } else {
                NewItemSession.setSearchQuery(player, message);
                player.sendMessage("§a🔍 「" + message + "」で検索するよ〜🌅");
            }
            ItemSelectGui.open(player, 0);
            return;
        }

        // 💰 お金
        if (NewItemSession.isMoneyInput(player)) {
            NewItemSession.stopMoneyInput(player);
            if (cancel) {
                player.sendMessage("§c❌ キャンセルしたよ");
            } else {
                try {
                    BigDecimal amount = MoneyUtil.parse(message);
                    NewItemSession.setTempMoney(player, amount);
                    player.sendMessage("§a✅ 金額を " + MoneyUtil.format(amount) + " に設定したよ！");
                } catch (MoneyUtil.MoneyParseException e) {
                    player.sendMessage("§c❌ " + e.getMessage());
                }
            }
            MoneyGui.open(player);
            return;
        }

        // 🔢 個数
        if (NewItemSession.isAmountInput(player)) {
            NewItemSession.stopAmountInput(player);
            if (cancel) {
                player.sendMessage("§c❌ キャンセルしたよ");
            } else {
                try {
                    BigDecimal value = MoneyUtil.parse(message);   // 1k などの略記も使える
                    if (value.stripTrailingZeros().scale() > 0) {
                        player.sendMessage("§c❌ 個数は整数で入力してね！（例: 64）");
                    } else {
                        int amount = value.intValueExact();
                        if (amount < 1) {
                            player.sendMessage("§c❌ 1個以上にしてね！");
                        } else if (amount > TradeItemListGui.MAX_TOTAL_AMOUNT) {
                            player.sendMessage("§c❌ " + TradeItemListGui.MAX_TOTAL_AMOUNT + "個までにしてね！（インベントリ超えちゃう）");
                        } else {
                            NewItemSession.setTempAmount(player, amount);
                            player.sendMessage("§a✅ 個数を " + amount + " 個に設定したよ！");
                        }
                    }
                } catch (MoneyUtil.MoneyParseException | ArithmeticException e) {
                    player.sendMessage("§c❌ 数字を入力してね！（例: 64）");
                }
            }
            NewItemSession.reopenAddGui(player);
        }
    }
}
