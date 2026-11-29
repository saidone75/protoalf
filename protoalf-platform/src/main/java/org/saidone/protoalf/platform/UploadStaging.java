package org.saidone.protoalf.platform;

import com.google.protobuf.ByteString;
import io.grpc.Status;
import lombok.extern.slf4j.Slf4j;
import lombok.val;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Owns bounded, repeatable upload sources. Quotas cover staging only, not the repository content store. */
@Slf4j
final class UploadStaging implements AutoCloseable {

    private final long threshold, memoryLimit, temporaryLimit;
    private final int concurrency;
    private final Path directory;
    private final Set<Stage> active = new HashSet<>();
    private long memoryBytes, temporaryBytes;
    private boolean closed;

    UploadStaging() {
        this(1048576, 16777216, 8589934592L, 8, "");
    }

    UploadStaging(long threshold, long memoryLimit, long temporaryLimit, int concurrency, String directory) {
        if (threshold < 0 || memoryLimit < 0 || temporaryLimit < 1 || concurrency < 1)
            throw new IllegalArgumentException("Upload limits must be non-negative, with positive temporary capacity and concurrency");
        this.threshold = threshold;
        this.memoryLimit = memoryLimit;
        this.temporaryLimit = temporaryLimit;
        this.concurrency = concurrency;
        this.directory = directory.isBlank() ? null : Path.of(directory);
    }

    synchronized Stage create() {
        if (closed)
            throw Status.UNAVAILABLE.withDescription("Upload service is stopping").asRuntimeException();
        if (active.size() >= concurrency)
            throw Status.RESOURCE_EXHAUSTED.withDescription("Too many active uploads").asRuntimeException();
        val stage = new Stage();
        active.add(stage);
        return stage;
    }

    private synchronized boolean reserveMemory(int bytes) {
        if (bytes > memoryLimit - memoryBytes)
            return false;
        memoryBytes += bytes;
        return true;
    }

    private synchronized void reserveTemporary(long bytes) {
        if (bytes > temporaryLimit - temporaryBytes)
            throw Status.RESOURCE_EXHAUSTED.withDescription("Upload temporary storage limit exceeded").asRuntimeException();
        temporaryBytes += bytes;
    }

    private synchronized void releaseMemory(long bytes) {
        memoryBytes -= bytes;
    }

    @Override public void close() {
        List<Stage> stages;
        synchronized (this) {
            closed = true;
            stages = new ArrayList<>(active);
        }
        stages.forEach(Stage::close);
    }

    /** Holds either immutable Protobuf chunks or a private spool, retained through all transaction attempts. */
    final class Stage implements NodeWriter.InputSource, AutoCloseable {

        private final List<ByteString> chunks = new ArrayList<>();
        private ByteString content;
        private Path file;
        private OutputStream output;
        private long size, reservedMemory, reservedTemporary;
        private boolean sealed, disposed;

        synchronized void write(ByteString data) throws IOException {
            if (disposed || sealed)
                throw new IOException("Upload staging is not writable");
            if (data.isEmpty())
                return;
            val length = data.size();
            if (file == null && chunks.size() < 1024 && length <= threshold - size && reserveMemory(length)) {
                reservedMemory += length;
                chunks.add(data);
                size += length;
                return;
            }
            // Reserve the entire spilled prefix plus this chunk before touching the filesystem.
            val additional = file == null ? size + length : length;
            reserveTemporary(additional);
            reservedTemporary += additional;
            if (file == null) {
                if (directory != null)
                    Files.createDirectories(directory);
                file = directory == null ? Files.createTempFile("alfresco-upload-", ".tmp")
                        : Files.createTempFile(directory, "alfresco-upload-", ".tmp");
                output = Files.newOutputStream(file);
                for (val chunk : chunks) chunk.writeTo(output);
                chunks.clear();
                releaseMemory(reservedMemory);
                reservedMemory = 0;
            }
            data.writeTo(output);
            size += length;
        }

        /** Closes disk output or forms a repeatably readable immutable snapshot. */
        synchronized void seal() throws IOException {
            if (disposed)
                throw new IOException("Upload staging is closed");
            if (sealed)
                return;
            if (output != null) {
                output.close();
                output = null;
            } else {
                content = ByteString.copyFrom(chunks);
                chunks.clear();
            }
            sealed = true;
        }

        @Override public synchronized InputStream open() throws IOException {
            if (!sealed || disposed)
                throw new IOException("Upload staging must be sealed and open");
            return file == null ? content.newInput() : Files.newInputStream(file);
        }

        @Override public synchronized void close() {
            if (disposed)
                return;
            disposed = true;
            if (output != null) {
                try {
                    output.close();
                } catch (IOException e) {
                    log.warn("Cannot close upload staging output", e);
                }
                output = null;
            }
            boolean deleted = true;
            if (file != null) {
                try {
                    Files.deleteIfExists(file);
                } catch (IOException e) {
                    deleted = false;
                    log.warn("Cannot delete upload staging file {}", file, e);
                }
            }
            chunks.clear();
            content = null;
            synchronized (UploadStaging.this) {
                memoryBytes -= reservedMemory;
                // A failed deletion retains its quota until restart rather than silently overcommitting disk.
                if (deleted)
                    temporaryBytes -= reservedTemporary;
                active.remove(this);
            }
        }
    }
}
