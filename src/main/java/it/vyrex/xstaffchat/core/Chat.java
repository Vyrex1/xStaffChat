package it.vyrex.xstaffchat.core;

/** The three chat channels. {@code id} is the key used everywhere in the config files. */
public enum Chat {
    STAFF("staffchat", "StaffChat"),
    ADMIN("adminchat", "AdminChat"),
    DONOR("donorchat", "DonorChat");

    public final String id;
    public final String display;

    Chat(String id, String display) {
        this.id = id;
        this.display = display;
    }
}
