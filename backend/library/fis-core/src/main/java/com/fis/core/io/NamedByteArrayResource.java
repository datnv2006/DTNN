package com.fis.core.io;

import org.springframework.core.io.ByteArrayResource;

import java.util.Objects;

/**
 * {@link ByteArrayResource} that exposes a filename so Spring composes proper
 * {@code Content-Disposition} with {@code filename=...}.
 *
 * @author Phuc Vu Minh
 * @since 25/09/2025
 */
public class NamedByteArrayResource extends ByteArrayResource {
    
    private final String filename;
    
    public NamedByteArrayResource(final byte[] byteArray, final String filename) {
        super(byteArray);
        this.filename = filename != null ? filename : "file";
    }
    
    @Override
    public String getFilename() {
        return this.filename;
    }
    
    @Override
    public boolean equals(Object obj) {
        if (this == obj) {
            return true;
        }
        if (!(obj instanceof NamedByteArrayResource other)) {
            return false;
        }
        return super.equals(other) && Objects.equals(this.filename, other.filename);
    }
    
    @Override
    public int hashCode() {
        return Objects.hash(super.hashCode(), filename);
    }
}
