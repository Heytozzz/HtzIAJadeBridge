package dev.heytozzz.htziajade.client;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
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
        for (Entity entity : mc.level.entitiesForRendering()) {
            if (!BridgeData.ENTITIES.containsKey(entity.getUUID())) continue;
            Vec3 clip = entity.getBoundingBox().clip(from, to).orElse(null);
            if (clip != null && from.distanceToSqr(clip) <= best) {
                best = from.distanceToSqr(clip);
                found = entity;
                point = clip;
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
            replace(tooltip, info.name(), info.label());
            if (tooltip.getIcon() != null) root.setIcon(JadeUI.item(info.icon()));
        } else if (accessor instanceof EntityAccessor entity) {
            BridgeData.EntityInfo info = BridgeData.ENTITIES.get(entity.getEntity().getUUID());
            if (info != null) replace(tooltip, info.name(), info.label());
        }
    }

    private static void replace(ITooltip tooltip, String name, String label) {
        tooltip.replace(JadeIds.CORE_OBJECT_NAME, IThemeHelper.get().title(Component.literal(name)));
        tooltip.replace(JadeIds.CORE_MOD_NAME, IThemeHelper.get().modName(Component.literal(label)));
    }
}
