package io.foliagemc.config;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class FoliageSettings {
    private final Map<ConfigKey<?>, Object> values;
    private final List<String> problems;

    FoliageSettings(final Map<ConfigKey<?>, Object> values, final List<String> problems) {
        this.values = Map.copyOf(values);
        this.problems = List.copyOf(problems);
    }

    public static FoliageSettings defaults(final List<ConfigFileSpec> specs) {
        final Map<ConfigKey<?>, Object> defaults = new HashMap<>();
        for (final ConfigFileSpec spec : specs) {
            for (final ConfigKey<?> key : spec.keys()) {
                defaults.put(key, key.defaultValue());
            }
        }
        return new FoliageSettings(defaults, List.of());
    }

    public <T> T get(final ConfigKey<T> key) {
        final Object value = this.values.get(key);
        return value == null ? key.defaultValue() : key.type().cast(value);
    }

    public List<String> problems() {
        return this.problems;
    }
}
