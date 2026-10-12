package gg.drak.openduels.config;

import gg.drak.openduels.OpenDuels;
import gg.drak.thebase.storage.resources.flat.simple.SimpleConfiguration;

/**
 * {@code modes.yml}: one section per mode under {@code modes.<id>}. The registry reads each
 * key with its built-in default, so new modes and keys appear in the file automatically.
 */
public final class ModesConfig extends SimpleConfiguration {
    public ModesConfig(OpenDuels plugin) {
        super("modes.yml", plugin, false);
    }

    @Override
    public void init() {
        // Keys are written by ModeRegistry as it reads each mode.
    }

    public <T> T value(String modeId, String key, T fallback) {
        return getOrSetDefault("modes." + modeId + "." + key, fallback);
    }
}
