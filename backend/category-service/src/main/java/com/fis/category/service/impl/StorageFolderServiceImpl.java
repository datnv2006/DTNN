package com.fis.category.service.impl;

import com.fis.category.dto.StorageEntryDto;
import com.fis.category.service.StorageFolderService;
import com.fis.file.model.StoredObject;
import com.fis.file.service.FileStorageManager;
import com.fis.file.service.FileStorageService;
import com.fis.file.util.StorageUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.TreeMap;

@Service
@RequiredArgsConstructor
public class StorageFolderServiceImpl implements StorageFolderService {

    private final FileStorageManager storageManager;

    @Override
    public List<StorageEntryDto> listFolders(String bucket, String prefix) {
        String normalizedPrefix = normalizePrefix(prefix);
        FileStorageService storage = storageManager.getDefault();
        String targetBucket = StringUtils.hasText(bucket) ? bucket : storage.getDefaultBucket();
        if (!storage.bucketExists(targetBucket)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Storage bucket not found");
        }
        List<String> keys = storage.list(targetBucket, normalizedPrefix, true, true);

        TreeMap<String, StorageEntryDto> entries = new TreeMap<>();
        for (String key : keys) {
            if (!StringUtils.hasText(key) || !key.startsWith(normalizedPrefix)) {
                continue;
            }

            String relativeKey = key.substring(normalizedPrefix.length());
            if (!StringUtils.hasText(relativeKey)) {
                continue;
            }

            int separator = relativeKey.indexOf('/');
            if (separator < 0) {
                entries.put(key, new StorageEntryDto(relativeKey, key, "file"));
            } else if (separator > 0) {
                String name = relativeKey.substring(0, separator);
                String path = normalizedPrefix + name + "/";
                entries.putIfAbsent(path, new StorageEntryDto(name, path, "folder"));
            }
        }

        return List.copyOf(entries.values());
    }

    @Override
    public StoredObject uploadFile(
            String bucket,
            String folderPath,
            InputStream inputStream,
            String originalFilename,
            String contentType) throws IOException {
        String fileName = normalizeFilename(originalFilename);
        String normalizedFolder = normalizeFolderPath(folderPath);
        FileStorageService storage = storageManager.getDefault();
        String basePath = StringUtils.hasText(normalizedFolder) ? normalizedFolder : "/";
        String fullKey = StorageUtils.baseJoin(basePath, fileName);

        if (storage.exists(bucket, fullKey)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "File already exists: " + fullKey);
        }

        Path tempFile = Files.createTempFile("category-upload-", ".tmp");
        try {
            Files.copy(inputStream, tempFile, StandardCopyOption.REPLACE_EXISTING);
            return storage.uploadFile(bucket, basePath, fileName, tempFile.toString(), contentType);
        } finally {
            Files.deleteIfExists(tempFile);
        }
    }

    private String normalizePrefix(String prefix) {
        if (!StringUtils.hasText(prefix)) {
            return "";
        }
        String value = prefix.trim();
        StringBuilder normalized = new StringBuilder(value.length());
        boolean previousWasSeparator = false;
        for (int i = 0; i < value.length(); i++) {
            char character = value.charAt(i);
            if (character == '\\') {
                character = '/';
            }
            if (character != '/' || !previousWasSeparator) {
                normalized.append(character);
            }
            previousWasSeparator = character == '/';
        }

        int start = 0;
        int end = normalized.length();
        while (start < end && normalized.charAt(start) == '/') {
            start++;
        }
        while (end > start && normalized.charAt(end - 1) == '/') {
            end--;
        }
        return start == end ? "" : normalized.substring(start, end) + "/";
    }

    private String normalizeFolderPath(String folderPath) {
        String normalized = normalizePrefix(folderPath);
        for (String segment : normalized.split("/")) {
            if (".".equals(segment) || "..".equals(segment)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid folder path");
            }
        }
        return normalized;
    }

    private String normalizeFilename(String originalFilename) {
        if (!StringUtils.hasText(originalFilename)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "File name is required");
        }
        String normalized = originalFilename.replace('\\', '/');
        String filename = normalized.substring(normalized.lastIndexOf('/') + 1);
        if (!StringUtils.hasText(filename) || ".".equals(filename) || "..".equals(filename)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid file name");
        }
        return filename;
    }
}
