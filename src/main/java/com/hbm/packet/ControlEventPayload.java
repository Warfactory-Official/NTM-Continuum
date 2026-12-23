package com.hbm.packet;

import com.hbm.Constants;
import com.hbm.interfaces.IControlReceiver;
import dev.golem.core.Ids;
import dev.golem.core.data.NbtFiles;
import dev.golem.core.data.Tags;
import dev.golem.core.net.GolemCodec;
import dev.golem.core.net.GolemPayload;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * 1.7 {@code NBTControlPacket}: a block position and a control tag for the {@link IControlReceiver} there
 * ({@link HbmPackets#handleControl}). The tag travels gzipped as in 1.7, so an AUTOCAL program several times the
 * 32 KiB packet limit still fits.
 */
public record ControlEventPayload(BlockPos pos, @Nullable CompoundTag data) implements GolemPayload {

    /** Vanilla's serverbound custom payload limit, less the position and the array length. */
    public static final int MAX_COMPRESSED = 32767 - 16;

    public static final GolemCodec<ControlEventPayload> CODEC = GolemCodec.of(ControlEventPayload.class,
            Ids.of(Constants.MOD_ID, "control_event"),
            (payload, buffer) -> {
                buffer.writeBlockPos(payload.pos);
                buffer.writeByteArray(compress(payload.data));
            },
            buffer -> new ControlEventPayload(buffer.readBlockPos(), decompress(buffer.readByteArray(MAX_COMPRESSED))));

    @Override
    public Identifier id() {
        return CODEC.id();
    }

    /** Whether {@code data} can be sent: NBT strings stop at 64 KiB, the packet at {@link #MAX_COMPRESSED}. */
    public static boolean fits(CompoundTag data) {
        for (String key : Tags.keys(data)) {
            // 1.20.1 writes an over-long string as "" instead of failing
            if (data.get(key) instanceof StringTag && modifiedUtf8Length(Tags.getStringOr(data, key, "")) > 65535) return false;
        }
        try {
            return compress(data).length <= MAX_COMPRESSED;
        } catch (RuntimeException exception) {
            return false;
        }
    }

    private static long modifiedUtf8Length(String text) {
        long length = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            length += c >= 0x0001 && c <= 0x007F ? 1 : c <= 0x07FF ? 2 : 3;
        }
        return length;
    }

    public static byte[] compress(@Nullable CompoundTag data) {
        FriendlyByteBuf plain = new FriendlyByteBuf(Unpooled.buffer());
        try {
            plain.writeNbt(data);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            try (GZIPOutputStream gzip = new GZIPOutputStream(out)) {
                plain.getBytes(0, gzip, plain.readableBytes());
            }
            return out.toByteArray();
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        } finally {
            plain.release();
        }
    }

    /** The tag, or null when the bytes are not one or unpack past 1.7's 2 MiB read quota. */
    static @Nullable CompoundTag decompress(byte[] bytes) {
        try (GZIPInputStream gzip = new GZIPInputStream(new ByteArrayInputStream(bytes))) {
            byte[] plain = gzip.readNBytes((int) NbtFiles.DEFAULT_QUOTA + 1);
            if (plain.length > NbtFiles.DEFAULT_QUOTA) return null;
            return new FriendlyByteBuf(Unpooled.wrappedBuffer(plain)).readNbt();
        } catch (IOException | RuntimeException exception) {
            // a malformed packet from a modified client: dropped like any control the receiver refuses
            return null;
        }
    }
}
