package dev.cullboost;

import net.fabricmc.loader.api.FabricLoader;

import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/** Reads the one setting needed before Minecraft creates its GLFW window. */
public final class OpenGlBootstrapConfig {
    private OpenGlBootstrapConfig() { }

    // Loaded once: Window's constructor calls GLFW window hints many times during startup.
    private static final boolean FORCE_OPEN_GL_46 = readForceOpenGl46();

    public static boolean forceOpenGl46() {
        return FORCE_OPEN_GL_46;
    }

    private static boolean readForceOpenGl46() {
        Path file = FabricLoader.getInstance().getConfigDir().resolve("cullboost.properties");
        if (!Files.isRegularFile(file)) return true;
        Properties properties = new Properties();
        try (Reader reader = Files.newBufferedReader(file)) {
            properties.load(reader);
            return Boolean.parseBoolean(properties.getProperty("forceOpenGl46", "true"));
        } catch (Exception exception) {
            System.err.println("[CullBoost] Could not read early OpenGL setting; keeping OpenGL 4.6 request: "
                    + exception.getMessage());
            return true;
        }
    }

    public static boolean isMacOs() {
        return System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT).contains("mac");
    }
}
