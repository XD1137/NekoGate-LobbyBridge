package cn.mits.nekogate.lobbybridge;

import cn.mits.nekogate.api.NekoGateAPI;

/** Runtime compatibility policy for the parent-provided NekoGate API. */
final class NekoGateApiCompatibility {
    private NekoGateApiCompatibility() { }

    static void verify() {
        try {
            requireVersion(
                    NekoGateAPI.class.getField("API_VERSION").getInt(null),
                    NekoGateAPI.class.getField("API_MINOR_VERSION").getInt(null));
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("Could not read the runtime NekoGate API version", error);
        }
    }

    static void requireVersion(int major, int minor) {
        if (major != 1 || minor < 8) {
            throw new IllegalStateException("NekoGate Extension API 1.8 or newer is required; found "
                    + major + "." + minor);
        }
    }
}
