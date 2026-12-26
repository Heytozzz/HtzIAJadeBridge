package dev.heytozzz.htziajade;

import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Entity;
import org.bukkit.inventory.ItemStack;

import java.lang.reflect.Method;
import java.util.Set;

/** Acceso por reflexión a la API de ItemsAdder, para compilar sin su jar. */
final class ItemsAdderApi {
    private static final String PKG = "dev.lone.itemsadder.api.";

    private final Method ids, stack, displayName, itemStack, block, blockData, entity, entityId;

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
    }

    record CustomBlockInfo(BlockData data, String name, ItemStack item) {}

    @SuppressWarnings("unchecked")
    Set<String> ids() throws ReflectiveOperationException {
        return (Set<String>) ids.invoke(null);
    }

    /** Devuelve null si el ID no es un bloque. */
    CustomBlockInfo block(String id) throws ReflectiveOperationException {
        Object customBlock = block.invoke(null, id);
        if (customBlock == null) return null;
        BlockData data = (BlockData) blockData.invoke(customBlock);
        Object customStack = stack.invoke(null, id);
        if (data == null || customStack == null) return null;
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
