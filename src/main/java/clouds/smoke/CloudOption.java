package clouds.smoke;

import java.io.*;
import java.nio.file.*;
import java.util.Properties;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.LoggerFactory;

public enum CloudOption {
    DENSITY("Particle count", 25, 150, 5, 140, "%"),
    SIZE("Particle size", 50, 175, 5, 155, "%"),
    HEIGHT("Cloud height offset", -128, 128, 1, 0, " blocks"),
    OPACITY("Cloud opacity", 25, 100, 5, 100, "%");

    final String label, unit;
    final int min, max, step, initial;
    int current;

    CloudOption(String label, int min, int max, int step, int initial, String unit) {
        this.label = label;
        this.min = min;
        this.max = max;
        this.step = step;
        this.initial = current = initial;
        this.unit = unit;
    }

    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("immersive-clouds.properties");
    static {
        if (Files.isRegularFile(FILE)) {
            Properties properties = new Properties();
            try (Reader reader = Files.newBufferedReader(FILE)) {
                properties.load(reader);
                for (CloudOption option : values()) {
                    String stored = properties.getProperty(option.name());
                    if (stored == null) continue;
                    try {
                        int clamped = Math.max(option.min, Math.min(option.max, Integer.parseInt(stored)));
                        option.current = option.min + Math.round((clamped-option.min)/(float)option.step)*option.step;
                    } catch (NumberFormatException ignored) { }
                }
            } catch (IOException | IllegalArgumentException ex) {
                LoggerFactory.getLogger("Immersive Clouds").warn("Could not load cloud settings", ex);
            }
        }
    }

    static void save() throws IOException {
        Properties properties = new Properties();
        for (CloudOption option : values()) properties.setProperty(option.name(), Integer.toString(option.current));
        Path temp = Files.createTempFile(FILE.getParent(), "immersive-clouds-", ".tmp");
        try {
            try (Writer writer = Files.newBufferedWriter(temp)) { properties.store(writer, "Immersive Clouds"); }
            try { Files.move(temp, FILE, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING); }
            catch (AtomicMoveNotSupportedException ex) { Files.move(temp, FILE, StandardCopyOption.REPLACE_EXISTING); }
        } finally { Files.deleteIfExists(temp); }
    }
}
