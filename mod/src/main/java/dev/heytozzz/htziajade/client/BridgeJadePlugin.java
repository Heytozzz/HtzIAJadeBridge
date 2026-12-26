package dev.heytozzz.htziajade.client;

import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Interaction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import snownee.jade.api.Accessor;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.EntityAccessor;
import snownee.jade.api.ITooltip;
import snownee.jade.api.IWailaClientRegistration;
import snownee.jade.api.IWailaPlugin;
import snownee.jade.api.JadeIds;
import snownee.jade.api.WailaPlugin;
import snownee.jade.api.config.IPluginConfig;
import snownee.jade.api.config.IWailaConfig;
import snownee.jade.api.theme.IThemeHelper;
import snownee.jade.api.ui.BoxElement;
import snownee.jade.api.ui.JadeUI;

import java.util.Locale;
import java.util.UUID;

@WailaPlugin
public final class BridgeJadePlugin implements IWailaPlugin {
    @Override
    public void registerClient(IWailaClientRegistration registration) {
        registration.addRayTraceCallback((hit, accessor, original) -> targetCustomMob(registration, hit, accessor));
        registration.addTooltipCollectedCallback(BridgeJadePlugin::rename);
    }

    /**
     * Jade ignora entidades invisibles sin armadura, que es como se montan
     * muchos mobs custom. Aquí se vuelven a apuntar usando su hitbox.
     */
    private static Accessor<?> targetCustomMob(IWailaClientRegistration registration,
                                               HitResult hit, Accessor<?> accessor) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null 
                || BridgeData.ENTITIES.isEmpty() && BridgeData.CROPS.isEmpty()) return accessor;
        if (accessor instanceof EntityAccessor target) {
            if (BridgeData.ENTITIES.containsKey(target.getEntity().getUUID())) return accessor;
            // Pieza del modelo de un mob o vehículo: se muestra la entidad completa.
            UUID owner = BridgeData.PARTS.get(target.getEntity().getId());
            if (owner != null) {
                Entity entity = mc.level.getEntity(owner);
                return entity == null ? accessor : target(registration, mc, entity, hit.getLocation());
            }
        }

        Vec3 from = mc.player.getEyePosition(1.0F);
        double reach = Math.max(mc.player.entityInteractionRange() + 1, mc.player.blockInteractionRange());
        Vec3 to = from.add(mc.player.getViewVector(1.0F).scale(reach));
        // Nada que esté detrás de lo que ya se está mirando.
        // La hitbox invisible que ItemsAdder pone sobre los cultivos no cuenta.
        double best = hit.getType() == HitResult.Type.MISS
                || hit instanceof EntityHitResult entityHit && entityHit.getEntity() instanceof Interaction
                ? from.distanceToSqr(to) : from.distanceToSqr(hit.getLocation());
        Entity found = null;
        Vec3 point = null;

        // Muebles sólidos: se mira el barrier, que oculta a la entidad.
        if (hit instanceof BlockHitResult blockHit && hit.getType() == HitResult.Type.BLOCK
                && mc.level.getBlockState(blockHit.getBlockPos()).is(Blocks.BARRIER)) {
            Vec3 center = Vec3.atCenterOf(blockHit.getBlockPos());
            double nearest = 2.5 * 2.5;
            for (Entity entity : mc.level.entitiesForRendering()) {
                BridgeData.EntityInfo info = BridgeData.ENTITIES.get(entity.getUUID());
                if (info == null || !info.furniture()) continue;
                double distance = entity.position().distanceToSqr(center);
                if (distance <= nearest) {
                    nearest = distance;
                    found = entity;
                    point = hit.getLocation();
                }
            }
        }

        if (found == null) {
            for (Entity entity : mc.level.entitiesForRendering()) {
                AABB box = targetBox(entity, from, reach);
                if (box == null) continue;
                Vec3 clip = box.clip(from, to).orElse(null);
                if (clip != null && from.distanceToSqr(clip) <= best) {
                    best = from.distanceToSqr(clip);
                    found = entity;
                    point = clip;
                }
            }
        }
        if (found == null) return accessor;
        return target(registration, mc, found, point);
    }

    private static Accessor<?> target(IWailaClientRegistration registration, Minecraft mc, Entity entity, Vec3 point) {
        return registration.entityAccessor()
                .level(mc.level)
                .player(mc.player)
                .hit(new EntityHitResult(entity, point))
                .entity(entity)
                .build();
    }

    /** Hitbox con la que se apunta a una entidad custom; null si no lo es. */
    private static AABB targetBox(Entity entity, Vec3 from, double reach) {
        if (BridgeData.ENTITIES.containsKey(entity.getUUID())) {
            AABB box = entity.getBoundingBox();
            // Los item_display no tienen hitbox.
            return box.getSize() < 0.1 ? AABB.ofSize(entity.position(), 1, 1, 1) : box;
        }
        // Puede haber cientos de cultivos: primero se descartan los lejanos.
        if (entity.position().distanceToSqr(from) > (reach + 2) * (reach + 2)) return null;
        BridgeData.CropInfo crop = BridgeData.crop(entity);
        if (crop == null) return null;
        // El display de un cultivo está en la esquina de su bloque.
        double x = entity.getBlockX() + 0.5;
        double y = entity.getBlockY();
        double z = entity.getBlockZ() + 0.5;
        return new AABB(x - crop.width() / 2, y, z - crop.length() / 2,
                x + crop.width() / 2, y + crop.height(), z + crop.length() / 2);
    }

    private static void rename(BoxElement root, Accessor<?> accessor) {
        ITooltip tooltip = root.getTooltip();
        if (accessor instanceof BlockAccessor block) {
            BridgeData.BlockInfo info = BridgeData.BLOCKS.get(block.getBlockState());
            if (info == null) return;
            // Oculta instrumento y nota: el noteblock solo sirve de soporte.
            tooltip.remove(JadeIds.MC_NOTE_BLOCK);
            showTools(tooltip, info, block.getPlayer());
            replace(tooltip, info.name(), info.label());
            if (tooltip.getIcon() != null) root.setIcon(JadeUI.item(info.icon()));
        } else if (accessor instanceof EntityAccessor entity) {
            BridgeData.EntityInfo info = BridgeData.entity(entity.getEntity());
            if (info != null) {
                // Quita las líneas propias del armor stand o marco que sirve de base.
                tooltip.remove(JadeIds.MC_ARMOR_STAND);
                tooltip.remove(JadeIds.MC_ITEM_FRAME);
                if (info.icon() != null && tooltip.getIcon() != null) root.setIcon(JadeUI.item(info.icon()));
                replace(tooltip, info.name(), info.label());
                return;
            }
            BridgeData.CropInfo crop = BridgeData.crop(entity.getEntity());
            if (crop == null) return;
            if (IWailaConfig.get().plugin().get(JadeIds.MC_CROP_PROGRESS)) {
                Component growth = crop.growth() < 1
                        ? IThemeHelper.get().info(Math.round(crop.growth() * 100) + "%")
                        : IThemeHelper.get().success(Component.translatable("tooltip.jade.crop_mature"));
                tooltip.add(Math.min(1, tooltip.size()),
                        Component.translatable("tooltip.jade.crop_growth", growth), JadeIds.MC_CROP_PROGRESS);
            }
            if (tooltip.getIcon() != null) root.setIcon(JadeUI.item(crop.icon()));
            replace(tooltip, crop.name(), crop.label());
        }
    }

    /**
     * Cambia la herramienta que Jade deduce del noteblock, tripwire, etc. por
     * las que exige ItemsAdder, con el mismo aspecto y opciones que las de Jade.
     */
    private static void showTools(ITooltip tooltip, BridgeData.BlockInfo info, Player player) {
        tooltip.remove(JadeIds.MC_HARVEST_TOOL);
        IPluginConfig config = IWailaConfig.get().plugin();
        if (info.tools().isEmpty() || tooltip.isEmpty() || !config.get(JadeIds.MC_HARVEST_TOOL)) return;
        if ((player.isCreative() || player.isSpectator()) && !config.get(JadeIds.MC_HARVEST_TOOL_CREATIVE)) return;

        tooltip.append(0, JadeUI.spacer(5, 0).flexGrow(1000).tag(JadeIds.MC_HARVEST_TOOL));
        for (BridgeData.Tool tool : info.tools()) {
            tooltip.append(0, JadeUI.item(tool.icon(), 0.75F).offset(-1, -3).size(10, 0)
                    .narration("").tag(JadeIds.MC_HARVEST_TOOL));
        }
        boolean correct = info.tools().stream().anyMatch(tool -> matches(tool, player.getMainHandItem()));
        Component mark = correct ? IThemeHelper.get().success(Component.literal("✔"))
                : IThemeHelper.get().danger(Component.literal("✕"));
        tooltip.append(0, JadeUI.text(mark).scale(0.75F).size(0, 0).offset(-3, 3)
                .narration("").tag(JadeIds.MC_HARVEST_TOOL));
    }

    /** Mismas reglas que ItemsAdder: un ítem custom solo sirve si se nombra su ID. */
    private static boolean matches(BridgeData.Tool tool, ItemStack held) {
        if (held.isEmpty()) return false;
        CustomData data = held.get(DataComponents.CUSTOM_DATA);
        CompoundTag custom = data == null ? null : data.copyTag().getCompound("itemsadder").orElse(null);
        if (custom != null) {
            return tool.rule().equals(custom.getStringOr("namespace", "") + ":" + custom.getStringOr("id", ""));
        }
        return BuiltInRegistries.ITEM.getKey(held.getItem()).getPath()
                .toUpperCase(Locale.ROOT).contains(tool.rule());
    }

    /**
     * Debe ser el último cambio del tooltip, y el nombre va al final: en Jade,
     * un remove o replace que no encuentra su línea anula el aviso de recalcular
     * el tamaño, y las líneas nuevas no se dibujan bien.
     */
    private static void replace(ITooltip tooltip, Component name, String label) {
        tooltip.replace(JadeIds.CORE_MOD_NAME, IThemeHelper.get().modName(Component.literal(label)));
        tooltip.replace(JadeIds.CORE_OBJECT_NAME, IThemeHelper.get().title(name));
    }
}
