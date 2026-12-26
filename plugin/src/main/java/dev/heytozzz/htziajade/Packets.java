package dev.heytozzz.htziajade;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Formato de red. Debe coincidir con BridgeData del mod. */
final class Packets {
    static final String CHANNEL = "htziajade:data";
    private static final int VERSION = 3;
    private static final int BLOCKS = 0;
    private static final int ENTITY = 1;
    private static final int CROPS = 2;
    private static final int CHUNK_BYTES = 20_000;

    private Packets() {}

    @FunctionalInterface
    interface Writer {
        void write(DataOutputStream out) throws IOException;
    }

    private static byte[] bytes(Writer writer) {
        try {
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            writer.write(new DataOutputStream(buffer));
            return buffer.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    static byte[] entry(Writer writer) {
        return bytes(writer);
    }

    /** Divide las entradas en varios mensajes; el primero limpia la caché. */
    static List<byte[]> blocks(List<byte[]> entries) {
        return split(BLOCKS, entries);
    }

    static List<byte[]> crops(List<byte[]> entries) {
        return split(CROPS, entries);
    }

    private static List<byte[]> split(int type, List<byte[]> entries) {
        List<byte[]> messages = new ArrayList<>();
        int from = 0;
        do {
            int to = from;
            int size = 0;
            while (to < entries.size() && (to == from || size + entries.get(to).length <= CHUNK_BYTES)) {
                size += entries.get(to++).length;
            }
            boolean reset = from == 0;
            List<byte[]> part = entries.subList(from, to);
            messages.add(bytes(out -> {
                out.writeByte(VERSION);
                out.writeByte(type);
                out.writeBoolean(reset);
                out.writeInt(part.size());
                for (byte[] e : part) out.write(e);
            }));
            from = to;
        } while (from < entries.size());
        return messages;
    }

    /** appearance es el item del icono, o null si no tiene; parts, los IDs de red de su modelo. */
    static byte[] entity(UUID id, String name, String label, boolean furniture, byte[] appearance, int[] parts) {
        return bytes(out -> {
            out.writeByte(VERSION);
            out.writeByte(ENTITY);
            out.writeLong(id.getMostSignificantBits());
            out.writeLong(id.getLeastSignificantBits());
            out.writeUTF(name);
            out.writeUTF(label);
            out.writeBoolean(furniture);
            out.writeBoolean(appearance != null);
            if (appearance != null) out.write(appearance);
            out.writeInt(parts.length);
            for (int part : parts) out.writeInt(part);
        });
    }
}
