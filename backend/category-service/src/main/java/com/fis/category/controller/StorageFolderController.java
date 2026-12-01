package com.fis.category.controller;

import com.fis.category.dto.StorageEntryDto;
import com.fis.category.service.StorageFolderService;
import com.fis.core.http.ResponseBuilder;
import com.fis.file.model.StoredObject;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/storage-folders")
@Tag(name = "File Storage", description = "Browse folders and files in the shared object storage.")
public class StorageFolderController {

    private final StorageFolderService storageFolderService;

    @GetMapping("/folders")
    @Operation(
            summary = "List folders and files under a storage prefix",
            description = "Returns immediate child folders and files under the requested prefix. " +
                    "Folder entries have type 'folder'; file entries have type 'file' and path contains the object key."
    )
    public ResponseEntity<Object> listFolders(
            @Parameter(description = "Target bucket. If omitted, the default storage bucket is used.")
            @RequestParam(name = "bucket", required = false) String bucket,
            @Parameter(description = "Folder prefix to explore. Empty means the bucket root.")
            @RequestParam(name = "prefix", required = false, defaultValue = "") String prefix) {
        List<StorageEntryDto> entries = storageFolderService.listFolders(bucket, prefix);
        return ResponseBuilder.ok(entries);
    }

    @PostMapping(value = "/folders/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(
            summary = "Upload a file to the current folder without renaming",
            description = "Stores the file using its original filename. Returns HTTP 409 if that key already exists."
    )
    public ResponseEntity<Object> uploadFile(
            @Parameter(description = "Target bucket. If omitted, the default storage bucket is used.")
            @RequestParam(name = "bucket", required = false) String bucket,
            @Parameter(description = "Folder path currently being viewed.")
            @RequestParam(name = "folderPath", required = false) String folderPath,
            @RequestPart("file") MultipartFile file) throws IOException {
        StoredObject stored;
        try (InputStream inputStream = file.getInputStream()) {
            stored = storageFolderService.uploadFile(
                    bucket,
                    folderPath,
                    inputStream,
                    file.getOriginalFilename(),
                    file.getContentType());
        }
        return ResponseBuilder.ok(stored);
    }
}
