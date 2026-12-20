package it.vyrex.xstaffchat.discord;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * xStaffChat - async Discord webhook sender (no bot, no extra dependencies).
 * Authors: Vyrex1 and RyzenLight.
 */
public final class WebhookSender {

    public static final class Settings {
        public boolean useEmbeds = true;
        public boolean disableMentions = true;
        public boolean usePlayerIdentity = false;
        public boolean showTimestamp = true;
        public int maxRetries = 3;
        public int timeoutSeconds = 10;
        public String botToken = "";
        public String username = "xStaffChat";
        public String avatarUrl = "https://cravatar.eu/helmavatar/%player%/128.png";
        public String defaultAvatarUrl = "";
        public String title = "💬 %chat%";
        public String authorName = "%player%";
        public boolean authorIcon = true;
        public boolean showServerField = true;
        public String serverFieldName = "Server";
        public String description = "%message%";
        public String footer = "xStaffChat • by Vyrex1 & RyzenLight";
        public String plainFormat = "**[%chat%] [%server%] %player%** » %message%";
    }

    private final Settings s;
    private final HttpClient http;
    private final Consumer<String> log;
    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "xStaffChat-Webhook");
        t.setDaemon(true);
        return t;
    });

    public WebhookSender(Settings settings, Consumer<String> logger) {
        this.s = settings;
        this.log = logger;
        this.http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(settings.timeoutSeconds)).build();
    }

    /** A chat message from a player/console. colorHex like "0097FC". Never blocks the caller. */
    public CompletableFuture<Boolean> sendChat(String url, boolean bot, String colorHex, String chat, String player, String server, String message) {
        if (url == null || url.isBlank()) return CompletableFuture.completedFuture(false);
        return post(url, bot, buildChatJson(colorHex, chat, player, server, message, bot));
    }

    /** A system event (join / quit / switch / afk). */
    public CompletableFuture<Boolean> sendEvent(String url, boolean bot, String colorHex, String text) {
        if (url == null || url.isBlank()) return CompletableFuture.completedFuture(false);
        return post(url, bot, buildEventJson(colorHex, text, bot));
    }

    public void shutdown() { scheduler.shutdownNow(); }

    // ------------------------------------------------------------------ transport

    private CompletableFuture<Boolean> post(String url, boolean bot, String json) {
        CompletableFuture<Boolean> result = new CompletableFuture<>();
        try {
            attempt(url, bot, json, 0, result);
        } catch (IllegalArgumentException e) {
            log.accept("Invalid webhook URL in discord.yml.");
            result.complete(false);
        }
        return result;
    }

    private void attempt(String url, boolean bot, String json, int tries, CompletableFuture<Boolean> result) {
        HttpRequest.Builder rb = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(s.timeoutSeconds))
                .header("Content-Type", "application/json")
                .header("User-Agent", "xStaffChat (Vyrex1 & RyzenLight)")
                .POST(HttpRequest.BodyPublishers.ofString(json));
        if (bot) rb.header("Authorization", "Bot " + s.botToken);
        HttpRequest req = rb.build();
        http.sendAsync(req, HttpResponse.BodyHandlers.ofString()).whenComplete((resp, err) -> {
            if (err != null) { retryOrFail(url, bot, json, tries, 2000, "network error: " + err.getMessage(), result); return; }
            int code = resp.statusCode();
            if (code >= 200 && code < 300) { result.complete(true); return; }
            if (code == 429) retryOrFail(url, bot, json, tries, retryAfterMillis(resp), "rate limited (429)", result);
            else if (code >= 500) retryOrFail(url, bot, json, tries, 2000L * (tries + 1), "Discord error " + code, result);
            else {
                log.accept(bot
                        ? "Discord refused the bot message (HTTP " + code + "): the bot needs View Channel + Send Messages + Embed Links in that channel, and a valid token."
                        : "Webhook rejected (HTTP " + code + "): check the URL in discord.yml.");
                result.complete(false);
            }
        });
    }

    private void retryOrFail(String url, boolean bot, String json, int tries, long delayMs, String why, CompletableFuture<Boolean> result) {
        if (tries >= s.maxRetries) {
            log.accept("Webhook failed after " + (tries + 1) + " attempts: " + why);
            result.complete(false);
            return;
        }
        try {
            scheduler.schedule(() -> attempt(url, bot, json, tries + 1, result), Math.max(delayMs, 250), TimeUnit.MILLISECONDS);
        } catch (RuntimeException e) { // scheduler already shut down
            result.complete(false);
        }
    }

    private static long retryAfterMillis(HttpResponse<String> resp) {
        try {
            String h = resp.headers().firstValue("Retry-After").orElse(null);
            if (h != null) return (long) (Double.parseDouble(h.trim()) * 1000);
            String b = resp.body();
            int i = b == null ? -1 : b.indexOf("\"retry_after\"");
            if (i >= 0) {
                String n = b.substring(b.indexOf(':', i) + 1).replaceAll("^\\s*([0-9.]+).*$", "$1").trim();
                return (long) (Double.parseDouble(n) * 1000);
            }
        } catch (Exception ignored) { }
        return 1500;
    }

    // ------------------------------------------------------------------ JSON

    public String buildChatJson(String colorHex, String chat, String player, String server, String message, boolean bot) {
        String msg = sanitize(message);
        StringBuilder sb = new StringBuilder(256).append('{');
        if (bot) {
            // bot messages cannot override username/avatar: the embed author already shows the player
        } else if (s.usePlayerIdentity) {
            sb.append("\"username\":").append(q(player)).append(',');
            if (!s.avatarUrl.isBlank())
                sb.append("\"avatar_url\":").append(q(s.avatarUrl.replace("%player%", urlEnc(player)))).append(',');
        } else {
            identity(sb);
        }
        if (s.disableMentions) sb.append("\"allowed_mentions\":{\"parse\":[]},");
        if (s.useEmbeds) {
            sb.append("\"embeds\":[{");
            String title = fill(s.title, chat, player, server, msg);
            if (!title.isBlank()) sb.append("\"title\":").append(q(title)).append(',');
            String author = fill(s.authorName, chat, player, server, msg);
            if (!author.isBlank()) {
                sb.append("\"author\":{\"name\":").append(q(author));
                if (s.authorIcon && !s.avatarUrl.isBlank())
                    sb.append(",\"icon_url\":").append(q(s.avatarUrl.replace("%player%", urlEnc(player))));
                sb.append("},");
            }
            sb.append("\"description\":").append(q(cut(fill(s.description, chat, player, server, msg), 4000))).append(',');
            sb.append("\"color\":").append(parseColor(colorHex)).append(',');
            if (s.showServerField && server != null && !server.isBlank())
                sb.append("\"fields\":[{\"name\":").append(q(s.serverFieldName))
                  .append(",\"value\":").append(q("`" + server + "`")).append(",\"inline\":true}],");
            if (s.showTimestamp) sb.append("\"timestamp\":").append(q(Instant.now().toString())).append(',');
            sb.append("\"footer\":{\"text\":").append(q(s.footer)).append("}}]");
        } else {
            sb.append("\"content\":").append(q(cut(fill(s.plainFormat, chat, player, server, msg), 2000)));
        }
        return sb.append('}').toString();
    }

    public String buildEventJson(String colorHex, String text, boolean bot) {
        String msg = sanitize(text);
        StringBuilder sb = new StringBuilder(200).append('{');
        if (!bot) identity(sb);
        if (s.disableMentions) sb.append("\"allowed_mentions\":{\"parse\":[]},");
        if (s.useEmbeds) {
            sb.append("\"embeds\":[{");
            sb.append("\"description\":").append(q(cut(msg, 4000))).append(',');
            sb.append("\"color\":").append(parseColor(colorHex)).append(',');
            if (s.showTimestamp) sb.append("\"timestamp\":").append(q(Instant.now().toString())).append(',');
            sb.append("\"footer\":{\"text\":").append(q(s.footer)).append("}}]");
        } else {
            sb.append("\"content\":").append(q(cut(msg, 2000)));
        }
        return sb.append('}').toString();
    }

    private void identity(StringBuilder sb) {
        sb.append("\"username\":").append(q(s.username)).append(',');
        if (!s.defaultAvatarUrl.isBlank()) sb.append("\"avatar_url\":").append(q(s.defaultAvatarUrl)).append(',');
    }

    private String sanitize(String raw) {
        if (raw == null) return "";
        String t = raw.replaceAll("(?i)[&§]#[0-9a-f]{6}", "").replaceAll("(?i)[&§][0-9a-fk-orx]", "");
        if (s.disableMentions) t = t.replace("@everyone", "@\u200Beveryone").replace("@here", "@\u200Bhere");
        return t.trim();
    }

    private static String fill(String tpl, String chat, String player, String server, String msg) {
        return tpl.replace("%chat%", chat == null ? "" : chat)
                .replace("%player%", player == null ? "?" : player)
                .replace("%server%", server == null ? "-" : server)
                .replace("%message%", msg);
    }

    private static int parseColor(String hex) {
        try { return Integer.parseInt(hex.replace("0x", "").replace("#", "").trim(), 16); }
        catch (Exception e) { return 0x0097FC; }
    }

    private static String cut(String v, int max) { return v.length() <= max ? v : v.substring(0, max - 1) + "…"; }

    private static String urlEnc(String v) {
        return java.net.URLEncoder.encode(v == null ? "" : v, java.nio.charset.StandardCharsets.UTF_8);
    }

    private static String q(String v) {
        StringBuilder o = new StringBuilder("\"");
        for (char c : (v == null ? "" : v).toCharArray()) {
            switch (c) {
                case '"': o.append("\\\""); break;
                case '\\': o.append("\\\\"); break;
                case '\n': o.append("\\n"); break;
                case '\r': o.append("\\r"); break;
                case '\t': o.append("\\t"); break;
                default:
                    if (c < 0x20) o.append(String.format(Locale.ROOT, "\\u%04x", (int) c));
                    else o.append(c);
            }
        }
        return o.append('"').toString();
    }
}
