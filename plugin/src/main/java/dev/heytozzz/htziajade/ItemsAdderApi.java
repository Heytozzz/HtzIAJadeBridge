package dev.heytozzz.htziajade;

import org.bukkit.block.data.BlockData;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Entity;
import org.bukkit.inventory.ItemStack;

import java.lang.reflect.Method;
import java.util.Collection;
import java.util.List;
import java.util.Set;

/** Acceso por reflexión a la API de ItemsAdder, para compilar sin su jar. */
final class ItemsAdderApi {
    private static final String PKG = "dev.lone.itemsadder.api.";

    private final Method ids, stack, displayName, itemStack, blockData, entity, entityId,
            furniture, furnitureId, furnitureName, furnitureItem,
            config, bones, boneId;

    ItemsAdderApi() throws ReflectiveOperationException {
        Class<?> customStack = Class.forName(PKG + "CustomStack");
        Class<?> customBlock = Class.forName(PKG + "CustomBlock");
        Class<?> customEntity = Class.forName(PKG + "CustomEntity");
        ids = customStack.getMethod("getNamespacedIdsInRegistry");
        stack = customStack.getMethod("getInstance", String.class);
        displayName = customStack.getMethod("getDisplayName");
        itemStack = customStack.getMethod("getItemStack");
        blockData = customBlock.getMethod("getBaseBlockData", String.class);
        entity = customEntity.getMethod("byAlreadySpawned", Entity.class);
        entityId = customEntity.getMethod("getNamespacedID");
        bones = customEntity.getMethod("getBones");
        boneId = Class.forName(PKG + "CustomEntity$Bone").getMethod("getId");
        config = customStack.getMethod("getConfigSectionCopy");
        Class<?> customFurniture = Class.forName(PKG + "CustomFurniture");
        furniture = customFurniture.getMethod("byAlreadySpawned", Entity.class);
        furnitureId = customFurniture.getMethod("getNamespacedID");
        furnitureName = customFurniture.getMethod("getDisplayName");
        furnitureItem = customFurniture.getMethod("getItemStack");
    }

    /** tools: herramientas que permite ItemsAdder; vacía si sirve cualquiera. */
    record CustomBlockInfo(BlockData data, String name, ItemStack item, List<String> tools) {}

    record ItemInfo(String name, ItemStack item) {}

    record FurnitureInfo(String id, String name, ItemStack item) {}

    /** Devuelve null si la entidad no es un mueble. */
    FurnitureInfo furniture(Entity target) throws ReflectiveOperationException {
        Object found = furniture.invoke(null, target);
        if (found == null) return null;
        return new FurnitureInfo((String) furnitureId.invoke(found),
                (String) furnitureName.invoke(found),
                (ItemStack) furnitureItem.invoke(found));
    }

    /** Todos los IDs, incluidos ítems y muebles. */
    @SuppressWarnings("unchecked")
    Set<String> ids() throws ReflectiveOperationException {
        return (Set<String>) ids.invoke(null);
    }

    /**
     * Devuelve null si el ID no es un bloque o no tiene un estado propio.
     * No usa CustomBlock.getInstance porque lanza un error con ítems y muebles.
     */
    CustomBlockInfo block(String id) throws ReflectiveOperationException {
        BlockData data = (BlockData) blockData.invoke(null, id);
        if (data == null) return null;
        Object customStack = stack.invoke(null, id);
        if (customStack == null) return null;
        return new CustomBlockInfo(data,
                (String) displayName.invoke(customStack),
                (ItemStack) itemStack.invoke(customStack),
                tools(customStack));
    }

    /** Si la configuración no se puede leer, el bloque se muestra igual, sin herramienta. */
    private List<String> tools(Object customStack) {
        ConfigurationSection item;
        try {
            item = (ConfigurationSection) config.invoke(customStack);
        } catch (ReflectiveOperationException e) {
            return List.of();
        }
        if (item == null) return List.of();
        ConfigurationSection block = item.getConfigurationSection("specific_properties.block");
        if (block == null) block = item.getConfigurationSection("behaviours.block");
        return block == null ? List.of() : block.getStringList("break_tools_whitelist");
    }

    /** Devuelve null si no existe un ítem con ese ID. */
    ItemInfo item(String id) throws ReflectiveOperationException {
        Object customStack = stack.invoke(null, id);
        if (customStack == null) return null;
        return new ItemInfo((String) displayName.invoke(customStack), (ItemStack) itemStack.invoke(customStack));
    }

    /** Devuelve null si la entidad no es de ItemsAdder. */
    String entityId(Entity target) throws ReflectiveOperationException {
        Object custom = entity.invoke(null, target);
        return custom == null ? null : (String) entityId.invoke(custom);
    }

    /**
     * IDs de red de las piezas del modelo (armor stands o displays). Solo las
     * conoce el cliente, y son a lo que apunta Jade en lugar de a la entidad.
     */
    int[] partIds(Entity target) throws ReflectiveOperationException {
        Object custom = entity.invoke(null, target);
        if (custom == null) return new int[0];
        Collection<?> parts = (Collection<?>) bones.invoke(custom);
        int[] ids = new int[parts.size()];
        int i = 0;
        for (Object part : parts) ids[i++] = (int) boneId.invoke(part);
        return ids;
    }
}
