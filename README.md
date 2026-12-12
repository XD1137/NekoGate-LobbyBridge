# NekoGate-LobbyBridge

A standalone NekoGate extension that exposes a narrowly scoped, authenticated local authorization endpoint for Login-Hall extensions.

## Compatibility

- NekoGate extension API: 1.6
- Java: 17+
- Loaded from `plugins/NekoGate/extensions/`

## Build

Publish the NekoGate API 1.6.0 artifact to Maven local from the current `Minecraft-Tunnel-Local` checkout:

```sh
gradle -p ../Minecraft-Tunnel-Local :viaproxy-plugin:publishToMavenLocal
```

Then build this extension:

```sh
gradle clean build
```

The extension compiles against `cn.mits:nekogate-api:1.6.0`; the host supplies the API at runtime and the API classes are not bundled in this JAR.

## Installation

1. Build with `gradle clean build`.
2. Copy `build/libs/NekoGate-LobbyBridge.jar` to `plugins/NekoGate/extensions/`.
3. Restart ViaProxy/NekoGate.
4. The bridge writes private credentials to `plugins/NekoGate/lobby-bridge.properties`. Do not publish or share this file.
5. Install the separate Login-Hall-AdminTools JAR in `plugins/Login-Hall/extensions/`.

The bridge binds only to `127.0.0.1` on an ephemeral port. A random 256-bit bearer token is written atomically to the private properties file. Requests are bounded, authenticated with a constant-time token comparison, and rejected by default. The credentials are ephemeral: a fresh token and port are generated on each enable, and the properties file is deleted on disable. After a normal restart, the bridge writes a new file automatically; do not copy or cache the old token.

## Authorization

The bridge answers only the `loginhall.admintools` permission check. It requires both:
- an active NekoGate authenticated session; and
- the requested NekoGate permission.

NekoGate's existing `op <player>` / `deop <player>` actions grant/revoke `*`, so no second operator database is introduced. Permission is checked live for every privileged command; revocation takes effect immediately.

If the bridge is unavailable, malformed, or unauthenticated, the caller must fail closed. The endpoint is not exposed to player clients and has no command execution surface.

## Wire protocol

One UTF-8 line per TCP connection:

`<token>\t<base64url(player-name)>\t<base64url(permission)>\n`

Only `loginhall.admintools` is accepted. The response is `ALLOW` or `DENY`.
