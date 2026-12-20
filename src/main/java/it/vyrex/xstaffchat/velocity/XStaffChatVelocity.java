package it.vyrex.xstaffchat.velocity;

import com.google.inject.Inject;
import com.velocitypowered.api.command.CommandMeta;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.proxy.ProxyInitializeEvent;
import com.velocitypowered.api.event.proxy.ProxyShutdownEvent;
import com.velocitypowered.api.plugin.annotation.DataDirectory;
import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.proxy.ProxyServer;
import it.vyrex.xstaffchat.core.Platform;
import it.vyrex.xstaffchat.core.Sender;
import it.vyrex.xstaffchat.core.XCore;
import it.vyrex.xstaffchat.hook.LuckPermsMeta;
import org.slf4j.Logger;

import java.io.File;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/** xStaffChat for Velocity (declared in velocity-plugin.json). Authors: Vyrex1 & RyzenLight. */
public final class XStaffChatVelocity implements Platform {

    private static final String VERSION = "1.0.0";

    private final ProxyServer proxy;
    private final Logger logger;
    private final Path dataDirectory;
    private XCore core;

    @Inject
    public XStaffChatVelocity(ProxyServer proxy, Logger logger, @DataDirectory Path dataDirectory) {
        this.proxy = proxy;
        this.logger = logger;
        this.dataDirectory = dataDirectory;
    }

    @Subscribe
    public void onInit(ProxyInitializeEvent event) {
        core = new XCore(this);
        try {
            core.load();
        } catch (Exception e) {
            logger.error("Could not load the configuration files, xStaffChat will not start.", e);
            return;
        }

        if (proxy.getPluginManager().isLoaded("luckperms")) {
            try {
                core.setMeta(new LuckPermsMeta());
                logger.info("Hooked into LuckPerms.");
            } catch (Throwable t) {
                logger.warn("LuckPerms found but the hook failed: {}", t.getMessage());
            }
        }

        core.registerCommands((names, handler) -> {
            String main = names.get(0);
            String[] aliases = names.subList(1, names.size()).toArray(new String[0]);
            CommandMeta meta = proxy.getCommandManager().metaBuilder(main).aliases(aliases).plugin(this).build();
            proxy.getCommandManager().register(meta, new VelocityCommand(handler));
        });

        proxy.getEventManager().register(this, new VelocityListener(core));
        if (core.config().bool("modules.velocity_chat_hook")) {
            proxy.getEventManager().register(this, new VelocityListener.ChatHook(core));
            logger.warn("velocity_chat_hook is ON: 1.19.1+ clients use signed chat which a proxy cannot cancel.");
        }
        logger.info("xStaffChat v{} enabled - by Vyrex1 & RyzenLight.", VERSION);
    }

    @Subscribe
    public void onShutdown(ProxyShutdownEvent event) {
        if (core != null) core.shutdown();
    }

    // ---------------------------------------------------------------- Platform

    @Override public File dataFolder() { return dataDirectory.toFile(); }

    @Override
    public Collection<Sender> players() {
        List<Sender> out = new ArrayList<>();
        for (Player p : proxy.getAllPlayers()) out.add(new VelocitySender(p));
        return out;
    }

    @Override public Sender console() { return new VelocitySender(proxy.getConsoleCommandSource()); }
    @Override public String version() { return VERSION; }
    @Override public void log(String message) { logger.info(message); }
    @Override public void warn(String message) { logger.warn(message); }
}
