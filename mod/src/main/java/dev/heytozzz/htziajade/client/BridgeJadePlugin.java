package dev.heytozzz.htziajade.client;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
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
import snownee.jade.api.theme.IThemeHelper;
import snownee.jade.api.ui.BoxElement;
import snownee.jade.api.ui.JadeUI;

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
        if (mc.level == null || mc.player == null || BridgeData.ENTITIES.isEmpty()) return accessor;
        if (accessor instanceof EntityAccessor target
                && BridgeData.ENTITIES.containsKey(target.getEntity().getUUID())) {
            return accessor;
        }

        Vec3 from = mc.player.getEyePosition(1.0F);
        Vec3 to = from.add(mc.player.getViewVector(1.0F).scale(mc.player.entityInteractionRange() + 1));
        // Nada que esté detrás de lo que ya se está mirando.
        double best = hit.getType() == HitResult.Type.MISS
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
                if (!BridgeData.ENTITIES.containsKey(entity.getUUID())) continue;
                AABB box = entity.getBoundingBox();
                // Los item_display no tienen hitbox.
                if (box.getSize() < 0.1) box = AABB.ofSize(entity.position(), 1, 1, 1);
                Vec3 clip = box.clip(from, to).orElse(null);
                if (clip != null && from.distanceToSqr(clip) <= best) {
                    best = from.distanceToSqr(clip);
                    found = entity;
                    point = clip;
                }
            }
        }
        if (found == null) return accessor;
        return registration.entityAccessor()
                .level(mc.level)
                .player(mc.player)
                .hit(new EntityHitResult(found, point))
                .entity(found)
                .build();
    }

    private static void rename(BoxElement root, Accessor<?> accessor) {
        ITooltip tooltip = root.getTooltip();
        if (accessor instanceof BlockAccessor block) {
            BridgeData.BlockInfo info = BridgeData.BLOCKS.get(block.getBlockState());
            if (info == null) return;
            // Oculta instrumento y nota: el noteblock solo sirve de soporte.
            tooltip.remove(JadeIds.MC_NOTE_BLOCK);
            replace(tooltip, info.name(), info.label());
            if (tooltip.getIcon() != null) root.setIcon(JadeUI.item(info.icon()));
        } else if (accessor instanceof EntityAccessor entity) {
            BridgeData.EntityInfo info = BridgeData.ENTITIES.get(entity.getEntity().getUUID());
            if (info == null) return;
            if (info.furniture()) {
                // Quita las líneas propias del armor stand o marco que sirve de base.
                tooltip.remove(JadeIds.MC_ARMOR_STAND);
                tooltip.remove(JadeIds.MC_ITEM_FRAME);
                if (tooltip.getIcon() != null) root.setIcon(JadeUI.item(info.icon()));
            }
            replace(tooltip, info.name(), info.label());
        }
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
