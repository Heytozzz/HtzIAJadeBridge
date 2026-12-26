package dev.heytozzz.htziajade.client;

import com.google.gson.JsonParser;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.serialization.JsonOps;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.level.block.state.BlockState;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Caché de lo que envía el plugin. Solo se usa en el hilo del cliente. */
final class BridgeData {
    record BlockInfo(Component name, String label, ItemStack icon) {}

    /** icon es null en los mobs. */
    record EntityInfo(Component name, String label, ItemStack icon) {
        boolean furniture() {
            return icon != null;
        }
    }

    static final Map<BlockState, BlockInfo> BLOCKS = new HashMap<>();
    static final Map<UUID, EntityInfo> ENTITIES = new HashMap<>();

    private BridgeData() {}

    static void clear() {
        BLOCKS.clear();
        ENTITIES.clear();
    }

    static void read(byte[] data) {
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(data))) {
            if (in.readByte() != 2) return; // versión de protocolo
            switch (in.readByte()) {
                case 0 -> readBlocks(in);
                case 1 -> {
                    UUID id = new UUID(in.readLong(), in.readLong());
                    Component name = readName(in);
                    String label = in.readUTF();
                    ItemStack icon = in.readBoolean() ? readIcon(in) : null;
                    ENTITIES.put(id, new EntityInfo(name, label, icon));
                }
                default -> { }
            }
        } catch (IOException | RuntimeException e) {
            BridgeClient.LOGGER.warn("Paquete inválido del servidor", e);
        }
    }

    private static void readBlocks(DataInputStream in) throws IOException {
        if (in.readBoolean()) BLOCKS.clear();
        int count = in.readInt();
        for (int i = 0; i < count; i++) {
            String state = in.readUTF();
            Component name = readName(in);
            String label = in.readUTF();
            ItemStack icon = readIcon(in);
            try {
                BlockState parsed = BlockStateParser
                        .parseForBlock(BuiltInRegistries.BLOCK, state, false)
                        .blockState();
                BLOCKS.put(parsed, new BlockInfo(name, label, icon));
            } catch (CommandSyntaxException e) {
                BridgeClient.LOGGER.warn("Estado de bloque desconocido: {}", state);
            }
        }
    }

    private static Component readName(DataInputStream in) throws IOException {
        Component name = ComponentSerialization.CODEC
                .parse(JsonOps.INSTANCE, JsonParser.parseString(in.readUTF()))
                .result()
                .orElse(Component.literal("?"));
        // Claves escritas como texto plano, sin formato <lang:...>.
        String text = name.getString();
        return I18n.exists(text) ? Component.translatable(text).withStyle(name.getStyle()) : name;
    }

    private static ItemStack readIcon(DataInputStream in) throws IOException {
        String material = in.readUTF();
        String model = in.readUTF();
        List<Float> floats = new ArrayList<>();
        for (int n = in.readInt(); n > 0; n--) floats.add(in.readFloat());
        List<String> strings = new ArrayList<>();
        for (int n = in.readInt(); n > 0; n--) strings.add(in.readUTF());

        ItemStack icon = new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse(material)));
        if (!model.isEmpty()) icon.set(DataComponents.ITEM_MODEL, Identifier.parse(model));
        if (!floats.isEmpty() || !strings.isEmpty()) {
            icon.set(DataComponents.CUSTOM_MODEL_DATA,
                    new CustomModelData(floats, List.of(), strings, List.of()));
        }
        return icon;
    }
}
