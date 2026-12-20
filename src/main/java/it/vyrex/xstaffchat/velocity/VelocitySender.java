package it.vyrex.xstaffchat.velocity;

import com.velocitypowered.api.command.CommandSource;
import com.velocitypowered.api.proxy.Player;
import it.vyrex.xstaffchat.core.Sender;
import it.vyrex.xstaffchat.core.XCore;
import it.vyrex.xstaffchat.util.Legacy;

import java.util.UUID;

final class VelocitySender implements Sender {
    private final CommandSource src;
    private final String serverOverride;

    VelocitySender(CommandSource src) { this(src, null); }

    /** serverOverride = the server the player is connecting to (getCurrentServer() is still the old one during switch events). */
    VelocitySender(CommandSource src, String serverOverride) {
        this.src = src;
        this.serverOverride = serverOverride;
    }

    @Override public UUID id() { return src instanceof Player ? ((Player) src).getUniqueId() : XCore.CONSOLE_ID; }
    @Override public String name() { return src instanceof Player ? ((Player) src).getUsername() : "Console"; }
    @Override public boolean isPlayer() { return src instanceof Player; }
    @Override public boolean has(String permission) { return permission == null || permission.isEmpty() || src.hasPermission(permission); }
    @Override public void send(String legacyText) { src.sendMessage(Legacy.component(legacyText)); }

    @Override
    public String server() {
        if (!(src instanceof Player)) return null;
        if (serverOverride != null) return serverOverride;
        return ((Player) src).getCurrentServer().map(s -> s.getServerInfo().getName()).orElse(null);
    }
}
