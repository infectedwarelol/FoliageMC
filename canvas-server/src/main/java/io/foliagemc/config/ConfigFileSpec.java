package io.foliagemc.config;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;

public record ConfigFileSpec(String fileName, int version, String header, List<ConfigKey<?>> keys, SortedMap<Integer, ConfigMigration> migrations) {
    public ConfigFileSpec {
        Objects.requireNonNull(fileName, "fileName");
        Objects.requireNonNull(header, "header");
        if (version < 1) {
            throw new IllegalArgumentException("Config version must be at least 1");
        }
        keys = List.copyOf(keys);
        migrations = new TreeMap<>(migrations);
        final Set<String> seenPaths = new HashSet<>();
        for (final ConfigKey<?> key : keys) {
            if (!key.fileName().equals(fileName)) {
                throw new IllegalArgumentException("Key " + key.qualifiedName() + " does not belong to " + fileName);
            }
            if (!seenPaths.add(key.dottedPath())) {
                throw new IllegalArgumentException("Duplicate key " + key.qualifiedName());
            }
        }
        for (final Map.Entry<Integer, ConfigMigration> migration : migrations.entrySet()) {
            if (migration.getKey() < 2 || migration.getKey() > version) {
                throw new IllegalArgumentException("Migration target " + migration.getKey() + " outside 2.." + version + " in " + fileName);
            }
            Objects.requireNonNull(migration.getValue(), "migration");
        }
    }

    public SortedMap<Integer, ConfigMigration> migrations() {
        return new TreeMap<>(this.migrations);
    }
}
