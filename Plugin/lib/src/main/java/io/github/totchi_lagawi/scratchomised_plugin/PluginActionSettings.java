package io.github.totchi_lagawi.scratchomised_plugin;

import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;

import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JSpinner;
import javax.swing.SpinnerNumberModel;

import com.eteks.sweethome3d.plugin.PluginAction;

public class PluginActionSettings extends PluginAction {
    private final LanguageManager _languageManager;
    private final PluginActionManageServer _serverAction;

    public PluginActionSettings(LanguageManager languageManager, PluginActionManageServer serverAction) {
        this._languageManager = languageManager;
        this._serverAction = serverAction;
        putPropertyValue(Property.NAME, this._languageManager.getString("menus.settings"));
        putPropertyValue(Property.MENU, this._languageManager.getString("name"));
        putPropertyValue(Property.ENABLED, true);
    }

    @Override
    public void execute() {
        PluginSettings settings = this._serverAction.getSettings();

        JPanel panel = new JPanel(new GridBagLayout());
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.gridy = 0;
        c.insets = new Insets(6, 6, 6, 6);
        c.anchor = GridBagConstraints.WEST;

        JLabel bindLabel = new JLabel(this._languageManager.getString("settings.bind_mode.label"));
        panel.add(bindLabel, c);

        c.gridx = 1;
        String localText = this._languageManager.getString("settings.bind_mode.local");
        String allText = this._languageManager.getString("settings.bind_mode.all");
        JComboBox<String> bindCombo = new JComboBox<>(new String[] { localText, allText });
        bindCombo.setSelectedIndex(settings.getBindMode() == PluginSettings.BindMode.ALL ? 1 : 0);
        panel.add(bindCombo, c);

        c.gridx = 0;
        c.gridy = 1;
        JLabel portLabel = new JLabel(this._languageManager.getString("settings.port.label"));
        panel.add(portLabel, c);

        c.gridx = 1;
        int currentPort = settings.getPort();
        JSpinner portSpinner = new JSpinner(new SpinnerNumberModel(currentPort, 1, 65535, 1));
        panel.add(portSpinner, c);

        int result = JOptionPane.showConfirmDialog(
                null,
                panel,
                this._languageManager.getString("settings.title"),
                JOptionPane.OK_CANCEL_OPTION,
                JOptionPane.PLAIN_MESSAGE);

        if (result != JOptionPane.OK_OPTION) {
            return;
        }

        int newPort = ((Number) portSpinner.getValue()).intValue();
        PluginSettings.BindMode newMode = bindCombo.getSelectedIndex() == 1 ? PluginSettings.BindMode.ALL : PluginSettings.BindMode.LOCAL;

        try {
            settings.setPort(newPort);
            settings.setBindMode(newMode);
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(
                    null,
                    this._languageManager.getString("settings.error.invalid") + "\n" + ex.getMessage(),
                    this._languageManager.getString("errors.error"),
                    JOptionPane.ERROR_MESSAGE);
            return;
        }

        // Si le serveur tourne, proposer (ou faire) un redémarrage pour appliquer.
        if (this._serverAction.isServerRunning()) {
            int restart = JOptionPane.showConfirmDialog(
                    null,
                    this._languageManager.getString("settings.restart_prompt"),
                    this._languageManager.getString("settings.title"),
                    JOptionPane.YES_NO_OPTION,
                    JOptionPane.QUESTION_MESSAGE);
            if (restart == JOptionPane.YES_OPTION) {
                this._serverAction.stopServer();
                this._serverAction.startServer();
            }
        }
    }
}

