package dev.heytozzz.htziajade;

import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Entity;
import org.bukkit.inventory.ItemStack;

import java.lang.reflect.Method;
import java.util.Set;

/** Acceso por reflexión a la API de ItemsAdder, para compilar sin su jar. */
final class ItemsAdderApi {
    private static final String PKG = "dev.lone.itemsadder.api.";

    private final Method ids, stack, displayName, itemStack, block, blockData, entity, entityId,
            isBlock, isFurniture, furniture, furnitureId, furnitureName, furnitureItem;

    ItemsAdderApi() throws ReflectiveOperationException {
        Class<?> customStack = Class.forName(PKG + "CustomStack");
        Class<?> customBlock = Class.forName(PKG + "CustomBlock");
        Class<?> customEntity = Class.forName(PKG + "CustomEntity");
        ids = customStack.getMethod("getNamespacedIdsInRegistry");
        stack = customStack.getMethod("getInstance", String.class);
        displayName = customStack.getMethod("getDisplayName");
        itemStack = customStack.getMethod("getItemStack");
        block = customBlock.getMethod("getInstance", String.class);
        blockData = customBlock.getMethod("getBaseBlockData");
        entity = customEntity.getMethod("byAlreadySpawned", Entity.class);
        entityId = customEntity.getMethod("getNamespacedID");
        isBlock = customStack.getMethod("isBlock");
        isFurniture = customStack.getMethod("isFurniture", ItemStack.class);
        Class<?> customFurniture = Class.forName(PKG + "CustomFurniture");
        furniture = customFurniture.getMethod("byAlreadySpawned", Entity.class);
        furnitureId = customFurniture.getMethod("getNamespacedID");
        furnitureName = customFurniture.getMethod("getDisplayName");
        furnitureItem = customFurniture.getMethod("getItemStack");
    }

    record CustomBlockInfo(BlockData data, String name, ItemStack item) {}

    record FurnitureInfo(String id, String name, ItemStack item) {}

    /** Devuelve null si la entidad no es un mueble. */
    FurnitureInfo furniture(Entity target) throws ReflectiveOperationException {
        Object found = furniture.invoke(null, target);
        if (found == null) return null;
        return new FurnitureInfo((String) furnitureId.invoke(found),
                (String) furnitureName.invoke(found),
                (ItemStack) furnitureItem.invoke(found));
    }

    @SuppressWarnings("unchecked")
    Set<String> ids() throws ReflectiveOperationException {
        return (Set<String>) ids.invoke(null);
    }

    /** Devuelve null si el ID no es un bloque. */
    CustomBlockInfo block(String id) throws ReflectiveOperationException {
        Object customBlock = block.invoke(null, id);
        if (customBlock == null) return null;
        Object customStack = stack.invoke(null, id);
        if (customStack == null || !(boolean) isBlock.invoke(customStack)) return null;
        if ((boolean) isFurniture.invoke(null, (ItemStack) itemStack.invoke(customStack))) return null;
        BlockData data = (BlockData) blockData.invoke(customBlock);
        if (data == null) return null;
        return new CustomBlockInfo(data,
                (String) displayName.invoke(customStack),
                (ItemStack) itemStack.invoke(customStack));
    }

    /** Devuelve null si la entidad no es de ItemsAdder. */
    String entityId(Entity target) throws ReflectiveOperationException {
        Object custom = entity.invoke(null, target);
        return custom == null ? null : (String) entityId.invoke(custom);
    }
}
