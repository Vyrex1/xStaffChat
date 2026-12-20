package it.vyrex.xstaffchat.core;

import it.vyrex.xstaffchat.config.Config;
import it.vyrex.xstaffchat.discord.DiscordBridge;
import it.vyrex.xstaffchat.discord.WebhookSender;
import it.vyrex.xstaffchat.util.Colors;
import it.vyrex.xstaffchat.util.Text;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * xStaffChat core: all logic lives here and is shared by Paper and Velocity.
 * Authors: Vyrex1 and RyzenLight.
 */
public final class XCore {

    public static final UUID CONSOLE_ID = new UUID(0L, 0L);

    private final Platform platform;
    private final State state = new State();
    private Config config, messages, discord, aliases, servers;
    private Meta meta = Meta.NONE;
    private WebhookSender webhook;
    private DiscordBridge bridge;

    public XCore(Platform platform) {
        this.platform = platform;
    }

    // =================================================================== lifecycle

    public void load() throws Exception {
        java.io.File dir = platform.dataFolder();
        Config c = new Config(dir, "config.yml");
        c.load();
        String lang = c.str("settings.language").trim().toLowerCase(Locale.ROOT);
        if (!lang.equals("fa") && !lang.equals("en")) lang = "en";
        Config m = new Config(dir, "messages_" + lang + ".yml");
        Config d = new Config(dir, "discord.yml");
        Config a = new Config(dir, "aliases.yml");
        Config s = new Config(dir, "servers.yml");
        m.load(); d.load(); a.load(); s.load();
        this.config = c; this.messages = m; this.discord = d; this.aliases = a; this.servers = s;
        rebuildWebhook();
        rebuildBridge();
    }

    /** Re-reads every file. Command aliases need a restart. */
    public boolean reload() {
        try {
            load();
            return true;
        } catch (Exception e) {
            platform.warn("Reload failed, keeping old settings: " + e.getMessage());
            return false;
        }
    }

    public void shutdown() {
        if (webhook != null) webhook.shutdown();
        if (bridge != null) bridge.shutdown();
    }

    public void setMeta(Meta meta) { this.meta = meta == null ? Meta.NONE : meta; }

    public Config config() { return config; }

    private void rebuildWebhook() {
        if (webhook != null) webhook.shutdown();
        webhook = null;
        if (!discord.bool("webhook.enabled")) return;
        WebhookSender.Settings st = new WebhookSender.Settings();
        st.useEmbeds = discord.bool("webhook.use_embeds");
        st.disableMentions = discord.bool("webhook.disable_mentions");
        st.usePlayerIdentity = discord.bool("webhook.use_player_identity");
        st.showTimestamp = discord.bool("webhook.embed.show_timestamp");
        st.maxRetries = Math.max(0, discord.integer("webhook.max_retries"));
        st.timeoutSeconds = Math.max(3, discord.integer("webhook.timeout_seconds"));
        st.username = discord.str("webhook.username");
        st.avatarUrl = discord.str("webhook.avatar_url");
        st.defaultAvatarUrl = discord.str("webhook.default_avatar_url");
        st.botToken = validToken();
        st.title = discord.str("webhook.embed.title");
        st.authorName = discord.str("webhook.embed.author");
        st.authorIcon = discord.bool("webhook.embed.author_icon");
        st.showServerField = discord.bool("webhook.embed.show_server_field");
        st.serverFieldName = discord.str("webhook.embed.server_field_name");
        st.description = discord.str("webhook.embed.description");
        st.footer = discord.str("webhook.embed.footer");
        st.plainFormat = discord.str("webhook.plain_format");
        webhook = new WebhookSender(st, platform::warn);
    }


