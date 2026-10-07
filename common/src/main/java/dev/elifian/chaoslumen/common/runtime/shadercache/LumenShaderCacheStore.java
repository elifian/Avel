package dev.elifian.chaoslumen.common.runtime.shadercache;

import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuProgramBinary;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;
import java.util.zip.CRC32;

public final class LumenShaderCacheStore {
    private static final int MAGIC = 0x4C4D5042;
    private static final int HEADER_BYTES = Integer.BYTES * 3 + Long.BYTES;
    private static final String ENTRY_SUFFIX = ".bin";
    private static final String TEMPORARY_SUFFIX = ".tmp";

    private final Path directory;
    private final long capacityBytes;
    private final long evictionTargetBytes;
    private long totalBytes = -1;

    public LumenShaderCacheStore(Path directory, long capacityBytes, long evictionTargetBytes) {
        this.directory = directory;
        this.capacityBytes = capacityBytes;
        this.evictionTargetBytes = evictionTargetBytes;
    }

    public ChaosGpuProgramBinary read(String key) {
        Path entry = entryPath(key);
        if (!Files.isRegularFile(entry)) {
            return null;
        }
        try {
            ChaosGpuProgramBinary binary = decode(Files.readAllBytes(entry));
            if (binary == null) {
                delete(key);
                return null;
            }
            Files.setLastModifiedTime(entry, FileTime.fromMillis(System.currentTimeMillis()));
            return binary;
        } catch (IOException exception) {
            return null;
        }
    }

    public synchronized void write(String key, ChaosGpuProgramBinary binary) throws IOException {
        Files.createDirectories(this.directory);
        Path entry = entryPath(key);
        Path temporary = this.directory.resolve(key + TEMPORARY_SUFFIX);
        byte[] encoded = encode(binary);
        long replacedBytes = Files.isRegularFile(entry) ? Files.size(entry) : 0;
        Files.write(temporary, encoded);
        Files.move(temporary, entry, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        this.totalBytes = knownTotalBytes() - replacedBytes + encoded.length;
        if (this.totalBytes > this.capacityBytes) {
            evictOldest();
        }
    }

    public synchronized void delete(String key) {
        try {
            Path entry = entryPath(key);
            long size = Files.isRegularFile(entry) ? Files.size(entry) : 0;
            if (Files.deleteIfExists(entry) && this.totalBytes >= 0) {
                this.totalBytes -= size;
            }
        } catch (IOException ignored) {
        }
    }

    static byte[] encode(ChaosGpuProgramBinary binary) {
        byte[] bytes = binary.bytes();
        return ByteBuffer.allocate(HEADER_BYTES + bytes.length)
                .putInt(MAGIC)
                .putInt(binary.format())
                .putInt(bytes.length)
                .putLong(checksum(bytes))
                .put(bytes)
                .array();
    }

    static ChaosGpuProgramBinary decode(byte[] file) {
        if (file.length < HEADER_BYTES) {
            return null;
        }
        ByteBuffer buffer = ByteBuffer.wrap(file);
        int magic = buffer.getInt();
        int format = buffer.getInt();
        int length = buffer.getInt();
        long expectedChecksum = buffer.getLong();
        if (magic != MAGIC || length != file.length - HEADER_BYTES) {
            return null;
        }
        byte[] bytes = new byte[length];
        buffer.get(bytes);
        return checksum(bytes) == expectedChecksum ? new ChaosGpuProgramBinary(format, bytes) : null;
    }

    private static long checksum(byte[] bytes) {
        CRC32 crc = new CRC32();
        crc.update(bytes);
        return crc.getValue();
    }

    private Path entryPath(String key) {
        return this.directory.resolve(key + ENTRY_SUFFIX);
    }

    private long knownTotalBytes() throws IOException {
        if (this.totalBytes < 0) {
            this.totalBytes = 0;
            for (Path entry : entries()) {
                this.totalBytes += Files.size(entry);
            }
        }
        return this.totalBytes;
    }

    private void evictOldest() throws IOException {
        List<Path> oldestFirst = entries();
        oldestFirst.sort(Comparator.comparing(LumenShaderCacheStore::lastModified));
        for (Path entry : oldestFirst) {
            if (this.totalBytes <= this.evictionTargetBytes) {
                return;
            }
            long size = Files.size(entry);
            Files.deleteIfExists(entry);
            this.totalBytes -= size;
        }
    }

    private List<Path> entries() throws IOException {
        if (!Files.isDirectory(this.directory)) {
            return new ArrayList<>();
        }
        try (Stream<Path> files = Files.list(this.directory)) {
            return new ArrayList<>(files.filter(file -> file.getFileName().toString().endsWith(ENTRY_SUFFIX))
                    .toList());
        }
    }

    private static FileTime lastModified(Path entry) {
        try {
            return Files.getLastModifiedTime(entry);
        } catch (IOException exception) {
            return FileTime.fromMillis(0);
        }
    }
}
