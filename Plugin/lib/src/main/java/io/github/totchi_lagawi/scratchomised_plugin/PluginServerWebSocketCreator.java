package io.github.totchi_lagawi.scratchomised_plugin;

import org.eclipse.jetty.websocket.servlet.ServletUpgradeRequest;
import org.eclipse.jetty.websocket.servlet.ServletUpgradeResponse;
import org.eclipse.jetty.websocket.servlet.WebSocketCreator;

import com.eteks.sweethome3d.model.Home;
import com.eteks.sweethome3d.viewcontroller.HomeController;

public class PluginServerWebSocketCreator implements WebSocketCreator {
    private LanguageManager _languageManager;
    private Home _home;
    private PluginServerDebugWindow _debugWindow;
    private HomeController _homeController;

    public PluginServerWebSocketCreator(LanguageManager languageManager, Home home, PluginServerDebugWindow debugWindow, HomeController homeController) {
        this._languageManager = languageManager;
        this._home = home;
        this._debugWindow = debugWindow;
        this._homeController = homeController;
    }

    @Override
    public Object createWebSocket(ServletUpgradeRequest req, ServletUpgradeResponse resp) {
        // Accepter la connexion même sans le protocole "scratchomised" pour plus de compatibilité
        // Le protocole est optionnel
        if (this._debugWindow != null) {
            String protocols = req.getSubProtocols() != null ? String.join(", ", req.getSubProtocols()) : "none";
            this._debugWindow.addLog("WebSocket connection request with protocols: " + protocols, PluginServerDebugWindow.LogType.INFO);
        }
        
        // IMPORTANT: utiliser le Home COURANT (celui affiché dans SH3D) et pas une référence stale.
        Home currentHome = this.getCurrentHome();
        if (this._debugWindow != null) {
            try {
                int n = (currentHome != null && currentHome.getFurniture() != null) ? currentHome.getFurniture().size() : -1;
                this._debugWindow.addLog("Using current Home for WS endpoint: furnitureCount=" + n
                        + " | build=" + PluginBuildInfo.BUILD_ID, PluginServerDebugWindow.LogType.INFO);
            } catch (Exception ignored) {}
        }

        // Accepter la connexion dans tous les cas
        PluginServerWebSocketEndpoint endpoint = new PluginServerWebSocketEndpoint(this._languageManager, currentHome, this._debugWindow, this._homeController);
        
        // Si le protocole "scratchomised" est présent, l'accepter explicitement
        if (req.hasSubProtocol("scratchomised")) {
            resp.setAcceptedSubProtocol("scratchomised");
            if (this._debugWindow != null) {
                this._debugWindow.addLog("Accepted connection with scratchomised protocol", PluginServerDebugWindow.LogType.INFO);
            }
        } else {
            if (this._debugWindow != null) {
                this._debugWindow.addLog("Accepted connection without scratchomised protocol (compatibility mode)", PluginServerDebugWindow.LogType.INFO);
            }
        }
        
        return endpoint;
    }

    /**
     * Récupère le Home courant depuis le HomeController si possible, sinon fallback sur _home.
     * On utilise la réflexion pour éviter d'être dépendant d'une signature spécifique.
     */
    private Home getCurrentHome() {
        // 1) Essayer via HomeController.getHome() (peut être non-public selon versions)
        if (this._homeController != null) {
            try {
                Home h = tryInvokeGetHome(this._homeController);
                if (h != null) return h;
            } catch (Exception ignored) {
                // fallback below
            }
        }
        // 2) Fallback: home capturé au démarrage (peut être stale)
        return this._home;
    }

    private static Home tryInvokeGetHome(Object homeController) {
        if (homeController == null) return null;
        Class<?> c = homeController.getClass();
        while (c != null && c != Object.class) {
            try {
                java.lang.reflect.Method m;
                try {
                    m = c.getMethod("getHome"); // public
                } catch (NoSuchMethodException e) {
                    m = c.getDeclaredMethod("getHome"); // non-public
                    m.setAccessible(true);
                }
                Object o = m.invoke(homeController);
                if (o instanceof Home) return (Home) o;
                return null;
            } catch (NoSuchMethodException e) {
                c = c.getSuperclass();
            } catch (Exception e) {
                return null;
            }
        }
        return null;
    }

}
