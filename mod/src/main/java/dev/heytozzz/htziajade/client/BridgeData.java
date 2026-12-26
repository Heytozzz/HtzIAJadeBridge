package dev.heytozzz.htziajade.client;

import com.google.gson.JsonParser;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.serialization.JsonOps;
import net.minecraft.locale.Language;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.SlotAccess;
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
    /** rule: ID de ItemsAdder, material o parte de su nombre. */
    record Tool(String rule, ItemStack icon) {}

    /** tools está vacía si sirve cualquier herramienta. */
    record BlockInfo(Component name, String label, ItemStack icon, List<Tool> tools) {}

    /** icon puede ser null en los mobs. */
    record EntityInfo(Component name, String label, ItemStack icon, boolean furniture) {}

    /** growth va de 0 a 1; las medidas son en bloques. */
    record CropInfo(Component name, String label, ItemStack icon, float growth,
                    float width, float height, float length) {}

    static final Map<BlockState, BlockInfo> BLOCKS = new HashMap<>();
    static final Map<UUID, EntityInfo> ENTITIES = new HashMap<>();
    /** ID de red de cada pieza de un modelo -> entidad a la que pertenece. */
    static final Map<Integer, UUID> PARTS = new HashMap<>();
    /** Aspecto del item_display de cada etapa -> cultivo. */
    static final Map<String, CropInfo> CROPS = new HashMap<>();

    private BridgeData() {}

    static void clear() {
        BLOCKS.clear();
        ENTITIES.clear();
        PARTS.clear();
        CROPS.clear();
    }

    /** Datos de la entidad o de la entidad a la que pertenece esa pieza; null si no es custom. */
    static EntityInfo entity(Entity entity) {
        EntityInfo info = ENTITIES.get(entity.getUUID());
        if (info != null) return info;
        UUID owner = PARTS.get(entity.getId());
        return owner == null ? null : ENTITIES.get(owner);
    }

    /** Devuelve null si la entidad no es un cultivo. */
    static CropInfo crop(Entity entity) {
        if (CROPS.isEmpty() || !(entity instanceof Display.ItemDisplay)) return null;
        SlotAccess slot = entity.getSlot(0);
        if (slot == null || slot.get().isEmpty()) return null;
        String signature = signature(slot.get());
        CropInfo info = CROPS.get(signature);
        // De lejos ItemsAdder cambia el modelo por uno plano.
        return info != null ? info : CROPS.get(signature.replace("_billboard#", "#"));
    }

    /** Aspecto de un ítem en una clave. Debe coincidir con el plugin. */
    static String signature(ItemStack item) {
        Identifier model = item.get(DataComponents.ITEM_MODEL);
        CustomModelData data = item.get(DataComponents.CUSTOM_MODEL_DATA);
        return (model != null ? model : BuiltInRegistries.ITEM.getKey(item.getItem())) + "#"
                + (data == null || data.floats().isEmpty() ? "" : data.floats().getFirst());
    }

    static void read(byte[] data) {
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(data))) {
            if (in.readByte() != 3) return; // versión de protocolo
            switch (in.readByte()) {
                case 0 -> readBlocks(in);
                case 1 -> {
                    UUID id = new UUID(in.readLong(), in.readLong());
                    Component name = readName(in);
                    String label = in.readUTF();
                    boolean furniture = in.readBoolean();
                    ItemStack icon = in.readBoolean() ? readIcon(in) : null;
                    ENTITIES.put(id, new EntityInfo(name, label, icon, furniture));
                    PARTS.values().removeIf(id::equals);
                    for (int n = in.readInt(); n > 0; n--) PARTS.put(in.readInt(), id);
                }
                case 2 -> readCrops(in);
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
            List<Tool> tools = new ArrayList<>();
            for (int n = in.readInt(); n > 0; n--) tools.add(new Tool(in.readUTF(), readIcon(in)));
            try {
                BlockState parsed = BlockStateParser
                        .parseForBlock(BuiltInRegistries.BLOCK, state, false)
                        .blockState();
                BLOCKS.put(parsed, new BlockInfo(name, label, icon, tools));
            } catch (CommandSyntaxException e) {
                BridgeClient.LOGGER.warn("Estado de bloque desconocido: {}", state);
            }
        }
    }

    private static void readCrops(DataInputStream in) throws IOException {
        if (in.readBoolean()) CROPS.clear();
        int count = in.readInt();
        for (int i = 0; i < count; i++) {
            Component name = readName(in);
            String label = in.readUTF();
            ItemStack icon = readIcon(in);
            int stages = in.readInt();
            for (int age = 0; age < stages; age++) {
                String model = in.readUTF();
                float growth = stages > 1 ? age / (stages - 1F) : 1;
                CROPS.put(model, new CropInfo(name, label, icon, growth,
                        in.readFloat(), in.readFloat(), in.readFloat()));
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
        return Language.getInstance().has(text) ? Component.translatable(text).withStyle(name.getStyle()) : name;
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
