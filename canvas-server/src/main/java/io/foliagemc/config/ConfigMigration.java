package io.foliagemc.config;

import org.spongepowered.configurate.CommentedConfigurationNode;
import org.spongepowered.configurate.serialize.SerializationException;

@FunctionalInterface
public interface ConfigMigration {
    void migrate(CommentedConfigurationNode root) throws SerializationException;
}
