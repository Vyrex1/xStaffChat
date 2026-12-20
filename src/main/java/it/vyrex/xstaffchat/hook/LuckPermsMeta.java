package it.vyrex.xstaffchat.hook;

import it.vyrex.xstaffchat.core.Meta;
import net.luckperms.api.LuckPerms;
import net.luckperms.api.LuckPermsProvider;
import net.luckperms.api.cacheddata.CachedMetaData;
import net.luckperms.api.model.group.Group;
import net.luckperms.api.model.user.User;

import java.util.UUID;

/** LuckPerms prefix / suffix / group / weight. Only instantiated when LuckPerms is installed. */
public final class LuckPermsMeta implements Meta {

    private final LuckPerms lp = LuckPermsProvider.get();

    private User user(UUID id) { return lp.getUserManager().getUser(id); }

    @Override
    public String prefix(UUID id) {
        try {
            User u = user(id);
            if (u == null) return "";
            CachedMetaData m = u.getCachedData().getMetaData();
            return m.getPrefix() == null ? "" : m.getPrefix();
        } catch (Throwable t) { return ""; }
    }

    @Override
    public String suffix(UUID id) {
        try {
            User u = user(id);
            if (u == null) return "";
            CachedMetaData m = u.getCachedData().getMetaData();
            return m.getSuffix() == null ? "" : m.getSuffix();
        } catch (Throwable t) { return ""; }
    }

    @Override
    public String group(UUID id) {
        try {
            User u = user(id);
            return u == null ? "" : u.getPrimaryGroup();
        } catch (Throwable t) { return ""; }
    }

    @Override
    public int weight(UUID id) {
        try {
            User u = user(id);
            if (u == null) return 0;
            Group g = lp.getGroupManager().getGroup(u.getPrimaryGroup());
            return g == null ? 0 : g.getWeight().orElse(0);
        } catch (Throwable t) { return 0; }
    }
}
