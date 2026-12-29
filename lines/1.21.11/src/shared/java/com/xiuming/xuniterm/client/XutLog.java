package com.xiuming.xuniterm.client;

public final class XutLog {
    private XutLog() {}

    public static void info(String message) {
        System.out.println("[XUniTerm] " + message);
    }

    public static void warn(String message) {
        System.out.println("[XUniTerm][WARN] " + message);
    }

    public static void debug(String message) {
        if (UniTermConfig.store() != null && UniTermConfig.flag("debug.log")) {
            System.out.println("[XUniTerm][DEBUG] " + message);
        }
    }
}
