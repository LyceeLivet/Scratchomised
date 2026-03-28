package io.github.totchi_lagawi.scratchomised_plugin;

import java.util.prefs.Preferences;

/**
 * Stockage persistant des paramètres du plugin (port + interface d'écoute).
 */
public class PluginSettings {
    private static final String PREF_NODE = "io.github.totchi_lagawi.scratchomised_plugin";
    private static final String KEY_BIND_MODE = "server.bindMode"; // "LOCAL" | "ALL"
    private static final String KEY_PORT = "server.port";

    public enum BindMode {
        LOCAL,
        ALL
    }

    private final Preferences _prefs;

    public PluginSettings() {
        this._prefs = Preferences.userRoot().node(PREF_NODE);
    }

    public BindMode getBindMode() {
        String mode = this._prefs.get(KEY_BIND_MODE, BindMode.LOCAL.name());
        try {
            return BindMode.valueOf(mode);
        } catch (IllegalArgumentException ex) {
            return BindMode.LOCAL;
        }
    }

    public void setBindMode(BindMode mode) {
        if (mode == null) mode = BindMode.LOCAL;
        this._prefs.put(KEY_BIND_MODE, mode.name());
        try {
            this._prefs.flush();
        } catch (Exception ignored) {
        }
    }

    public int getPort() {
        int port = this._prefs.getInt(KEY_PORT, 55125);
        if (port < 1 || port > 65535) {
            return 55125;
        }
        return port;
    }

    public void setPort(int port) {
        if (port < 1 || port > 65535) {
            throw new IllegalArgumentException("Invalid port: " + port);
        }
        this._prefs.putInt(KEY_PORT, port);
        try {
            this._prefs.flush();
        } catch (Exception ignored) {
        }
    }

    /**
     * @return host à passer à Jetty. null => toutes interfaces.
     */
    public String getBindHost() {
        return getBindMode() == BindMode.ALL ? null : "127.0.0.1";
    }
}

