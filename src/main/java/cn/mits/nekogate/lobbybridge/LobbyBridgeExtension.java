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
        System.out.println("[NekoGate-LobbyBridge] Listening on 127.0.0.1:" + this.server.getLocalPort());
    }

    @Override
    public void onDisable() {
        this.running = false;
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
