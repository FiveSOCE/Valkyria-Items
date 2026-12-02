package com.mira.items;

import org.bukkit.plugin.java.JavaPlugin;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.charset.StandardCharsets;
import java.util.stream.Stream;

final class ValkyriaDataMigration {
    private ValkyriaDataMigration() {}
    static void migrate(JavaPlugin plugin, String legacyName) {
        Path dest = plugin.getDataFolder().toPath().toAbsolutePath().normalize();
        Path parent = dest.getParent();
        if (parent == null) return;
        Path legacy = parent.resolve(legacyName);
        if (!Files.isDirectory(legacy)) return;
        try (Stream<Path> walk = Files.walk(legacy)) {
            for (Path old : walk.filter(Files::isRegularFile).toList()) {
                Path relative = legacy.relativize(old);
                Path target = dest.resolve(relative).normalize();
                if (!target.startsWith(dest)) throw new IOException("Invalid migration path: " + relative);
                Files.createDirectories(target.getParent());
                if (Files.notExists(target)) {
                    Files.copy(old, target, StandardCopyOption.COPY_ATTRIBUTES);
                    if (relative.toString().equals("config.yml")) {
                        String text = Files.readString(target, StandardCharsets.UTF_8);
                        String changed = text.replace("&lMira ", "&lValkyria ");
                        if (!text.equals(changed)) Files.writeString(target, changed, StandardCharsets.UTF_8);
                    }
                }
            }
            plugin.getLogger().info("Legacy " + legacyName + " data migrated where missing; original folder retained.");
        } catch (IOException e) {
            throw new IllegalStateException("Cannot safely migrate " + legacyName + " data; refusing startup", e);
        }
    }
}
