package com.fis.category.service;

import com.fis.category.dto.StorageEntryDto;
import com.fis.file.model.StoredObject;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;

public interface StorageFolderService {
    List<StorageEntryDto> listFolders(String bucket, String prefix);

    StoredObject uploadFile(
            String bucket,
            String folderPath,
            InputStream inputStream,
            String originalFilename,
            String contentType) throws IOException;
}
