package it.vyrex.xstaffchat.core;

import java.io.File;
import java.util.Collection;

/** What the core needs from Paper / Velocity. */
public interface Platform {
    File dataFolder();
    Collection<Sender> players();
    Sender console();
    String version();
    void log(String message);
    void warn(String message);
}
