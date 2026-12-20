package it.vyrex.xstaffchat.config;

import org.yaml.snakeyaml.Yaml;

import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * One YAML file in the plugin folder. Missing keys fall back to the defaults bundled in the jar,
 * so an old config never crashes the plugin after an update.
 */
public final class Config {
    private final File file;
    private final String name;
    private Map<?, ?> user = Collections.emptyMap();
    private Map<?, ?> defaults = Collections.emptyMap();

    public Config(File folder, String name) {
        this.file = new File(folder, name);
        this.name = name;
    }

    public void load() throws Exception {
        File parent = file.getParentFile();
        if (parent != null) parent.mkdirs();
        String def;
        try (InputStream in = Config.class.getClassLoader().getResourceAsStream(name)) {
            if (in == null) throw new IllegalStateException("Missing bundled resource: " + name);
            def = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        if (!file.exists()) Files.writeString(file.toPath(), def, StandardCharsets.UTF_8);
        this.defaults = parse(def);
        this.user = parse(Files.readString(file.toPath(), StandardCharsets.UTF_8));
    }

    private static Map<?, ?> parse(String text) {
        Object o = new Yaml().load(text);
        return o instanceof Map ? (Map<?, ?>) o : Collections.emptyMap();
    }

    private static Object find(Map<?, ?> root, String path) {
        Object cur = root;
        for (String part : path.split("\\.")) {
            if (!(cur instanceof Map)) return null;
            cur = ((Map<?, ?>) cur).get(part);
            if (cur == null) return null;
        }
        return cur;
    }

    private Object raw(String path) {
        Object o = find(user, path);
        return o != null ? o : find(defaults, path);
    }

    public String str(String path) {
        Object o = raw(path);
        return o == null ? "" : String.valueOf(o);
    }

    public boolean bool(String path) {
        Object o = raw(path);
        if (o instanceof Boolean) return (Boolean) o;
        return o != null && Boolean.parseBoolean(String.valueOf(o));
    }

    public int integer(String path) {
        Object o = raw(path);
        if (o instanceof Number) return ((Number) o).intValue();
        try { return o == null ? 0 : Integer.parseInt(String.valueOf(o).trim()); }
        catch (NumberFormatException e) { return 0; }
    }

    public List<String> list(String path) {
        Object o = raw(path);
        List<String> out = new ArrayList<>();
        if (o instanceof List) for (Object e : (List<?>) o) out.add(String.valueOf(e));
        return out;
    }
}
