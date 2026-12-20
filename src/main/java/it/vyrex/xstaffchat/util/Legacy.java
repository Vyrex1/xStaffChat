package it.vyrex.xstaffchat.util;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;

/** '&' color codes + &#RRGGBB hex -> Adventure Component (Paper and Velocity both ship Adventure). */
public final class Legacy {
    private static final LegacyComponentSerializer SERIALIZER =
            LegacyComponentSerializer.builder().character('&').hexColors().build();

    private Legacy() { }

    public static Component component(String text) {
        return SERIALIZER.deserialize(Colors.normalize(text));
    }
}