    /** Discord -> Minecraft (bot token, REST polling). */
    private void rebuildBridge() {
        if (bridge != null) bridge.shutdown();
        bridge = null;
        if (!discord.bool("discord.enabled")) return;
        String token = discord.str("discord.token").trim();
        if (token.isEmpty() || token.startsWith("http")) {
            platform.warn("discord.yml: discord.token must be a Discord BOT token (not a webhook URL). "
                    + "Discord -> Minecraft is off until you set it.");
            return;
        }
        DiscordBridge.Settings st = new DiscordBridge.Settings();
        st.token = token;
        String api = discord.str("discord.api_base").trim();
        if (!api.isEmpty()) st.apiBase = api;
        st.pollSeconds = discord.integer("discord.poll_interval_seconds");
        st.forwardBots = discord.bool("discord.forward_bot_messages");
        st.useGlobalName = discord.bool("discord.use_display_name");
        st.maxLength = Math.max(20, discord.integer("discord.max_message_length"));
        String att = discord.str("discord.attachment_text");
        if (!att.isEmpty()) st.attachmentText = att;
        for (Chat c : Chat.values()) {
            String id = discord.str("discord." + c.id + "_channel_id").trim();
            if (!id.isEmpty() && !st.channels.containsKey(id)) st.channels.put(id, c.id);
        }
        if (st.channels.isEmpty()) {
            platform.warn("discord.yml: discord.enabled is true but no staffchat_channel_id / adminchat_channel_id / donorchat_channel_id is set.");
            return;
        }
        bridge = new DiscordBridge(st, this::fromDiscord, platform::warn);
        bridge.start();
        platform.log("Discord bridge started (" + st.channels.size() + " channel(s)).");
    }

    /** Chat name for Discord (%chat%), from messages.<chat>.name. */
    private String chatName(Chat c) {
        String n = messages.str("messages." + c.id + ".name");
        return n.isEmpty() ? c.display : n;
    }

    private Chat chatById(String id) {
        for (Chat c : Chat.values()) if (c.id.equals(id)) return c;
        return null;
    }

    /** A message arrived from a Discord channel: show it in the matching in-game chat. */
    void fromDiscord(String chatId, String author, String content) {
        Chat c = chatById(chatId);
        if (c == null) return;
        String cmd = discord.str("discord.stafflist_command").trim();
        if (!cmd.isEmpty() && content.equalsIgnoreCase(cmd)) { discordStaffList(c); return; }
        if (!chatEnabled(c) || !module(c.id + "_discord_module") || state.isMuted(c)) return;
        Map<String, String> v = vars(c);
        v.put("user", author);
        v.put("username", author);
        v.put("message", content);
        String line = Text.apply(messages.str("messages." + c.id + "." + c.id + "_discord_format"), v);
        for (Sender r : recipients(c)) r.send(line);
        platform.log(Text.strip(line));
    }

    /** "!stafflist" typed in Discord: answer through the webhook. */
    private void discordStaffList(Chat c) {
        if (webhook == null || !module("stafflist_module")) return;
        List<Sender> staff = sortedStaff();
        Map<String, String> hv = vars(c);
        hv.put("online", String.valueOf(staff.size()));
        StringBuilder sb = new StringBuilder(Text.apply(messages.str("messages.stafflist.discord.header"), hv)).append('\n');
        if (staff.isEmpty()) sb.append(messages.str("messages.stafflist.discord.nobody"));
        for (Sender p : staff) {
            sb.append("• **").append(p.name()).append("** (`").append(serverOf(p)).append("`)");
            if (state.isAfk(p.id())) sb.append(' ').append(messages.str("messages.stafflist.discord.afk"));
            sb.append('\n');
        }
        Target t = target(c.id);
        if (t == null) t = target("staffchat");
        if (t != null) webhook.sendEvent(t.url, t.bot, discord.str("webhook.colors." + c.id), sb.toString().trim());
    }

    // =================================================================== helpers

    private String perm(Chat c, String what) {
        return config.str("settings." + c.id + "." + c.id + "_" + what + "_permission");
    }

    private boolean chatEnabled(Chat c) { return config.bool("settings.use_" + c.id); }

    private boolean module(String key) { return config.bool("modules." + key); }

    private String chatPrefix(Chat c) { return messages.str("messages." + c.id + ".prefix"); }

    private String serverOf(Sender s) {
        String srv = s.server();
        return srv == null || srv.isEmpty() ? config.str("settings.server_name") : srv;
    }

    private String nameOf(Sender s) { return s.isPlayer() ? s.name() : config.str("settings.console_name"); }

    private Map<String, String> vars(Chat c) {
        Map<String, String> v = new HashMap<>();
        v.put("prefix", chatPrefix(c));
        return v;
    }

