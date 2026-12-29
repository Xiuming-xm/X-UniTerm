package com.xiuming.xuniterm.client;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import com.xiuming.xcore.config.ConfigStore;
import com.xiuming.xcore.config.JsonConfigStore;
import com.xiuming.xcore.config.ListValue;
import com.xiuming.xcore.config.OptionValue;

public final class UniTermConfig {
    private static JsonConfigStore store;
    private static Path gameDir;
    private static Path configFile;

    private UniTermConfig() {}

    public static synchronized void init(Path dir) {
        gameDir = dir;
        try {
            configFile = UniTermPaths.configDir(dir).resolve("config.json");
            Files.createDirectories(configFile.getParent());
            final JsonConfigStore created = new JsonConfigStore(UniTermSchema.create(), configFile);
            created.load();
            store = created;
            XutLog.info("config loaded: " + configFile);
        } catch (Throwable t) {
            store = null;
            XutLog.warn("config load failed, using defaults: " + t);
        }
    }

    public static ConfigStore store() { return store; }
    public static Path gameDir() { return gameDir; }
    public static Path configFile() { return configFile; }

    public static boolean flag(String id) {
        return store != null && store.get(id).asBoolean();
    }

    public static String str(String id) {
        return store == null ? "" : store.get(id).asString();
    }

    public static int intVal(String id) {
        return store == null ? 0 : store.get(id).asInt();
    }

    public static double dbl(String id) {
        return store == null ? 0.0D : store.get(id).asDouble();
    }

    public static List<String> list(String id) {
        return store == null ? List.of() : store.get(id).asList();
    }

    public static ListValue listValue(String id) {
        return store == null ? ListValue.empty() : store.get(id).asListValue();
    }

    public static int enumIndex(String id) {
        return store == null ? 0 : store.get(id).asEnumIndex();
    }

    public static String enumName(String id, String... names) {
        final int index = enumIndex(id);
        return index >= 0 && index < names.length ? names[index] : names[0];
    }

    public static void setList(String id, List<String> values) {
        if (store == null) return;
        store.set(id, OptionValue.ofStringList(values));
        store.flush();
    }

    public static void setEnum(String id, int index) {
        if (store == null) return;
        store.set(id, OptionValue.ofEnum(index));
        store.flush();
    }

    public static void setBool(String id, boolean value) {
        if (store == null) return;
        store.set(id, OptionValue.ofBoolean(value));
        store.flush();
    }

    public static void setInt(String id, int value) {
        if (store == null) return;
        store.set(id, OptionValue.ofInt(value));
        store.flush();
    }
}
