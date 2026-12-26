package dev.heytozzz.htziajade.client;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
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
    record BlockInfo(String name, String label, ItemStack icon) {}

    record EntityInfo(String name, String label) {}

    static final Map<BlockState, BlockInfo> BLOCKS = new HashMap<>();
    static final Map<UUID, EntityInfo> ENTITIES = new HashMap<>();

    private BridgeData() {}

    static void clear() {
        BLOCKS.clear();
        ENTITIES.clear();
    }

    static void read(byte[] data) {
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(data))) {
            if (in.readByte() != 1) return; // versión de protocolo
            switch (in.readByte()) {
                case 0 -> readBlocks(in);
                case 1 -> {
                    UUID id = new UUID(in.readLong(), in.readLong());
                    ENTITIES.put(id, new EntityInfo(in.readUTF(), in.readUTF()));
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
            String name = in.readUTF();
            String label = in.readUTF();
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
}
