package it.vyrex.xstaffchat.paper;

import it.vyrex.xstaffchat.core.Platform;
import it.vyrex.xstaffchat.core.Sender;
import it.vyrex.xstaffchat.core.XCore;
import it.vyrex.xstaffchat.hook.LuckPermsMeta;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandMap;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.logging.Level;

/** xStaffChat for Paper / Spigot / Folia. Authors: Vyrex1 & RyzenLight. */
public final class XStaffChatPaper extends JavaPlugin implements Platform {

    private XCore core;

    @Override
    public void onEnable() {
        core = new XCore(this);
        try {
            core.load();
        } catch (Exception e) {
            getLogger().log(Level.SEVERE, "Could not load the configuration files, disabling.", e);
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        if (getServer().getPluginManager().getPlugin("LuckPerms") != null) {
            try {
                core.setMeta(new LuckPermsMeta());
                getLogger().info("Hooked into LuckPerms.");
            } catch (Throwable t) {
                getLogger().warning("LuckPerms found but the hook failed: " + t.getMessage());
            }
        }

        registerCommands();
        getServer().getPluginManager().registerEvents(new PaperListener(core), this);
        getLogger().info("xStaffChat v" + version() + " enabled - by Vyrex1 & RyzenLight.");
    }

    @Override
    public void onDisable() {
        if (core != null) core.shutdown();
    }

    private void registerCommands() {
        try {
            // CraftServer#getCommandMap is public on Paper and Spigot.
            CommandMap map = (CommandMap) Bukkit.getServer().getClass().getMethod("getCommandMap").invoke(Bukkit.getServer());
            core.registerCommands((names, handler) -> {
                List<String> aliases = new ArrayList<>(names.subList(1, names.size()));
                map.register("xstaffchat", new PaperCommand(names.get(0), aliases, handler));
            });
        } catch (Exception e) {
            getLogger().log(Level.SEVERE, "Could not register commands.", e);
        }
    }

    // ---------------------------------------------------------------- Platform

    @Override public File dataFolder() { return getDataFolder(); }

    @Override
    public Collection<Sender> players() {
        List<Sender> out = new ArrayList<>();
        for (Player p : Bukkit.getOnlinePlayers()) out.add(new PaperSender(p));
        return out;
    }

    @Override public Sender console() { return new PaperSender(Bukkit.getConsoleSender()); }
    @Override public String version() { return getDescription().getVersion(); }
    @Override public void log(String message) { getLogger().info(message); }
    @Override public void warn(String message) { getLogger().warning(message); }
}
