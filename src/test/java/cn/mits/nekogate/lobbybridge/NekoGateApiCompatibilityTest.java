package cn.mits.nekogate.lobbybridge;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class NekoGateApiCompatibilityTest {
    @Test
    void acceptsApiEightAndNewerMinorVersions() {
        assertDoesNotThrow(() -> NekoGateApiCompatibility.requireVersion(1, 8));
        assertDoesNotThrow(() -> NekoGateApiCompatibility.requireVersion(1, 9));
    }

    @Test
    void rejectsOlderOrIncompatibleMajorVersions() {
        assertThrows(IllegalStateException.class, () -> NekoGateApiCompatibility.requireVersion(1, 7));
        assertThrows(IllegalStateException.class, () -> NekoGateApiCompatibility.requireVersion(2, 0));
    }
}
