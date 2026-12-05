package cn.mits.nekogate.api;

/** Entry point for trusted NekoGate extensions. */
public interface NekoGateExtension {
    void onEnable(NekoGateAPI api) throws Exception;
    default void onDisable() throws Exception { }
}
