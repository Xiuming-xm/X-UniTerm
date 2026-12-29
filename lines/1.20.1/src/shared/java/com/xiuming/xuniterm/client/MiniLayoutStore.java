package com.xiuming.xuniterm.client;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

public final class MiniLayoutStore {
    public static int x = -1;
    public static int y = -1;
    public static int filterX = -1;
    public static int filterY = -1;
    private static boolean loaded;

    private MiniLayoutStore() {}

    public static void load() {
        if (loaded) return;
        loaded = true;
        try {
            final Path dir = UniTermConfig.gameDir();
            if (dir == null) return;
            final Path file = UniTermPaths.configDir(dir).resolve("mini-layout.txt");
            if (!Files.exists(file)) return;
            final List<String> lines = Files.readAllLines(file);
            for (String line : lines) {
                final int eq = line.indexOf('=');
                if (eq <= 0) continue;
                final String k = line.substring(0, eq).trim();
                final String v = line.substring(eq + 1).trim();
                final int n;
                try { n = Integer.parseInt(v); } catch (NumberFormatException e) { continue; }
                switch (k) {
                    case "x" -> x = n;
                    case "y" -> y = n;
                    case "filterX" -> filterX = n;
                    case "filterY" -> filterY = n;
                    default -> { }
                }
            }
        } catch (Throwable ignored) {

        }
    }

    public static void save() {
        try {
            final Path dir = UniTermConfig.gameDir();
            if (dir == null) return;
            final Path folder = UniTermPaths.configDir(dir);
            Files.createDirectories(folder);
            Files.write(folder.resolve("mini-layout.txt"), List.of(
                    "x=" + x, "y=" + y, "filterX=" + filterX, "filterY=" + filterY));
        } catch (Throwable ignored) {

        }
    }

    public static void reset() {
        loaded = true;
        x = -1;
        y = -1;
        filterX = -1;
        filterY = -1;
        save();
    }
}
