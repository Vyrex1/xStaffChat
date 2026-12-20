package it.vyrex.xstaffchat.velocity;

import com.velocitypowered.api.command.SimpleCommand;
import it.vyrex.xstaffchat.core.Sender;

import java.util.function.BiConsumer;

final class VelocityCommand implements SimpleCommand {
    private final BiConsumer<Sender, String[]> handler;

    VelocityCommand(BiConsumer<Sender, String[]> handler) { this.handler = handler; }

    @Override
    public void execute(Invocation invocation) {
        handler.accept(new VelocitySender(invocation.source()), invocation.arguments());
    }

    /** Permissions are checked by the core so it can send the configured messages. */
    @Override
    public boolean hasPermission(Invocation invocation) { return true; }
}