    private Map<String, String> vars(Chat c, Sender s) {
        Map<String, String> v = vars(c);
        v.put("user", nameOf(s));
        v.put("displayname", nameOf(s));
        v.put("server", serverOf(s));
        String pre = s.isPlayer() ? Colors.normalize(meta.prefix(s.id())) : "";
        String suf = s.isPlayer() ? Colors.normalize(meta.suffix(s.id())) : "";
        v.put("userprefix", pre);
        v.put("usersuffix", suf);
        v.put("tabname", tabName(s, pre, suf));
        return v;
    }

    /**
     * The player's name as in the tab list: the real tab name when the server sets one (Paper),
     * otherwise LuckPerms prefix + name + suffix. Colors are kept exactly as configured.
     */
    private String tabName(Sender s, String prefix, String suffix) {
        if (!s.isPlayer()) return config.str("settings.console_name");
        if (config.bool("settings.use_tab_name")) {
            String t = s.tabName();
            if (t != null && !t.isBlank()) return Colors.normalize(t);
        }
        return prefix + s.name() + suffix;
    }

    /** messages.<chat>.<key> with placeholders. */
    private String msg(Chat c, String key, Map<String, String> v) {
        return Text.apply(messages.str("messages." + c.id + "." + key), v);
    }

    /** General message (messages.<key>), %prefix% = the chat's prefix. */
    private String general(Chat c, String key) {
        return Text.apply(messages.str("messages." + key), vars(c));
    }

    private boolean blockedServer(Chat c, Sender s) {
        if (!s.isPlayer() || s.server() == null) return false;
        if (!servers.bool("settings." + c.id + "_enable")) return false;
        String srv = s.server();
        for (String b : servers.list("settings." + c.id + "_blocked_servers")) {
            if (b.equalsIgnoreCase(srv)) return true;
        }
        return false;
    }

    /** Players who may see this chat right now. */
    private List<Sender> recipients(Chat c) {
        List<Sender> out = new ArrayList<>();
        String use = perm(c, "use");
        for (Sender p : platform.players()) {
            if (p.has(use) && !state.isHidden(c, p.id())) out.add(p);
        }
        return out;
    }

    private void broadcast(Chat c, String text, UUID except) {
        for (Sender r : recipients(c)) {
            if (except == null || !r.id().equals(except)) r.send(text);
        }
    }

    // =================================================================== commands

    public void registerCommands(CommandRegistrar reg) {
        for (Chat c : Chat.values()) {
            final Chat chat = c;
            reg.register(names("aliases." + c.id + ".main", c.id), (s, a) -> main(chat, s, a));
            reg.register(names("aliases." + c.id + ".toggle", c.id + "toggle"), (s, a) -> toggle(chat, s));
            reg.register(names("aliases." + c.id + ".mute", c.id + "mute"), (s, a) -> mute(chat, s));
        }
        reg.register(names("aliases.staffchat.afk", "staffchatafk"), (s, a) -> afk(s));
        reg.register(names("aliases.stafflist.main", "stafflist"), (s, a) -> stafflist(s));
        reg.register(java.util.Arrays.asList("xstaffchat", "xsc"), this::reloadCommand);
    }

    private List<String> names(String path, String fallback) {
        LinkedHashSet<String> set = new LinkedHashSet<>();
        for (String n : aliases.list(path)) {
            String t = n.trim().toLowerCase(Locale.ROOT);
            if (!t.isEmpty() && !t.contains(" ")) set.add(t);
        }
        if (set.isEmpty()) set.add(fallback);
        return new ArrayList<>(set);
    }

    private void main(Chat c, Sender s, String[] args) {
        if (args.length == 0) {
            if (s.isPlayer() && module(c.id + "_talk_module")) toggleTalk(c, s);
            else s.send(msg(c, "arguments", vars(c)));
            return;
        }
        send(c, s, String.join(" ", args));
    }

    // =================================================================== chat

