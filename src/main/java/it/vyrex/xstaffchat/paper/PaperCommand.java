package it.vyrex.xstaffchat.paper;

import it.vyrex.xstaffchat.core.Sender;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;

import java.util.Collections;
import java.util.List;
import java.util.function.BiConsumer;

/** Command whose name/aliases come from aliases.yml, registered straight into the CommandMap. */
final class PaperCommand extends Command {
    private final BiConsumer<Sender, String[]> handler;

    PaperCommand(String name, List<String> aliases, BiConsumer<Sender, String[]> handler) {
        super(name, "xStaffChat command", "/" + name, aliases);
        this.handler = handler;
    }

    @Override
    public boolean execute(CommandSender sender, String label, String[] args) {
        handler.accept(new PaperSender(sender), args);
        return true;
    }

    @Override
    public List<String> tabComplete(CommandSender sender, String alias, String[] args) {
        return Collections.emptyList();
    }
}
