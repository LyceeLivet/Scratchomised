package io.github.totchi_lagawi.scratchomised_plugin;

import java.util.NoSuchElementException;

/**
 * A class holding a translation, used to type-safely parse the YAML
 * representation of a translation
 */
public class Translation {
    public String name;
    public String log_prefix;
    public Menus menus;
    public Errors errors;
    public DebugWindow debug_window;
    public Export export;
    public Settings settings;

    public static class Menus {
        public MenuServer server;
        public String export;
        public String settings;

        public static class MenuServer {
            public String start;
            public String stop;
        }
    }

    public static class Errors {
        public String error;
        public ServerErrors server;

        public static class ServerErrors {
            public String socket_binding;
            public String null_server;
        }
    }

    public static class DebugWindow {
        public String title;
        public String status;
        public String status_running;
        public String status_stopped;
        public String clear;
    }

    public static class Export {
        public String no_objects;
        public String error;
        public String error_title;
        public String success;
        public String success_title;
        public String dialog_title;
        public String dialog_message;
        public String option_block_per_object;
        public String option_list_of_objects;
        public String cancel;
        public String validate;
        public String list_object_list_name;
        public String list_lamp_list_name;
        public String server_address_var_name;
        public String server_port_var_name;
    }

    public static class Settings {
        public String title;
        public BindMode bind_mode;
        public Port port;
        public String restart_prompt;
        public Error error;

        public static class BindMode {
            public String label;
            public String local;
            public String all;
        }

        public static class Port {
            public String label;
        }

        public static class Error {
            public String invalid;
        }
    }

    /**
     * Get a translation from an identifier
     * 
     * @param id the identifier of the translation to get
     * @return the translation
     * @throws NoSuchElementException if the request translation was not found
     * @throws IllegalAccessException if the plugin does not have the right to
     *                                access itself (won't happen)
     */
    public String getTranslation(String id) throws NoSuchElementException, IllegalAccessException {
        try {
            Object object = this;
            for (String field : id.split("\\.")) {
                object = object.getClass().getDeclaredField(field).get(object);
            }
            return (String) object;
        } catch (NoSuchFieldException | ClassCastException ex) {
            throw new NoSuchElementException("The requested translation (" + id + ") was not found");
        }
    }
}