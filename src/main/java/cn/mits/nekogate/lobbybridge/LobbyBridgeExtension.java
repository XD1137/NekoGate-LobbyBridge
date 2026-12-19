package cn.mits.nekogate.lobbybridge;

import cn.mits.nekogate.api.NekoGateAPI;
import cn.mits.nekogate.api.NekoGateExtension;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFilePermission;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.EnumSet;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

public final class LobbyBridgeExtension implements NekoGateExtension {
    private static final String PERMISSION = "loginhall.admintools";
    private static final int MAX_LINE = 4096;
    private final SecureRandom random = new SecureRandom();
    private volatile boolean running;
    private ServerSocket server;
    private Thread acceptThread;
    private ThreadPoolExecutor clients;
    private Path configFile;
    private String token;
    private NekoGateAPI api;
    private NekoGateAPI.Subscription consoleCommandSubscription;

    @Override
    public void onEnable(NekoGateAPI api) throws Exception {
        if (api == null) throw new IllegalArgumentException("NekoGate API is required");
        NekoGateApiCompatibility.verify();
        this.api = api;
        Path directory = api.dataDirectory();
        Files.createDirectories(directory);
        this.configFile = directory.resolve("lobby-bridge.properties");
        byte[] secret = new byte[32];
        this.random.nextBytes(secret);
        this.token = Base64.getUrlEncoder().withoutPadding().encodeToString(secret);

        this.server = new ServerSocket();
        this.server.setReuseAddress(false);
        this.server.bind(new java.net.InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 16);
        this.clients = new ThreadPoolExecutor(0, 4, 30, TimeUnit.SECONDS,
                new ArrayBlockingQueue<>(32), runnable -> {
                    Thread thread = new Thread(runnable, "nekogate-lobby-bridge-client");
                    thread.setDaemon(true);
                    return thread;
                }, new ThreadPoolExecutor.AbortPolicy());
        writeConfig(this.server.getLocalPort(), this.token);
        this.running = true;
        this.acceptThread = new Thread(this::acceptLoop, "nekogate-lobby-bridge");
        this.acceptThread.setDaemon(true);
        this.acceptThread.start();
        this.consoleCommandSubscription = api.consoleCommands().register(
                "lobbybridge", "Show NekoGate LobbyBridge status", context -> {
                    if (context.arguments().isEmpty()
                            || context.arguments().get(0).equalsIgnoreCase("status")) {
                        context.reply("[NekoGate-LobbyBridge] "
                                + (this.running ? "running on 127.0.0.1:" + this.server.getLocalPort() : "stopped"));
                    } else {
                        context.reply("Usage: lobbybridge status");
                    }
                });
        System.out.println("[NekoGate-LobbyBridge] Listening on 127.0.0.1:" + this.server.getLocalPort());
    }

    private void writeConfig(int port, String secret) throws IOException {
        Properties properties = new Properties();
        properties.setProperty("host", "127.0.0.1");
        properties.setProperty("port", Integer.toString(port));
        properties.setProperty("token", secret);
        Path temporary = this.configFile.resolveSibling(this.configFile.getFileName() + ".tmp");
        try (var output = Files.newOutputStream(temporary)) {
            properties.store(output, "Private NekoGate <-> Login-Hall bridge credentials. Do not share.");
        }
        try {
            Files.move(temporary, this.configFile, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException ignored) {
            Files.move(temporary, this.configFile, StandardCopyOption.REPLACE_EXISTING);
        }
        try {
            Set<PosixFilePermission> permissions = EnumSet.of(
                    PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE);
            Files.setPosixFilePermissions(this.configFile, permissions);
        } catch (UnsupportedOperationException ignored) {
            // Windows ACLs are managed by the operating system.
        }
    }

    private void acceptLoop() {
        while (this.running) {
            try {
                Socket socket = this.server.accept();
                if (!socket.getInetAddress().isLoopbackAddress()) {
                    socket.close();
                    continue;
                }
                try {
                    this.clients.execute(() -> handle(socket));
                } catch (RuntimeException rejected) {
                    try { socket.close(); } catch (IOException ignored) { }
                }
            } catch (IOException error) {
                if (this.running) System.err.println("[NekoGate-LobbyBridge] Accept failed: " + error.getMessage());
            }
        }
    }

    private void handle(Socket socket) {
        try (socket;
             BufferedReader reader = new BufferedReader(new java.io.InputStreamReader(
                     socket.getInputStream(), StandardCharsets.UTF_8));
             BufferedWriter writer = new BufferedWriter(new java.io.OutputStreamWriter(
                     socket.getOutputStream(), StandardCharsets.UTF_8))) {
            socket.setSoTimeout(1500);
            String line = reader.readLine();
            boolean allowed = line != null && line.length() <= MAX_LINE && authorize(line);
            writer.write(allowed ? "ALLOW" : "DENY");
            writer.newLine();
            writer.flush();
        } catch (Exception ignored) {
            // Invalid, unauthenticated, or timed-out requests are deliberately silent.
        }
    }

    private boolean authorize(String line) {
        String[] fields = line.split("\\t", -1);
        if (fields.length != 3 || !constantTimeEquals(fields[0], this.token)) return false;
        try {
            String playerName = new String(Base64.getUrlDecoder().decode(fields[1]), StandardCharsets.UTF_8);
            String permission = new String(Base64.getUrlDecoder().decode(fields[2]), StandardCharsets.UTF_8);
            if (playerName.isBlank() || playerName.length() > 64 || !PERMISSION.equals(permission)) return false;
            NekoGateAPI.Player player = this.api.players().find(playerName).orElse(null);
            if (player == null) return false;
            boolean authenticated = this.api.authentication().isAuthenticated(player);
            boolean operator = authenticated && this.api.permissions().has(player, permission);
            this.api.audit().log("lobby_bridge.authorization", Map.of(
                    "player", playerName, "authenticated", authenticated, "authorized", operator));
            return operator;
        } catch (RuntimeException error) {
            return false;
        }
    }

    private static boolean constantTimeEquals(String left, String right) {
        return MessageDigest.isEqual(left.getBytes(StandardCharsets.UTF_8), right.getBytes(StandardCharsets.UTF_8));
    }

    @Override
    public void onDisable() {
        this.running = false;
        NekoGateAPI.Subscription command = this.consoleCommandSubscription;
        this.consoleCommandSubscription = null;
        if (command != null) command.close();
        if (this.server != null) {
            try { this.server.close(); } catch (IOException ignored) { }
        }
        if (this.clients != null) this.clients.shutdownNow();
        if (this.acceptThread != null) this.acceptThread.interrupt();
        if (this.configFile != null) {
            try { Files.deleteIfExists(this.configFile); } catch (IOException ignored) { }
        }
        System.out.println("[NekoGate-LobbyBridge] Stopped.");
    }
}
