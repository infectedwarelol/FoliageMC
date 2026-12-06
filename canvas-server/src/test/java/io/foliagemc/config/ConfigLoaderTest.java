package io.foliagemc.config;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ConfigLoaderTest {
    private static final String FILE = "test.yml";
    private static final ConfigKey<Integer> LIMIT = ConfigKey.integer(FILE, "section.limit", 10, 1, 100, "Limit.", ReloadPolicy.HOT);
    private static final ConfigKey<Boolean> ENABLED = ConfigKey.bool(FILE, "enabled", false, "Enabled.", ReloadPolicy.RESTART);
    private static final ConfigKey<String> MODE = ConfigKey.choice(FILE, "mode", "off", Set.of("off", "observe"), "Mode.", ReloadPolicy.HOT);

    private static ConfigFileSpec spec(final int version, final TreeMap<Integer, ConfigMigration> migrations) {
        return new ConfigFileSpec(FILE, version, "Test header.", List.of(LIMIT, ENABLED, MODE), migrations);
    }

    @Test
    void writesDefaultsWithDescriptionsOnFirstLoad(@TempDir final Path directory) throws IOException {
        final FoliageSettings settings = ConfigLoader.load(directory, List.of(spec(1, new TreeMap<>())), null);
        assertEquals(10, settings.get(LIMIT));
        assertEquals(false, settings.get(ENABLED));
        assertTrue(settings.problems().isEmpty(), settings.problems().toString());
        final String written = Files.readString(directory.resolve(FILE));
        assertTrue(written.contains("config-version: 1"), written);
        assertTrue(written.contains("limit: 10"), written);
        assertTrue(written.contains("# section.limit: Limit. Default: 10. Allowed: integer from 1 to 100. Reload: applies on /foliagemc reload."), written);
    }

    @Test
    void keepsOwnerValuesAndAddsMissingKeys(@TempDir final Path directory) throws IOException {
        Files.writeString(directory.resolve(FILE), "config-version: 1\nsection:\n  limit: 42\n");
        final FoliageSettings settings = ConfigLoader.load(directory, List.of(spec(1, new TreeMap<>())), null);
        assertEquals(42, settings.get(LIMIT));
        final String written = Files.readString(directory.resolve(FILE));
        assertTrue(written.contains("limit: 42"), written);
        assertTrue(written.contains("enabled: false"), written);
    }

    @Test
    void invalidValueFallsBackToDefaultWithoutRewritingIt(@TempDir final Path directory) throws IOException {
        final String original = "config-version: 1\nsection:\n  limit: 500\nenabled: false\nmode: sideways\n";
        Files.writeString(directory.resolve(FILE), original);
        final FoliageSettings settings = ConfigLoader.load(directory, List.of(spec(1, new TreeMap<>())), null);
        assertEquals(10, settings.get(LIMIT));
        assertEquals("off", settings.get(MODE));
        assertEquals(2, settings.problems().size(), settings.problems().toString());
        assertEquals(original, Files.readString(directory.resolve(FILE)));
    }

    @Test
    void appliesMigrationsInOrder(@TempDir final Path directory) throws IOException {
        Files.writeString(directory.resolve(FILE), "config-version: 1\nold-limit: 7\n");
        final TreeMap<Integer, ConfigMigration> migrations = new TreeMap<>();
        migrations.put(2, root -> {
            root.node("section", "limit").set(root.node("old-limit").getInt());
            root.removeChild("old-limit");
        });
        migrations.put(3, root -> root.node("section", "limit").set(root.node("section", "limit").getInt() * 2));
        final FoliageSettings settings = ConfigLoader.load(directory, List.of(spec(3, migrations)), null);
        assertEquals(14, settings.get(LIMIT));
        final String written = Files.readString(directory.resolve(FILE));
        assertTrue(written.contains("config-version: 3"), written);
        assertFalse(written.contains("old-limit"), written);
    }

    @Test
    void newerFileVersionIsReadButNotRewritten(@TempDir final Path directory) throws IOException {
        final String original = "config-version: 9\nsection:\n  limit: 20\n";
        Files.writeString(directory.resolve(FILE), original);
        final FoliageSettings settings = ConfigLoader.load(directory, List.of(spec(1, new TreeMap<>())), null);
        assertEquals(20, settings.get(LIMIT));
        assertEquals(original, Files.readString(directory.resolve(FILE)));
        assertTrue(settings.problems().stream().anyMatch(problem -> problem.contains("newer")), settings.problems().toString());
    }

    @Test
    void restartOnlyKeysKeepActiveValueOnReload(@TempDir final Path directory) throws IOException {
        final FoliageSettings first = ConfigLoader.load(directory, List.of(spec(1, new TreeMap<>())), null);
        Files.writeString(directory.resolve(FILE), "config-version: 1\nsection:\n  limit: 30\nenabled: true\nmode: observe\n");
        final FoliageSettings reloaded = ConfigLoader.load(directory, List.of(spec(1, new TreeMap<>())), first);
        assertEquals(30, reloaded.get(LIMIT));
        assertEquals("observe", reloaded.get(MODE));
        assertEquals(false, reloaded.get(ENABLED));
        assertTrue(reloaded.problems().stream().anyMatch(problem -> problem.contains("after restart")), reloaded.problems().toString());
    }

    @Test
    void unparsableFileIsLeftUntouched(@TempDir final Path directory) throws IOException {
        final String original = "section: [unclosed\n";
        Files.writeString(directory.resolve(FILE), original);
        final FoliageSettings settings = ConfigLoader.load(directory, List.of(spec(1, new TreeMap<>())), null);
        assertEquals(10, settings.get(LIMIT));
        assertEquals(original, Files.readString(directory.resolve(FILE)));
        assertFalse(settings.problems().isEmpty());
    }

    @Test
    void rejectsInvalidSpecs() {
        assertThrows(IllegalArgumentException.class, () -> ConfigKey.integer(FILE, "x", 0, 1, 2, "Bad default.", ReloadPolicy.HOT));
        assertThrows(IllegalArgumentException.class, () -> new ConfigFileSpec(FILE, 1, "", List.of(LIMIT, LIMIT), new TreeMap<>()));
        final TreeMap<Integer, ConfigMigration> outOfRange = new TreeMap<>();
        outOfRange.put(5, root -> { });
        assertThrows(IllegalArgumentException.class, () -> spec(2, outOfRange));
    }

    @Test
    void foliageConfigSpecsAreValid() {
        assertEquals(9, FoliageConfig.specs().size());
        for (final ConfigFileSpec spec : FoliageConfig.specs()) {
            for (final ConfigKey<?> key : spec.keys()) {
                assertTrue(key.isValid(key.defaultValue()), key.qualifiedName());
            }
        }
    }
}