    /** Sends a message to a chat (checks everything). */
    public void send(Chat c, Sender s, String raw) {
        if (!chatEnabled(c) || blockedServer(c, s)) { s.send(general(c, "module_disabled")); return; }
        if (!s.isPlayer()) {
            if (c != Chat.STAFF || !config.bool("settings.console_staffchat")) { s.send(general(c, "console")); return; }
        } else if (!s.has(perm(c, "use"))) {
            s.send(general(c, "no_permission"));
            return;
        }
        if (state.isMuted(c) && !(s.isPlayer() && s.has(perm(c, "mute")))) {
            s.send(msg(c, c.id + "_is_muted", vars(c)));
            return;
        }
        String message = raw == null ? "" : raw.trim();
        if (message.isEmpty()) { s.send(msg(c, "arguments", vars(c))); return; }
        if (config.bool("settings.prevent_color_codes") && Text.hasColors(message)) {
            s.send(general(c, "deny_color_codes"));
            return;
        }
        if (c == Chat.DONOR && s.isPlayer() && !s.has(perm(c, "cooldown_bypass"))) {
            int cd = config.integer("settings.donorchat.cooldown");
            if (cd > 0) {
                long now = System.currentTimeMillis();
                Long last = state.lastDonor(s.id());
                if (last != null && now - last < cd * 1000L) { s.send(msg(c, "cooldown", vars(c))); return; }
                state.markDonor(s.id(), now);
            }
        }

        Map<String, String> v = vars(c, s);
        v.put("message", message);
        String line = Text.apply(messages.str("messages." + c.id + "." + c.id + (s.isPlayer() ? "_format" : "_console_format")), v);

        for (Sender r : platform.players()) {
            if (r.id().equals(s.id()) || (r.has(perm(c, "use")) && !state.isHidden(c, r.id()))) r.send(line);
        }
        platform.log(Text.strip(line));

        if (webhook != null && module(c.id + "_discord_module") && discord.bool("webhook.send.chat_messages")) {
            Target t = target(c.id);
            if (t != null) webhook.sendChat(t.url, t.bot, discord.str("webhook.colors." + c.id),
                    chatName(c), nameOf(s), serverOf(s), message);
        }
    }

    /**
     * Called from the platform chat listener. Returns true when the message was routed to a chat
     * (the platform must then cancel the original message).
     */
    public boolean handleChatMessage(Sender s, String message) {
        if (!s.isPlayer() || message == null) return false;
        for (Chat c : Chat.values()) {
            if (state.inTalk(c, s.id()) && chatEnabled(c) && s.has(perm(c, "use")) && module(c.id + "_talk_module")) {
                send(c, s, message);
                return true;
            }
        }
        for (Chat c : Chat.values()) {
            if (!chatEnabled(c) || !module(c.id + "_prefix_module")) continue;
            String p = config.str("settings." + c.id + "." + c.id + "_prefix");
            if (p.isEmpty() || !message.startsWith(p) || !s.has(perm(c, "use"))) continue;
            String body = message.substring(p.length()).trim();
            if (body.isEmpty()) return false;
            send(c, s, body);
            return true;
        }
        return false;
    }

    private boolean gate(Chat c, Sender s, String module, String permKey) {
        if (!s.isPlayer()) { s.send(general(c, "console")); return false; }
        if (!chatEnabled(c) || !module(module)) { s.send(general(c, "module_disabled")); return false; }
        if (permKey != null && !s.has(perm(c, permKey))) { s.send(general(c, "no_permission")); return false; }
        return true;
    }

    public void toggleTalk(Chat c, Sender s) {
        if (!gate(c, s, c.id + "_talk_module", "use")) return;
        boolean on = state.toggleTalk(c, s.id());
        s.send(msg(c, c.id + (on ? "_talk_enabled" : "_talk_disabled"), vars(c)));
    }

    public void toggle(Chat c, Sender s) {
        if (!gate(c, s, c.id + "_toggle_module", "toggle")) return;
        boolean hidden = state.toggleHidden(c, s.id());
        s.send(msg(c, c.id + (hidden ? "_toggled_off" : "_toggled_on"), vars(c)));
    }

    public void mute(Chat c, Sender s) {
        if (s.isPlayer() && !s.has(perm(c, "mute"))) { s.send(general(c, "no_permission")); return; }
        if (!chatEnabled(c) || !module(c.id + "_mute_module")) { s.send(general(c, "module_disabled")); return; }
        boolean muted = state.toggleMuted(c);
        String text = msg(c, c.id + (muted ? "_muted" : "_unmuted"), vars(c));
        broadcast(c, text, s.id());
        s.send(text);
    }

