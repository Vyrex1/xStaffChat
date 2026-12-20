package it.vyrex.xstaffchat.core;

import java.util.UUID;

/** Platform-independent command sender / player. Text uses legacy '&' codes and &#RRGGBB hex. */
public interface Sender {
    UUID id();
    /** Raw name (player name). For the console the core uses console_name from config. */
    String name();
    boolean isPlayer();
    boolean has(String permission);
    void send(String legacyText);
    /** Current backend server name (Velocity) or null when unknown (Paper). */
    String server();

    /** The name exactly as shown in the tab list (legacy &/hex codes), or null when unknown. */
    default String tabName() { return null; }
}
