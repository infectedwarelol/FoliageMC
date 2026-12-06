package io.foliagemc.config;

import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Predicate;

public record ConfigKey<T>(
    String fileName,
    List<String> path,
    Class<T> type,
    T defaultValue,
    String description,
    Predicate<? super T> validator,
    String constraint,
    ReloadPolicy reloadPolicy
) {
    public ConfigKey {
        Objects.requireNonNull(fileName, "fileName");
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(defaultValue, "defaultValue");
        Objects.requireNonNull(description, "description");
        Objects.requireNonNull(validator, "validator");
        Objects.requireNonNull(constraint, "constraint");
        Objects.requireNonNull(reloadPolicy, "reloadPolicy");
        path = List.copyOf(path);
        if (path.isEmpty()) {
            throw new IllegalArgumentException("Config key path must not be empty");
        }
        if (!validator.test(defaultValue)) {
            throw new IllegalArgumentException("Default value " + defaultValue + " is invalid for " + fileName + ":" + String.join(".", path));
        }
    }

    public String dottedPath() {
        return String.join(".", this.path);
    }

    public String qualifiedName() {
        return this.fileName + ":" + this.dottedPath();
    }

    public boolean isValid(final Object value) {
        return this.type.isInstance(value) && this.validator.test(this.type.cast(value));
    }

    public static ConfigKey<Boolean> bool(final String fileName, final String path, final boolean defaultValue,
                                          final String description, final ReloadPolicy reloadPolicy) {
        return new ConfigKey<>(fileName, split(path), Boolean.class, defaultValue, description, value -> true, "true or false", reloadPolicy);
    }

    public static ConfigKey<Integer> integer(final String fileName, final String path, final int defaultValue, final int min, final int max,
                                             final String description, final ReloadPolicy reloadPolicy) {
        return new ConfigKey<>(fileName, split(path), Integer.class, defaultValue, description,
            value -> value >= min && value <= max, "integer from " + min + " to " + max, reloadPolicy);
    }

    public static ConfigKey<Double> decimal(final String fileName, final String path, final double defaultValue, final double min, final double max,
                                            final String description, final ReloadPolicy reloadPolicy) {
        return new ConfigKey<>(fileName, split(path), Double.class, defaultValue, description,
            value -> !value.isNaN() && value >= min && value <= max, "number from " + min + " to " + max, reloadPolicy);
    }

    public static ConfigKey<String> choice(final String fileName, final String path, final String defaultValue, final Set<String> allowed,
                                           final String description, final ReloadPolicy reloadPolicy) {
        final Set<String> allowedCopy = Set.copyOf(allowed);
        return new ConfigKey<>(fileName, split(path), String.class, defaultValue, description,
            allowedCopy::contains, "one of " + allowedCopy.stream().sorted().toList(), reloadPolicy);
    }

    private static List<String> split(final String dottedPath) {
        return List.of(dottedPath.split("\\."));
    }
}
