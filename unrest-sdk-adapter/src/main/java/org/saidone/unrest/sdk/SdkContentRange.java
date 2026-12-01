package org.saidone.unrest.sdk;

import lombok.val;
import org.springframework.http.HttpRange;

import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.util.Objects;

/** A single HTTP byte range backed by the existing pull stream. */
record SdkContentRange(long start, long end) {

    static SdkContentRange parse(String header, long size) {
        if (size <= 0 || header.length() > 128 || header.indexOf(',') >= 0)
            return null;
        try {
            val ranges = HttpRange.parseRanges(header);
            if (ranges.size() != 1)
                return null;
            val range = ranges.get(0);
            val start = range.getRangeStart(size);
            val end = range.getRangeEnd(size);
            return start < 0 || start >= size || end < start || end >= size ? null : new SdkContentRange(start, end);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    long length() {
        return end - start + 1;
    }

    InputStream stream(InputStream source) {
        return new InputStream() {

            private long remaining = length();
            private boolean positioned;

            @Override public int read() throws IOException {
                if (remaining == 0)
                    return -1;
                position();
                val value = source.read();
                consumed(value < 0 ? -1 : 1);
                return value;
            }

            @Override public int read(byte[] bytes, int offset, int count) throws IOException {
                Objects.checkFromIndexSize(offset, count, bytes.length);
                if (count == 0)
                    return 0;
                if (remaining == 0)
                    return -1;
                position();
                val read = source.read(bytes, offset, (int) Math.min(count, remaining));
                consumed(read);
                return read;
            }

            private void position() throws IOException {
                if (!positioned) {
                    source.skipNBytes(start);
                    positioned = true;
                }
            }

            private void consumed(int count) throws IOException {
                if (count < 0)
                    throw new EOFException("Download ended before the requested range");
                remaining -= count;
                if (remaining == 0)
                    source.close();
            }

            @Override public void close() throws IOException {
                source.close();
            }
        };
    }
}
