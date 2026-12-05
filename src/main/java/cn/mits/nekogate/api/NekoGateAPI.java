package cn.mits.nekogate.api;

import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Minimal compile-time view of the NekoGate API used by this extension. */
public interface NekoGateAPI {
    Path dataDirectory();
    PlayerService players();
    AuditService audit();
    PermissionService permissions();
    AuthenticationService authentication();

    interface PlayerService { Optional<Player> find(String nameOrUuid); }
    record Player(UUID uuid, String name) { }
    interface AuditService { void log(String eventType, Map<String, ?> fields); }
    interface PermissionService { boolean has(Player player, String permission); }
    interface AuthenticationService { boolean isAuthenticated(Player player); }
}