    public void afk(Sender s) {
        Chat c = Chat.STAFF;
        if (!gate(c, s, "staffchat_afk_module", "afk")) return;
        setAfk(s, state.toggleAfk(s.id()));
    }

    /** Called by the Paper move listener. */
    public void onMove(Sender s) {
        if (!config.bool("settings.staffchat.staff_disable_afk_on_move")) return;
        if (state.clearAfk(s.id())) setAfk(s, false);
    }

    private void setAfk(Sender s, boolean on) {
        Chat c = Chat.STAFF;
        Map<String, String> v = vars(c, s);
        broadcast(c, msg(c, on ? "staff_afk_on_message_format" : "staff_afk_off_message_format", v), null);
        event("afk", on ? "staffchat.discord.discord_afk_on_message_format" : "staffchat.discord.discord_afk_off_message_format",
                "staffchat_discord_afk_module", "afk", v);
    }

    // =================================================================== join / quit / switch

    private boolean staffEvent(Sender s, String flagKey, String allKey, String silentKey, String silentPerm) {
        Chat c = Chat.STAFF;
        if (!chatEnabled(c)) return false;
        boolean staff = s.has(perm(c, "use"));
        boolean silent = staff && config.bool("settings.staffchat." + silentKey) && s.has(config.str("settings.staffchat." + silentPerm));
        if (silent) return false;
        return (staff && config.bool("settings.staffchat." + flagKey)) || config.bool("settings.staffchat." + allKey);
    }

    public void onJoin(Sender s) {
        if (!staffEvent(s, "staff_join_message", "staff_join_all_players", "staff_join_silent", "staffchat_join_silent_permission")) return;
        Map<String, String> v = vars(Chat.STAFF, s);
        broadcast(Chat.STAFF, msg(Chat.STAFF, "staff_join_message_format", v), s.id());
        event("join", "staffchat.discord.discord_join_message_format", "staffchat_discord_join_leave_module", "join_quit", v);
    }

    public void onQuit(Sender s) {
        try {
            if (!staffEvent(s, "staff_quit_message", "staff_quit_all_players", "staff_quit_silent", "staffchat_quit_silent_permission")) return;
            Map<String, String> v = vars(Chat.STAFF, s);
            broadcast(Chat.STAFF, msg(Chat.STAFF, "staff_quit_message_format", v), s.id());
            event("quit", "staffchat.discord.discord_quit_message_format", "staffchat_discord_join_leave_module", "join_quit", v);
        } finally {
            state.forget(s.id());
        }
    }

    public void onSwitch(Sender s, String from) {
        if (!module("staffchat_switch_module")) return;
        if (!staffEvent(s, "staff_switch_message", "staff_switch_all_players", "staff_switch_silent", "staffchat_switch_silent_permission")) return;
        Map<String, String> v = vars(Chat.STAFF, s);
        v.put("serverbefore", from == null ? "-" : from);
        v.put("from", from == null ? "-" : from);
        broadcast(Chat.STAFF, msg(Chat.STAFF, "staff_switch_message_format", v), s.id());
        event("switch", "staffchat.discord.discord_switch_message_format", "staffchat_discord_switch_module", "server_switch", v);
    }

    private static final class Target {
        final String url;
        final boolean bot;
        Target(String url, boolean bot) { this.url = url; this.bot = bot; }
    }

    private String validToken() {
        String t = discord.str("discord.token").trim();
        return t.isEmpty() || t.startsWith("http") ? "" : t;
    }

    /**
     * Where to send Minecraft -> Discord messages for a chat ("staffchat", "adminchat", "donorchat", "events"):
     * the webhook URL if one is set, otherwise the bot posting in that chat's channel (needs the bot token).
     */
    private Target target(String key) {
        String u = webhookUrl(key);
        if (u.isEmpty() && key.equals("events")) u = webhookUrl("staffchat");
        if (!u.isEmpty()) return new Target(u, false);
        String token = validToken();
        if (token.isEmpty()) return null;
        String channel = discord.str("discord." + (key.equals("events") ? "staffchat" : key) + "_channel_id").trim();
        if (channel.isEmpty()) return null;
        String api = discord.str("discord.api_base").trim();
        if (api.isEmpty()) api = "https://discord.com/api/v10";
        return new Target(api + "/channels/" + channel + "/messages", true);
    }

