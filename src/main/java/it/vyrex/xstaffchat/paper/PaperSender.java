package it.vyrex.xstaffchat.paper;

import it.vyrex.xstaffchat.core.Sender;
import it.vyrex.xstaffchat.core.XCore;
import it.vyrex.xstaffchat.util.Legacy;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.UUID;

final class PaperSender implements Sender {
    private final CommandSender cs;

    PaperSender(CommandSender cs) { this.cs = cs; }

    @Override public UUID id() { return cs instanceof Player ? ((Player) cs).getUniqueId() : XCore.CONSOLE_ID; }
    @Override public String name() { return cs.getName(); }
    @Override public boolean isPlayer() { return cs instanceof Player; }
    @Override public boolean has(String permission) { return permission == null || permission.isEmpty() || cs.hasPermission(permission); }
    @Override public void send(String legacyText) { cs.sendMessage(Legacy.component(legacyText)); }
    @Override public String server() { return null; }

    private static final LegacyComponentSerializer TAB =
            LegacyComponentSerializer.builder().character('&').hexColors().build();

    @Override
    public String tabName() {
        if (!(cs instanceof Player)) return null;
        Player p = (Player) cs;
        String legacy = TAB.serialize(p.playerListName());
        return legacy.isEmpty() || legacy.equals(p.getName()) ? null : legacy;
    }
}
