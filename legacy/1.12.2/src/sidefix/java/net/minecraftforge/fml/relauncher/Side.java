package net.minecraftforge.fml.relauncher;

/**
 * Dev-run only. ForgeGradle 5 merges a Side enum with an extra BUKKIT value into the 1.12.2 jar, and Forge's
 * NetworkRegistry then fails on the missing channel map. This copy of Forge's own two-value enum goes first on the
 * runServer classpath. It is never packed into the mod jar.
 */
public enum Side {
    CLIENT,
    SERVER;

    public boolean isServer() {
        return !isClient();
    }

    public boolean isClient() {
        return this == CLIENT;
    }
}
