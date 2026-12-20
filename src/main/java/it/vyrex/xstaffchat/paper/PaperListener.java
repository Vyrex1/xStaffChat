package it.vyrex.xstaffchat.paper;

import io.papermc.paper.event.player.AsyncChatEvent;
import it.vyrex.xstaffchat.core.XCore;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;

final class PaperListener implements Listener {
    private final XCore core;

    PaperListener(XCore core) { this.core = core; }

    /** Talk mode and the # % $ prefixes. Runs first so the original message can be cancelled. */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onChat(AsyncChatEvent e) {
        String plain = PlainTextComponentSerializer.plainText().serialize(e.message());
        if (core.handleChatMessage(new PaperSender(e.getPlayer()), plain)) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent e) { core.onJoin(new PaperSender(e.getPlayer())); }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent e) { core.onQuit(new PaperSender(e.getPlayer())); }

    @EventHandler(ignoreCancelled = true)
    public void onMove(PlayerMoveEvent e) {
        if (e.hasChangedBlock()) core.onMove(new PaperSender(e.getPlayer()));
    }
}