    /** Specific URL for that chat/events, otherwise the single webhook.url used for everything. */
    private String webhookUrl(String key) {
        String u = discord.str("webhook.urls." + key).trim();
        return u.isEmpty() ? discord.str("webhook.url").trim() : u;
    }

    /** Sends an event embed to the events webhook (falls back to the staffchat webhook). */
    private void event(String colorKey, String msgPath, String moduleKey, String sendKey, Map<String, String> v) {
        if (webhook == null || !module(moduleKey) || !discord.bool("webhook.send." + sendKey)) return;
        Target t = target("events");
        String text = Text.apply(messages.str("messages." + msgPath), v);
        if (t != null) webhook.sendEvent(t.url, t.bot, discord.str("webhook.colors." + colorKey), text);
    }

    // =================================================================== stafflist

    public void stafflist(Sender s) {
        Chat c = Chat.STAFF;
        if (!module("stafflist_module")) { s.send(general(c, "module_disabled")); return; }
        if (s.isPlayer() && !s.has(config.str("settings.stafflist.stafflist_permission"))) { s.send(general(c, "no_permission")); return; }

        List<Sender> staff = sortedStaff();

        if (staff.isEmpty()) { s.send(msg(c, "nobody", vars(c), "stafflist")); return; }

        Map<String, String> hv = vars(c);
        hv.put("online", String.valueOf(staff.size()));
        s.send(Text.apply(messages.str("messages.stafflist.header"), hv));
        String fmt = messages.str("messages.stafflist.format");
        for (Sender p : staff) {
            Map<String, String> v = vars(c, p);
            v.put("player", p.name());
            v.put("afk", state.isAfk(p.id()) ? messages.str("messages.stafflist.afk") : "");
            s.send(Text.apply(fmt, v));
        }
        s.send(Text.apply(messages.str("messages.stafflist.footer"), hv));
    }


    /** Online players with stafflist.show (minus bypass), sorted by group list / LuckPerms weight / name. */
    private List<Sender> sortedStaff() {
        String showPerm = config.str("settings.stafflist.stafflist_show_permission");
        String bypassPerm = config.str("settings.stafflist.stafflist_bypass_permission");
        boolean bypass = config.bool("settings.stafflist.bypass_enabled");
        List<Sender> staff = platform.players().stream()
                .filter(p -> p.has(showPerm) && !(bypass && p.has(bypassPerm)))
                .collect(Collectors.toList());

        Comparator<Sender> order;
        if (config.bool("settings.stafflist.sorting-by-list.enabled")) {
            List<String> groups = config.list("settings.stafflist.sorting-by-list.list").stream()
                    .map(g -> g.toLowerCase(Locale.ROOT)).collect(Collectors.toList());
            order = Comparator.comparingInt((Sender p) -> {
                int i = groups.indexOf(meta.group(p.id()).toLowerCase(Locale.ROOT));
                return i < 0 ? Integer.MAX_VALUE : i;
            });
        } else if (config.bool("settings.stafflist.sorting")) {
            order = Comparator.comparingInt((Sender p) -> meta.weight(p.id())).reversed();
        } else {
            order = (a, b) -> 0;
        }
        staff.sort(order.thenComparing(p -> p.name().toLowerCase(Locale.ROOT)));

        return staff;
    }

    private String msg(Chat c, String key, Map<String, String> v, String section) {
        return Text.apply(messages.str("messages." + section + "." + key), v);
    }

    // =================================================================== reload / info

    private void reloadCommand(Sender s, String[] args) {
        Chat c = Chat.STAFF;
        if (s.isPlayer() && !s.has(config.str("settings.reload_permission"))) { s.send(general(c, "no_permission")); return; }
        if (args.length > 0 && args[0].equalsIgnoreCase("reload")) {
            s.send(reload() ? general(c, "reloaded") : general(c, "reload_failed"));
            return;
        }
        s.send(Text.apply(messages.str("messages.info"), java.util.Map.of(
                "prefix", chatPrefix(c), "version", platform.version(), "authors", "Vyrex1 & RyzenLight")));
    }
}
