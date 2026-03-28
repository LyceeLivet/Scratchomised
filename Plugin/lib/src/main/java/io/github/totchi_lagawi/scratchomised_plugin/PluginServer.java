package io.github.totchi_lagawi.scratchomised_plugin;

import org.eclipse.jetty.server.Server;
import org.eclipse.jetty.server.ServerConnector;
import org.eclipse.jetty.servlet.ServletContextHandler;
import org.eclipse.jetty.servlet.ServletHolder;

import com.eteks.sweethome3d.model.Home;

import com.eteks.sweethome3d.viewcontroller.HomeController;

public class PluginServer implements Runnable {
    private LanguageManager _languageManager;
    private Home _home;
    private int _port;
    private Server _server;
    private PluginServerDebugWindow _debugWindow;
    private HomeController _homeController;
    private String _host;

    /**
     * @param host null => toutes interfaces, sinon ex: "127.0.0.1"
     */
    public PluginServer(String host, int port, LanguageManager languageManager, Home home, PluginServerDebugWindow debugWindow, HomeController homeController) {
        this._languageManager = languageManager;
        this._home = home;
        this._port = port;
        this._host = host;
        this._server = new Server();
        ServerConnector connector = new ServerConnector(this._server);
        connector.setPort(this._port);
        if (this._host != null && !this._host.trim().isEmpty()) {
            connector.setHost(this._host);
        }
        this._server.addConnector(connector);
        this._debugWindow = debugWindow;
        this._homeController = homeController;
    }

    @Override
    public void run() {
        Thread.currentThread().setContextClassLoader(this.getClass().getClassLoader());
        ServletContextHandler contextHandler = new ServletContextHandler(ServletContextHandler.SESSIONS);
        contextHandler.setContextPath("/");
        this._server.setHandler(contextHandler);
        ServletHolder servletHolder = new ServletHolder(
                new PluginServerWebSocketServlet(this._languageManager, this._home, this._debugWindow, this._homeController));
        contextHandler.addServlet(servletHolder, "/");
        try {
            this._server.start();
            if (this._debugWindow != null) {
                String bindInfo = (this._host == null || this._host.trim().isEmpty()) ? "0.0.0.0" : this._host;
                this._debugWindow.setServerStatus(true, bindInfo, this._port);
                this._debugWindow.addLog("Server started on " + bindInfo + ":" + this._port, PluginServerDebugWindow.LogType.INFO);
            }
        } catch (Exception ex) {
            if (this._debugWindow != null) {
                this._debugWindow.addErrorLog("Couldn't start the server", ex);
            } else {
                System.err.println(this._languageManager.getString("log_prefix") + "Couldn't start the server :");
                ex.printStackTrace();
            }
        }
    }

    public void stop() {
        if (this.isRunning()) {
            try {
                this._server.stop();
                if (this._debugWindow != null) {
                    String bindInfo = (this._host == null || this._host.trim().isEmpty()) ? "0.0.0.0" : this._host;
                    this._debugWindow.setServerStatus(false, bindInfo, this._port);
                    this._debugWindow.addLog("Server stopped", PluginServerDebugWindow.LogType.INFO);
                }
            } catch (Exception ex) {
                if (this._debugWindow != null) {
                    this._debugWindow.addErrorLog("Couldn't stop the server", ex);
                } else {
                    System.err.println(this._languageManager.getString("log_prefix") + "Couldn't stop the server :");
                    ex.printStackTrace();
                }
            }
        }
    }

    public boolean isRunning() {
        return this._server.isRunning();
    }

    public int getPort() {
        return this._port;
    }

    public void setPort(int port) {
        this._port = port;
    }

    public String getHost() {
        return this._host;
    }

    public void setHost(String host) {
        this._host = host;
    }
}
