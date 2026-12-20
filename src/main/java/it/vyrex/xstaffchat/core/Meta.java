package it.vyrex.xstaffchat.core;

import java.util.UUID;

/** Prefix / suffix / group / weight provider (LuckPerms hook). */
public interface Meta {
    Meta NONE = new Meta() {
        public String prefix(UUID id) { return ""; }
        public String suffix(UUID id) { return ""; }
        public String group(UUID id) { return ""; }
        public int weight(UUID id) { return 0; }
    };

    String prefix(UUID id);
    String suffix(UUID id);
    String group(UUID id);
    int weight(UUID id);
}
