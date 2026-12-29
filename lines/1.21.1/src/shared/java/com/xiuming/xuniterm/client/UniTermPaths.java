package com.xiuming.xuniterm.client;

import java.nio.file.Path;

public final class UniTermPaths {
    private UniTermPaths() {}

    public static Path configDir(Path gameDir) {
        return gameDir.resolve("config").resolve("X-UniTerm");
    }

    public static Path worldDir(Path gameDir) {
        return configDir(gameDir).resolve("world");
    }
}
