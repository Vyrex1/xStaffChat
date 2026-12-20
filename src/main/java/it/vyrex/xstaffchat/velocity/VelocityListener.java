package it.vyrex.xstaffchat.velocity;

import com.velocitypowered.api.event.PostOrder;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.connection.DisconnectEvent;
import com.velocitypowered.api.event.player.PlayerChatEvent;
import com.velocitypowered.api.event.player.ServerConnectedEvent;
import it.vyrex.xstaffchat.core.XCore;

final class VelocityListener {
    private final XCore core;

    VelocityListener(XCore core) { this.core = core; }

    @Subscribe
    public void onDisconnect(DisconnectEvent e) { core.onQuit(new VelocitySender(e.getPlayer())); }

    /**
     * First connection = join, any later one = switch. The new server name comes from the event itself
     * (player.getCurrentServer() still points to the previous server at this point).
     */
    @Subscribe
    public void onServerConnected(ServerConnectedEvent e) {
        String to = e.getServer().getServerInfo().getName();
        VelocitySender sender = new VelocitySender(e.getPlayer(), to);
        if (e.getPreviousServer().isPresent()) {
            core.onSwitch(sender, e.getPreviousServer().get().getServerInfo().getName());
        } else {
            core.onJoin(sender);
        }
    }

    /** Only registered when modules.velocity_chat_hook is true (see config.yml for the 1.19.1+ warning). */
    static final class ChatHook {
        private final XCore core;

        ChatHook(XCore core) { this.core = core; }

        @Subscribe(order = PostOrder.FIRST)
        public void onChat(PlayerChatEvent e) {
            if (!e.getResult().isAllowed()) return;
            if (core.handleChatMessage(new VelocitySender(e.getPlayer()), e.getMessage())) {
                e.setResult(PlayerChatEvent.ChatResult.denied());
            }
        }
    }
}
