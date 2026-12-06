package io.foliagemc.config;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.spongepowered.configurate.CommentedConfigurationNode;
import org.spongepowered.configurate.ConfigurateException;
import org.spongepowered.configurate.serialize.SerializationException;
import org.spongepowered.configurate.yaml.NodeStyle;
import org.spongepowered.configurate.yaml.YamlConfigurationLoader;

public final class ConfigLoader {
    public static final String VERSION_KEY = "config-version";

    private ConfigLoader() {
    }

    public static FoliageSettings load(final Path directory, final List<ConfigFileSpec> specs, final @Nullable FoliageSettings previous) {
        Objects.requireNonNull(directory, "directory");
        final Map<ConfigKey<?>, Object> values = new HashMap<>();
        final List<String> problems = new ArrayList<>();
        try {
            Files.createDirectories(directory);
        } catch (final IOException exception) {
            problems.add("Cannot create config directory " + directory + ": " + exception.getMessage() + "; using defaults");
            final FoliageSettings defaults = previous == null ? FoliageSettings.defaults(specs) : previous;
            for (final ConfigFileSpec spec : specs) {
                for (final ConfigKey<?> key : spec.keys()) {
                    values.put(key, defaults.get(key));
                }
            }
            return new FoliageSettings(values, problems);
        }
        for (final ConfigFileSpec spec : specs) {
            loadFile(directory.resolve(spec.fileName()), spec, previous, values, problems);
        }
        return new FoliageSettings(values, problems);
    }

    private static void loadFile(final Path file, final ConfigFileSpec spec, final @Nullable FoliageSettings previous,
                                 final Map<ConfigKey<?>, Object> values, final List<String> problems) {
        final YamlConfigurationLoader loader = YamlConfigurationLoader.builder()
            .path(file)
            .nodeStyle(NodeStyle.BLOCK)
            .indent(2)
            .defaultOptions(options -> options.header(header(spec)))
            .build();
        final boolean existed = Files.exists(file);
        final CommentedConfigurationNode root;
        try {
            root = loader.load();
        } catch (final ConfigurateException exception) {
            problems.add("Cannot parse " + spec.fileName() + ": " + exception.getMessage() + "; file left untouched, using " + (previous == null ? "defaults" : "previous values"));
            for (final ConfigKey<?> key : spec.keys()) {
                values.put(key, previous == null ? key.defaultValue() : previous.get(key));
            }
            return;
        }

        boolean changed = !existed;
        boolean writable = true;
        final CommentedConfigurationNode versionNode = root.node(VERSION_KEY);
        final int fileVersion = existed ? versionNode.getInt(1) : spec.version();
        if (fileVersion > spec.version()) {
            problems.add(spec.fileName() + " has config-version " + fileVersion + ", newer than supported " + spec.version() + "; file will not be rewritten");
            writable = false;
        } else if (fileVersion < spec.version()) {
            try {
                for (final Map.Entry<Integer, ConfigMigration> migration : spec.migrations().tailMap(fileVersion + 1).entrySet()) {
                    migration.getValue().migrate(root);
                }
                changed = true;
            } catch (final SerializationException exception) {
                problems.add("Migration of " + spec.fileName() + " from version " + fileVersion + " failed: " + exception.getMessage() + "; file will not be rewritten");
                writable = false;
            }
        }

        for (final ConfigKey<?> key : spec.keys()) {
            final CommentedConfigurationNode node = root.node(key.path().toArray());
            if (node.virtual()) {
                try {
                    node.set(key.defaultValue());
                    changed = true;
                } catch (final SerializationException exception) {
                    problems.add("Cannot write default for " + key.qualifiedName() + ": " + exception.getMessage());
                }
                values.put(key, resolveReload(key, key.defaultValue(), previous, problems));
                continue;
            }
            values.put(key, resolveReload(key, readValue(node, key, problems), previous, problems));
        }

        if (changed && writable) {
            try {
                versionNode.set(spec.version());
                loader.save(root);
            } catch (final ConfigurateException exception) {
                problems.add("Cannot save " + spec.fileName() + ": " + exception.getMessage());
            }
        }
    }

    private static Object readValue(final CommentedConfigurationNode node, final ConfigKey<?> key, final List<String> problems) {
        final Object raw = node.raw();
        try {
            final Object value = node.get(key.type());
            if (value != null && key.isValid(value)) {
                return value;
            }
        } catch (final SerializationException ignored) {
        }
        problems.add("Invalid value '" + raw + "' for " + key.qualifiedName() + " (expected " + key.constraint() + "); using default " + key.defaultValue() + " without changing the file");
        return key.defaultValue();
    }

    private static Object resolveReload(final ConfigKey<?> key, final Object loaded, final @Nullable FoliageSettings previous,
                                        final List<String> problems) {
        if (previous == null || key.reloadPolicy() == ReloadPolicy.HOT) {
            return loaded;
        }
        final Object active = previous.get(key);
        if (!active.equals(loaded)) {
            problems.add(key.qualifiedName() + " changed from " + active + " to " + loaded + "; takes effect after restart");
        }
        return active;
    }

    static String header(final ConfigFileSpec spec) {
        final StringBuilder header = new StringBuilder(spec.header());
        header.append("\n").append(VERSION_KEY).append(": schema version of this file, managed by FoliageMC.");
        for (final ConfigKey<?> key : spec.keys()) {
            header.append("\n\n").append(key.dottedPath()).append(": ").append(describe(key));
        }
        return header.toString();
    }

    static String describe(final ConfigKey<?> key) {
        return key.description() + " Default: " + key.defaultValue() + ". Allowed: " + key.constraint() + ". Reload: "
            + (key.reloadPolicy() == ReloadPolicy.HOT ? "applies on /foliagemc reload" : "requires restart") + ".";
    }
}
