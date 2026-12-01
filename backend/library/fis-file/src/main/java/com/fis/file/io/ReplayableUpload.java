package com.fis.file.io;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;

/** SDK S3 tự mark với giới hạn nhỏ; nguồn upload phải reset được sau khi đọc toàn bộ để ký request/retry. */
public final class ReplayableUpload implements AutoCloseable {
    private static final int MEMORY_LIMIT = 1024 * 1024;
    private final byte[] bytes;
    private final Path file;
    private final long size;
    private boolean closed;

    private ReplayableUpload(byte[] bytes, Path file, long size) {
        this.bytes = bytes;
        this.file = file;
        this.size = size;
    }

    /** Giới hạn bộ nhớ 1 MiB; tệp lớn dùng đĩa tạm và được xóa khi đóng payload. */
    public static ReplayableUpload buffer(InputStream input) throws IOException {
        try (InputStream source = input) {
            byte[] head = source.readNBytes(MEMORY_LIMIT + 1);
            if (head.length <= MEMORY_LIMIT) return new ReplayableUpload(head, null, head.length);
            Path file = createPrivateTempFile();
            try {
                long size;
                try (var out = Files.newOutputStream(file)) {
                    out.write(head);
                    size = head.length + source.transferTo(out);
                }
                return new ReplayableUpload(null, file, size);
            } catch (IOException | RuntimeException failure) {
                Files.deleteIfExists(file);
                throw failure;
            }
        }
    }

    /**
     * Tệp tạm chỉ chủ tiến trình đọc/ghi: POSIX đặt rõ rw-------; Windows không có quyền POSIX, thư mục tạm
     * mặc định (%LOCALAPPDATA%\Temp) vốn chỉ user hiện tại truy cập.
     */
    private static Path createPrivateTempFile() throws IOException {
        if (FileSystems.getDefault().supportedFileAttributeViews().contains("posix")) {
            return Files.createTempFile("fis-upload-", ".tmp",
                    PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")));
        }
        return Files.createTempFile("fis-upload-", ".tmp");
    }

    public long size() { return size; }

    public InputStream openStream() throws IOException {
        if (closed) throw new IOException("Upload payload is closed");
        if (bytes != null) return new ByteArrayInputStream(bytes);
        return new FileStream(file);
    }

    @Override
    public void close() throws IOException {
        closed = true;
        if (file != null) Files.deleteIfExists(file);
    }

    /** mark không phụ thuộc readLimit; mỗi stream có vị trí riêng, không giữ cả tệp lớn trong RAM. */
    private static final class FileStream extends InputStream {
        private final RandomAccessFile file;
        private long position;
        private long marked;

        FileStream(Path path) throws IOException { file = new RandomAccessFile(path.toFile(), "r"); }
        @Override public int read() throws IOException {
            int value = file.read();
            if (value >= 0) position++;
            return value;
        }
        @Override public int read(byte[] bytes, int offset, int length) throws IOException {
            int count = file.read(bytes, offset, length);
            if (count > 0) position += count;
            return count;
        }
        @Override public long skip(long amount) throws IOException {
            long skipped = Math.clamp(amount, 0L, file.length() - position);
            file.seek(position + skipped);
            position += skipped;
            return skipped;
        }
        @Override public int available() throws IOException { return (int) Math.min(Integer.MAX_VALUE, file.length() - position); }
        @Override public boolean markSupported() { return true; }
        @Override public void mark(int readLimit) { marked = position; }
        @Override public void reset() throws IOException { file.seek(marked); position = marked; }
        @Override public void close() throws IOException { file.close(); }
    }
}
