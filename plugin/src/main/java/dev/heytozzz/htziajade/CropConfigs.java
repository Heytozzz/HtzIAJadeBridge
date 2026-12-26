package dev.heytozzz.htziajade;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Lee la sección "crops" de los YAML de ItemsAdder. Su API no lista los
 * cultivos, y en el mundo solo existen como item_display que ve cada cliente.
 */
final class CropConfigs {
    private static final Pattern HAS_CROPS = Pattern.compile("(?m)^crops:");

    private CropConfigs() {}

    /** Medidas en bloques. */
    record Hitbox(float width, float height, float length) {}

    record Crop(String namespace, String id, ConfigurationSection config) {
        int maxAge() {
            return Math.clamp(config.getInt("max_age", 7), 0, 127);
        }

        /** Completa con el namespace del archivo los IDs que no lo llevan. */
        String withNamespace(String id) {
            return id.contains(":") ? id : namespace + ":" + id;
        }

        /** Prefijo de los ítems de cada etapa, o null si usa texturas. */
        String stageItemPrefix() {
            String prefix = config.getString("models_by_items.items_id_prefix");
            return prefix == null ? null : withNamespace(prefix);
        }

        /** Modelo que ItemsAdder genera para cada etapa definida con texturas. */
        String stageModel(int age) {
            return namespace + ":ia_auto/" + id + "_" + age;
        }

        /** ID del primer producto que no es la semilla; si no hay, la semilla. */
        String product() {
            String seed = withNamespace(config.getString("seed", ""));
            ConfigurationSection loots = config.getConfigurationSection("loots");
            if (loots != null) {
                for (String key : loots.getKeys(true)) {
                    if (!key.endsWith(".item") || !loots.isString(key)) continue;
                    String item = loots.getString(key);
                    if (!withNamespace(item).equals(seed)) return item;
                }
            }
            return seed;
        }

        /** Mismas reglas que ItemsAdder. */
        Hitbox hitbox(int age) {
            float width = number("default_hitbox.width", 1);
            float height = number("default_hitbox.height", 1);
            float length = number("default_hitbox.length", 1);
            String stage = "hitboxes." + age;
            float step = number("hitbox_auto_height_step", 0);
            if (config.contains(stage)) {
                width = number(stage + ".width", width);
                height = number(stage + ".height", height);
                length = number(stage + ".length", length);
            } else if (step != 0) {
                height = Math.max(0.1F, step * age);
            }
            return new Hitbox(width, height, length);
        }

        private float number(String path, float fallback) {
            return (float) config.getDouble(path, fallback);
        }
    }

    static List<Crop> load(Path itemsAdderFolder, Consumer<String> warning) {
        List<Crop> crops = new ArrayList<>();
        Path contents = itemsAdderFolder.resolve("contents");
        if (!Files.isDirectory(contents)) return crops;
        List<Path> files;
        try (Stream<Path> walk = Files.walk(contents)) {
            files = walk.filter(p -> p.toString().endsWith(".yml") && Files.isRegularFile(p)).sorted().toList();
        } catch (IOException | RuntimeException e) {
            warning.accept("No se pudo leer " + contents + ": " + e);
            return crops;
        }
        for (Path file : files) {
            try {
                String text = new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
                if (!HAS_CROPS.matcher(text).find()) continue;
                YamlConfiguration yaml = new YamlConfiguration();
                yaml.loadFromString(text);
                String namespace = yaml.getString("info.namespace");
                ConfigurationSection section = yaml.getConfigurationSection("crops");
                if (namespace == null || section == null) continue;
                for (String id : section.getKeys(false)) {
                    ConfigurationSection config = section.getConfigurationSection(id);
                    if (config != null) crops.add(new Crop(namespace, id, config));
                }
            } catch (IOException | InvalidConfigurationException e) {
                warning.accept("No se pudieron leer los cultivos de " + file.getFileName() + ": " + e.getMessage());
            }
        }
        return crops;
    }
}
