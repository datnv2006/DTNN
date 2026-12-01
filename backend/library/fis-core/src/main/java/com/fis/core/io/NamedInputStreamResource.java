package com.fis.core.io;

import org.springframework.core.io.InputStreamResource;

import java.io.InputStream;
import java.util.Objects;

/**
 * InputStreamResource that exposes a filename.
 *
 * @author Phuc Vu Minh
 * @since 08/10/2025
 */
public class NamedInputStreamResource extends InputStreamResource {
    
    private final String filename;
    
    public NamedInputStreamResource(InputStream inputStream, String filename) {
        super(inputStream);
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
        if (!(obj instanceof NamedInputStreamResource other)) {
            return false;
        }
        return super.equals(other) && Objects.equals(this.filename, other.filename);
    }
    
    @Override
    public int hashCode() {
        return Objects.hash(super.hashCode(), filename);
    }
}
