package it.vyrex.xstaffchat.core;

import java.util.EnumMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Runtime (non-persistent) state. */
final class State {
    private final Map<Chat, Set<UUID>> talk = new EnumMap<>(Chat.class);
    private final Map<Chat, Set<UUID>> hidden = new EnumMap<>(Chat.class);
    private final Set<Chat> muted = ConcurrentHashMap.newKeySet();
    private final Set<UUID> afk = ConcurrentHashMap.newKeySet();
    private final Map<UUID, Long> donorCooldown = new ConcurrentHashMap<>();

    State() {
        for (Chat c : Chat.values()) {
            talk.put(c, ConcurrentHashMap.newKeySet());
            hidden.put(c, ConcurrentHashMap.newKeySet());
        }
    }

    boolean inTalk(Chat c, UUID id) { return talk.get(c).contains(id); }

    /** Enables talk mode for c (and disables the others). Returns the new state. */
    boolean toggleTalk(Chat c, UUID id) {
        if (talk.get(c).remove(id)) return false;
        for (Chat o : Chat.values()) talk.get(o).remove(id);
        talk.get(c).add(id);
        return true;
    }

    boolean isHidden(Chat c, UUID id) { return hidden.get(c).contains(id); }

    boolean toggleHidden(Chat c, UUID id) {
        if (hidden.get(c).remove(id)) return false;
        hidden.get(c).add(id);
        return true;
    }

    boolean isMuted(Chat c) { return muted.contains(c); }

    boolean toggleMuted(Chat c) {
        if (muted.remove(c)) return false;
        muted.add(c);
        return true;
    }

    boolean isAfk(UUID id) { return afk.contains(id); }

    boolean toggleAfk(UUID id) {
        if (afk.remove(id)) return false;
        afk.add(id);
        return true;
    }

    boolean clearAfk(UUID id) { return afk.remove(id); }

    Long lastDonor(UUID id) { return donorCooldown.get(id); }
    void markDonor(UUID id, long now) { donorCooldown.put(id, now); }

    void forget(UUID id) {
        for (Chat c : Chat.values()) {
            talk.get(c).remove(id);
            hidden.get(c).remove(id);
        }
        afk.remove(id);
        donorCooldown.remove(id);
    }
}
