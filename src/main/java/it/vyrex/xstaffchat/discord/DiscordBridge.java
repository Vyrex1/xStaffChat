package it.vyrex.xstaffchat.discord;

import it.vyrex.xstaffchat.util.Json;
import it.vyrex.xstaffchat.util.Text;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * Discord -> Minecraft. Reads new messages from channels with the bot token over the plain REST API
 * (polling), so no JDA / websocket / extra library is needed.
 * The bot needs: View Channel + Read Message History, and the "Message Content Intent" enabled
 * in the Discord developer portal.
 * Authors: Vyrex1 and RyzenLight.
 */
public final class DiscordBridge {

    public interface Listener {
        void onMessage(String chatId, String author, String content);
    }

    public static final class Settings {
        public String token = "";
        public String apiBase = "https://discord.com/api/v10";
        public int pollSeconds = 3;
        public boolean forwardBots = false;
        public boolean useGlobalName = true;
        public int maxLength = 256;
        public String attachmentText = "[attachment]";
        /** channel id -> chat id (staffchat / adminchat / donorchat) */
        public final Map<String, String> channels = new java.util.LinkedHashMap<>();
    }

    private final Settings s;
    private final Listener listener;
    private final Consumer<String> warn;
    private final HttpClient http;
    private final Map<String, String> lastIds = new HashMap<>();
    private final Set<String> dead = new HashSet<>();
    private final ScheduledExecutorService exec = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "xStaffChat-Discord");
        t.setDaemon(true);
        return t;
    });
    private volatile long pausedUntil = 0L;
    private volatile boolean stopped = false;

    public DiscordBridge(Settings settings, Listener listener, Consumer<String> warn) {
        this.s = settings;
        this.listener = listener;
        this.warn = warn;
        this.http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    }

    public void start() {
        long period = Math.max(2, s.pollSeconds);
        exec.scheduleWithFixedDelay(() -> {
            try { poll(); } catch (Throwable t) { warn.accept("Discord poll error: " + t); }
        }, 1, period, TimeUnit.SECONDS);
    }

    public void shutdown() {
        stopped = true;
        exec.shutdownNow();
    }

    /** One polling round (package-visible for tests). */
    void poll() throws Exception {
        for (String channel : s.channels.keySet()) {
            if (stopped || dead.contains(channel)) continue;
            if (System.currentTimeMillis() < pausedUntil) return;

            String last = lastIds.get(channel);
            String query = last == null ? "limit=1" : "after=" + last + "&limit=50";
            HttpResponse<String> r = get("/channels/" + channel + "/messages?" + query);
            int code = r.statusCode();

            if (code == 429) {
                pausedUntil = System.currentTimeMillis() + retryAfterMillis(r);
                return;
            }
            if (code == 401) {
                warn.accept("Discord rejected the bot token (401). Check bot.token in discord.yml. Discord -> Minecraft is disabled.");
                dead.addAll(s.channels.keySet());
                return;
            }
            if (code == 403 || code == 404) {
                warn.accept("Discord API " + code + " for channel " + channel
                        + ": check the channel ID and that the bot has View Channel + Read Message History.");
                dead.add(channel);
                continue;
            }
            if (code != 200) { continue; }

            List<Map<String, Object>> msgs = new ArrayList<>();
            for (Object o : (List<?>) Json.parse(r.body())) {
                @SuppressWarnings("unchecked") Map<String, Object> m = (Map<String, Object>) o;
                msgs.add(m);
            }
            msgs.sort(Comparator.comparingLong(m -> Long.parseLong(String.valueOf(m.get("id")))));

            if (last == null) { // first round: remember the newest message, never replay history
                lastIds.put(channel, msgs.isEmpty() ? "0" : String.valueOf(msgs.get(msgs.size() - 1).get("id")));
                continue;
            }
            for (Map<String, Object> m : msgs) {
                lastIds.put(channel, String.valueOf(m.get("id")));
                handle(channel, m);
            }
        }
    }

    @SuppressWarnings("unchecked")
    private void handle(String channel, Map<String, Object> m) {
        if (m.get("webhook_id") != null) return; // includes our own webhook: no echo loop
        Object a = m.get("author");
        if (!(a instanceof Map)) return;
        Map<String, Object> author = (Map<String, Object>) a;
        if (Boolean.TRUE.equals(author.get("bot")) && !s.forwardBots) return;

        String name = null;
        if (s.useGlobalName && author.get("global_name") != null) name = String.valueOf(author.get("global_name"));
        if (name == null || name.isBlank()) name = String.valueOf(author.get("username"));
        name = Text.strip(name).replaceAll("[\\r\\n]+", " ").trim();

        String content = clean(m.get("content") == null ? "" : String.valueOf(m.get("content")));
        Object att = m.get("attachments");
        if (att instanceof List && !((List<?>) att).isEmpty()) content = (content + " " + s.attachmentText).trim();
        if (content.isEmpty()) return;
        if (content.length() > s.maxLength) content = content.substring(0, s.maxLength - 1) + "…";

        listener.onMessage(s.channels.get(channel), name, content);
    }

    /** Discord markup -> readable text, and no color codes from Discord users. */
    static String clean(String raw) {
        String t = raw.replaceAll("<@&\\d+>", "@role")
                .replaceAll("<@!?\\d+>", "@user")
                .replaceAll("<#\\d+>", "#channel")
                .replaceAll("<a?:(\\w+):\\d+>", ":$1:")
                .replaceAll("[\\r\\n]+", " ");
        return Text.strip(t).trim();
    }

    private HttpResponse<String> get(String path) throws Exception {
        HttpRequest req = HttpRequest.newBuilder(URI.create(s.apiBase + path))
                .timeout(Duration.ofSeconds(10))
                .header("Authorization", "Bot " + s.token)
                .header("User-Agent", "xStaffChat (Vyrex1 & RyzenLight)")
                .GET().build();
        return http.send(req, HttpResponse.BodyHandlers.ofString());
    }

    private static long retryAfterMillis(HttpResponse<String> r) {
        try {
            String h = r.headers().firstValue("Retry-After").orElse(null);
            if (h != null) return (long) (Double.parseDouble(h.trim()) * 1000) + 250;
        } catch (Exception ignored) { }
        return 3000;
    }
}
