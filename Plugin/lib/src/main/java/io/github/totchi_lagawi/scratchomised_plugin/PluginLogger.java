package io.github.totchi_lagawi.scratchomised_plugin;

/**
 * Logger simple : écrit dans la fenêtre debug si disponible, sinon sur stdout/stderr.
 * Permet de logguer depuis des classes qui n'ont pas accès direct à PluginServerDebugWindow
 * (ex: export SB3 / parsing SVG).
 */
public final class PluginLogger {
    private static volatile PluginServerDebugWindow debugWindow;

    private PluginLogger() {}

    public static void setDebugWindow(PluginServerDebugWindow window) {
        debugWindow = window;
    }

    public static void info(String message) {
        PluginServerDebugWindow w = debugWindow;
        if (w != null) {
            w.addLog(message, PluginServerDebugWindow.LogType.INFO);
        } else {
            System.out.println("[Scratchomised] " + message);
        }
    }

    public static void warning(String message) {
        PluginServerDebugWindow w = debugWindow;
        if (w != null) {
            w.addLog(message, PluginServerDebugWindow.LogType.WARNING);
        } else {
            System.out.println("[Scratchomised] " + message);
        }
    }

    public static void error(String message, Throwable t) {
        PluginServerDebugWindow w = debugWindow;
        if (w != null) {
            w.addErrorLog(message, t);
        } else {
            System.err.println("[Scratchomised] " + message);
            if (t != null) {
                t.printStackTrace();
            }
        }
    }
}

