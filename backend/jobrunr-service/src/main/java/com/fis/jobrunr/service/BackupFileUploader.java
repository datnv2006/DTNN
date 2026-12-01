package com.fis.jobrunr.service;

import com.fis.file.model.StoredObject;
import com.fis.file.service.FileStorageManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.nio.file.Path;

@Component
@RequiredArgsConstructor
public class BackupFileUploader {

    private final FileStorageManager storageManager;

    public String upload(Path file, String prefix, String fileName) {
        StoredObject stored = storageManager.getDefault().uploadFile(
                null,
                prefix + "/" + fileName,
                file.toAbsolutePath().toString(),
                "application/sql");

        if (stored == null || stored.getFullKey() == null || stored.getFullKey().isBlank()) {
            throw new IllegalStateException("Ceph upload returned no object key for " + fileName);
        }
        return stored.getFullKey();
    }
}
