package dev.heytozzz.htziajade;

import io.papermc.paper.event.player.PlayerTrackEntityEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerRegisterChannelEvent;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.components.CustomModelDataComponent;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.List;

public final class HtzIAJadeBridge extends JavaPlugin implements Listener {
    private ItemsAdderApi itemsAdder;
    private List<byte[]> blockMessages = List.of();

    @Override
    public void onEnable() {
        saveDefaultConfig();
        try {
            itemsAdder = new ItemsAdderApi();
        } catch (ReflectiveOperationException e) {
            getLogger().severe("API de ItemsAdder incompatible: " + e);
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        getServer().getMessenger().registerOutgoingPluginChannel(this, Packets.CHANNEL);
        getServer().getPluginManager().registerEvents(this, this);
        listenItemsAdderLoad();
        // Por si ItemsAdder ya había cargado antes que este plugin.
        getServer().getScheduler().runTaskLater(this, this::rebuild, 100L);
    }

    /** ItemsAdder carga de forma asíncrona y avisa con este evento. */
    private void listenItemsAdderLoad() {
        try {
            Class<? extends Event> type = Class
                    .forName("dev.lone.itemsadder.api.Events.ItemsAdderLoadDataEvent")
                    .asSubclass(Event.class);
            getServer().getPluginManager().registerEvent(type, this, EventPriority.MONITOR,
                    (listener, event) -> getServer().getScheduler().runTask(this, this::rebuild), this);
        } catch (ClassNotFoundException e) {
            getLogger().warning("No se encontró ItemsAdderLoadDataEvent; usa /htzjade reload tras /iazip.");
        }
    }

    private void rebuild() {
        List<byte[]> entries = new ArrayList<>();
        try {
            for (String id : itemsAdder.ids()) {
                try {
                    var block = itemsAdder.block(id);
                    if (block == null) continue;
                    // Todos los bloques TILE comparten el estado del spawner: no se pueden distinguir.
                    if (block.data().getMaterial() == Material.SPAWNER) continue;
                    entries.add(blockEntry(id, block));
                } catch (Exception e) {
                    getLogger().warning("No se pudo leer el bloque " + id + ": " + e);
                }
            }
        } catch (ReflectiveOperationException e) {
            getLogger().warning("ItemsAdder aún no está listo: " + e);
            return;
        }
        blockMessages = Packets.blocks(entries);
        getLogger().info(entries.size() + " bloques custom preparados.");
        getServer().getOnlinePlayers().forEach(this::sendAll);
    }

    private byte[] blockEntry(String id, ItemsAdderApi.CustomBlockInfo block) {
        ItemMeta meta = block.item().getItemMeta();
        String model = meta != null && meta.hasItemModel() ? meta.getItemModel().toString() : "";
        CustomModelDataComponent cmd = meta != null && meta.hasCustomModelDataComponent()
                ? meta.getCustomModelDataComponent() : null;
        List<Float> floats = cmd == null ? List.of() : cmd.getFloats();
        List<String> strings = cmd == null ? List.of() : cmd.getStrings();
        return Packets.entry(out -> {
            out.writeUTF(block.data().getAsString());
            out.writeUTF(block.name());
            out.writeUTF(label(id));
            out.writeUTF(block.item().getType().getKey().toString());
            out.writeUTF(model);
            out.writeInt(floats.size());
            for (float f : floats) out.writeFloat(f);
            out.writeInt(strings.size());
            for (String s : strings) out.writeUTF(s);
        });
    }

    private String label(String id) {
        String namespace = id.split(":", 2)[0];
        return getConfig().getString("namespaces." + namespace, namespace);
    }

    private boolean listens(Player player) {
        return player.getListeningPluginChannels().contains(Packets.CHANNEL);
    }

    private void sendAll(Player player) {
        if (!listens(player)) return;
        blockMessages.forEach(m -> player.sendPluginMessage(this, Packets.CHANNEL, m));
        World world = player.getWorld();
        for (LivingEntity entity : world.getLivingEntities()) {
            if (entity.getTrackedBy().contains(player)) sendEntity(player, entity);
        }
    }

    private void sendEntity(Player player, Entity entity) {
        if (!player.isOnline() || !entity.isValid() || !listens(player)) return;
        try {
            String id = itemsAdder.entityId(entity);
            if (id == null) return;
            player.sendPluginMessage(this, Packets.CHANNEL,
                    Packets.entity(entity.getUniqueId(), entityName(entity, id), label(id)));
        } catch (ReflectiveOperationException e) {
            getLogger().fine("Entidad ignorada: " + e);
        }
    }

    private String entityName(Entity entity, String id) {
        String configured = getConfig().getString("entities." + id);
        if (configured != null) return configured;
        Component custom = entity.customName();
        if (custom != null) return PlainTextComponentSerializer.plainText().serialize(custom);
        StringBuilder name = new StringBuilder();
        for (String word : id.substring(id.indexOf(':') + 1).split("_")) {
            if (word.isEmpty()) continue;
            if (!name.isEmpty()) name.append(' ');
            name.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
        }
        return name.toString();
    }

    @EventHandler
    public void onChannel(PlayerRegisterChannelEvent event) {
        if (!Packets.CHANNEL.equals(event.getChannel())) return;
        Player player = event.getPlayer();
        getServer().getScheduler().runTaskLater(this, () -> {
            if (player.isOnline()) sendAll(player);
        }, 10L);
    }

    @EventHandler
    public void onTrack(PlayerTrackEntityEvent event) {
        Player player = event.getPlayer();
        Entity entity = event.getEntity();
        if (!(entity instanceof LivingEntity) || !listens(player)) return;
        // Espera a que ItemsAdder termine de convertir la entidad.
        getServer().getScheduler().runTaskLater(this, () -> sendEntity(player, entity), 5L);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length != 1 || !args[0].equalsIgnoreCase("reload")) return false;
        reloadConfig();
        rebuild();
        sender.sendMessage("HtzIAJadeBridge recargado.");
        return true;
    }
}
