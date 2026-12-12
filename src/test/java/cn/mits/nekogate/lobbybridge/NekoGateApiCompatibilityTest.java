package cn.mits.nekogate.lobbybridge;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class NekoGateApiCompatibilityTest {
    @Test
    void acceptsApiSixAndNewerMinorVersions() {
        assertDoesNotThrow(() -> NekoGateApiCompatibility.requireVersion(1, 6));
        assertDoesNotThrow(() -> NekoGateApiCompatibility.requireVersion(1, 7));
    }

    @Test
    void rejectsOlderOrIncompatibleMajorVersions() {
        assertThrows(IllegalStateException.class, () -> NekoGateApiCompatibility.requireVersion(1, 5));
        assertThrows(IllegalStateException.class, () -> NekoGateApiCompatibility.requireVersion(2, 0));
    }
}
