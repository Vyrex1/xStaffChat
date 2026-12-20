package it.vyrex.xstaffchat.core;

import java.util.List;
import java.util.function.BiConsumer;

/** Implemented by each platform; the core calls it once per command. First name = main label, rest = aliases. */
public interface CommandRegistrar {
    void register(List<String> names, BiConsumer<Sender, String[]> handler);
}
