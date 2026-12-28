package jp.matatabi.torismpshop.data;

import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.TimeUnit;

/**
 * 📣 Discord の Webhook 通知。送りすぎないように、5秒ごとにまとめて送る。
 * Webhook の URL は秘密の情報なので、ログには出さない。
 */
public final class Discord {
    private static final int MAX_QUEUE = 200;
    private static final ConcurrentLinkedQueue<String> queue = new ConcurrentLinkedQueue<>();
    private static HttpClient client;
    private static Plugin plugin;

    private Discord() {}

    public static void init(Plugin pl) {
        plugin = pl;
        queue.clear();
        client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
        Bukkit.getAsyncScheduler().runAtFixedRate(pl, t -> flush(), 5, 5, TimeUnit.SECONDS);
    }

    private static String url() {
        return plugin.getConfig().getString("discord.webhook-url", "").trim();
    }

    public static boolean ready() {
        return plugin != null && plugin.getConfig().getBoolean("discord.enabled", false)
                && url().startsWith("https://");
    }

    /** config の discord.events.<event> が true のときだけ送る */
    public static void send(String event, String message) {
        if (!ready() || !plugin.getConfig().getBoolean("discord.events." + event, false)) return;
        queue(message);
    }

    public static void queue(String message) {
        if (queue.size() < MAX_QUEUE) queue.add(message.replaceAll("§.", ""));
    }

    private static void flush() {
        if (queue.isEmpty() || !ready()) return;
        StringBuilder body = new StringBuilder();
        String next;
        while ((next = queue.peek()) != null && (body.length() == 0 || body.length() + next.length() < 1900)) {
            queue.poll();
            if (body.length() > 0) body.append('\n');
            body.append(next, 0, Math.min(next.length(), 1900));
        }
        // allowed_mentions を空にして、@everyone などが飛ばないようにする
        String json = "{\"content\":\"" + escape(body.toString()) + "\",\"allowed_mentions\":{\"parse\":[]}}";
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(url()))
                    .timeout(Duration.ofSeconds(10))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(json))
                    .build();
            client.sendAsync(request, HttpResponse.BodyHandlers.discarding()).whenComplete((response, error) -> {
                if (error != null) {
                    plugin.getLogger().warning("Discord に送れなかったよ: " + error.getClass().getSimpleName());
                } else if (response.statusCode() >= 300) {
                    plugin.getLogger().warning("Discord に送れなかったよ: HTTP " + response.statusCode());
                }
            });
        } catch (IllegalArgumentException e) {
            plugin.getLogger().warning("discord.webhook-url の形式がおかしいよ");
        }
    }

    private static String escape(String s) {
        StringBuilder out = new StringBuilder();
        for (char c : s.toCharArray()) {
            if (c == '"' || c == '\\') out.append('\\').append(c);
            else if (c == '\n') out.append("\\n");
            else if (c < 0x20) out.append(' ');
            else out.append(c);
        }
        return out.toString();
    }
}
