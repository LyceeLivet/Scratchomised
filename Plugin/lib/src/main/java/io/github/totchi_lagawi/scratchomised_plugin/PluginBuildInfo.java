package io.github.totchi_lagawi.scratchomised_plugin;

/**
 * Centralise un identifiant simple de build pour vérifier rapidement que SweetHome3D charge bien
 * la dernière version du plugin (.sh3p).
 */
public final class PluginBuildInfo {
    private PluginBuildInfo() {}

    // Incrémenter/changer cette valeur quand on veut vérifier le chargement du bon .sh3p
    public static final String BUILD_ID = "vars-standard-20260119-01";
}

