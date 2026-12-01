package com.fis.inventory.service.impl;

import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Objects;

/** Tệp sinh trong bộ nhớ (PDF từ mẫu in) đưa qua {@code DocumentService.uploadAndLinkDocument} như tệp tải lên. */
record ByteArrayMultipartFile(String name, byte[] bytes) implements MultipartFile {

    private static final String PDF = "application/pdf";

    ByteArrayMultipartFile {
        bytes = bytes == null ? new byte[0] : bytes;
    }

    @Override
    public String getName() {
        return name;
    }

    @Override
    public String getOriginalFilename() {
        return getName();
    }

    @Override
    public String getContentType() {
        return PDF;
    }

    @Override
    public boolean isEmpty() {
        return bytes.length == 0;
    }

    @Override
    public long getSize() {
        return bytes.length;
    }

    @Override
    public byte[] getBytes() {
        return bytes.clone();
    }

    @Override
    public InputStream getInputStream() {
        return new ByteArrayInputStream(bytes);
    }

    @Override
    public void transferTo(File dest) throws IOException {
        Files.write(dest.toPath(), bytes);
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof ByteArrayMultipartFile other && Objects.equals(name, other.name)
                && Arrays.equals(bytes, other.bytes);
    }

    @Override
    public int hashCode() {
        return 31 * Objects.hashCode(name) + Arrays.hashCode(bytes);
    }

    @Override
    public String toString() {
        return "ByteArrayMultipartFile[name=" + name + ", size=" + bytes.length + "]";
    }
}
