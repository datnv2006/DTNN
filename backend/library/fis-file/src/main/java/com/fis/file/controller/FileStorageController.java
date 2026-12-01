package com.fis.file.controller;

import com.fis.common.constants.ResponseCode;
import com.fis.core.http.ResponseBuilder;
import com.fis.file.model.ObjectIdentifier;
import com.fis.file.model.StoredObject;
import com.fis.file.service.FileStorageManager;
import com.fis.file.service.FileStorageService;
import com.fis.file.util.ContentTypeUtils;
import com.fis.file.util.FileUploadUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.*;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * @author Phuc Vu Minh
 * @since 10/09/2025
 */
@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("${file.controller.base-path:/file}")
@ConditionalOnProperty(prefix = "file.controller", name = "enabled", havingValue = "true")
@Tag(name = "File Storage", description = "Upload, download, list and presign APIs for S3/MinIO storages.")
public class FileStorageController {
    
    private final FileStorageManager storageManager;
    
    // region Upload
    
    @Operation(
            summary = "Upload a file (auto MIME + policy)",
            description = """
                    Uploads a file using automatic MIME detection (URLConnection → Tika → ext map),
                    validates against allow-lists, sanitizes name and applies naming rules.
                    The final key is built from optional 'group' + optional date path + final file name.
                    """,
            responses = {
                    @ApiResponse(responseCode = ResponseCode.OK, description = "Upload success",
                            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                                    schema = @Schema(implementation = ApiResponseStoredObject.class))),
                    @ApiResponse(responseCode = ResponseCode.BAD_REQUEST, description = "Validation error", content = @Content)
            }
    )
    @PostMapping(value = {"/upload", "/{storageId}/upload"}, consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<Object> upload(
            @Parameter(description = "Storage ID (optional). If omitted, use default.", in = ParameterIn.PATH)
            @PathVariable(name = "storageId", required = false) String storageId,
            @Parameter(description = "Target bucket (optional). If omitted, storage's default bucket is used.")
            @RequestParam(name = "bucket", required = false) String bucket,
            @Parameter(description = "Base path override (optional). If blank, the configured basePath is used.")
            @RequestParam(name = "basePath", required = false) String basePath,
            @Parameter(description = "Optional group path, e.g. 'abc/xyz'. Will be prefixed to the key.")
            @RequestParam(name = "group", required = false) String group,
            @RequestPart("file") MultipartFile file) throws IOException {
        try (InputStream is = file.getInputStream()) {
            long size = file.getSize();
            StoredObject stored = getService(storageId)
                    .putAutoStream(bucket, basePath, group, is, size, file.getOriginalFilename());
            return ResponseBuilder.ok(stored);
        }
    }
    
    @Operation(
            summary = "Upload multiple files (auto MIME + policy)",
            description = """
                    Upload multiple files using automatic MIME detection and upload policy.
                    Each file is streamed to storage (no full in-memory buffering).
                    The final key is built from optional 'group' + optional date path + final file name.
                    """,
            responses = {
                    @ApiResponse(responseCode = ResponseCode.OK, description = "Upload success",
                            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                                    schema = @Schema(implementation = ApiResponseStoredObjectList.class))),
                    @ApiResponse(responseCode = ResponseCode.BAD_REQUEST, description = "Validation error", content = @Content)
            }
    )
    @PostMapping(value = {"/uploads", "/{storageId}/uploads"}, consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<Object> uploadMultiple(
            @Parameter(description = "Storage ID (optional). If omitted, use default.", in = ParameterIn.PATH)
            @PathVariable(name = "storageId", required = false) String storageId,
            @Parameter(description = "Target bucket (optional). If omitted, storage's default bucket is used.")
            @RequestParam(name = "bucket", required = false) String bucket,
            @Parameter(description = "Base path override (optional). If blank, the configured basePath is used.")
            @RequestParam(name = "basePath", required = false) String basePath,
            @Parameter(description = "Optional group path, e.g. 'abc/xyz'. Will be prefixed to each key.")
            @RequestParam(name = "group", required = false) String group,
            @RequestPart("files") List<MultipartFile> files) throws IOException {
        if (files == null || files.isEmpty()) {
            throw new IllegalArgumentException("No files provided.");
        }
        
        FileStorageService service = getService(storageId);
        List<StoredObject> results = new ArrayList<>(files.size());
        
        // Stream each non-empty file to storage (closes stream per file)
        for (MultipartFile file : files) {
            if (file == null || file.isEmpty()) {
                continue;
            }
            
            long size = file.getSize();
            String original = file.getOriginalFilename();
            
            try (InputStream is = file.getInputStream()) {
                StoredObject stored = service.putAutoStream(bucket, basePath, group, is, size, original);
                results.add(stored);
            }
        }
        
        if (results.isEmpty()) {
            throw new IllegalArgumentException("All files are empty.");
        }
        return ResponseBuilder.ok(results);
    }
    
    // endregion
    
    // region Presign
    
    @Operation(
            summary = "Generate a presigned GET URL",
            description = "Returns a temporary URL to download an object directly from S3/MinIO. Supports optional versionId and expiry.",
            responses = {
                    @ApiResponse(
                            responseCode = ResponseCode.OK,
                            description = "URL created",
                            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE)
                    ),
                    @ApiResponse(responseCode = ResponseCode.BAD_REQUEST, description = "Invalid parameters")
            }
    )
    @GetMapping({"/presign-get", "/{storageId}/presign-get"})
    public ResponseEntity<Object> presignGet(
            @Parameter(description = "Storage ID (optional). If omitted, use default.", in = ParameterIn.PATH)
            @PathVariable(name = "storageId", required = false) String storageId,
            @Parameter(description = "Target bucket (optional). If omitted, storage's default bucket is used.")
            @RequestParam(name = "bucket", required = false) String bucket,
            @Parameter(description = "Object key", required = true)
            @RequestParam(name = "key") String key,
            @Parameter(description = "Version ID (optional, if bucket versioning enabled)")
            @RequestParam(name = "versionId", required = false) String versionId,
            @Parameter(description = "Expiry in seconds (optional, default configured expiry)")
            @RequestParam(name = "seconds", required = false) Long seconds) {
        Duration exp = (seconds != null && seconds > 0) ? Duration.ofSeconds(seconds) : null;
        URL url = getService(storageId).presignGet(bucket, key, versionId, exp);
        return ResponseBuilder.ok(Map.of("url", url.toString()));
    }
    
    // endregion
    
    // region Download / View
    
    @Operation(
            summary = "Download an object (binary)",
            description = "Return the object content as a binary stream. Content-Type is detected from bytes/filename.",
            responses = {
                    @ApiResponse(
                            responseCode = ResponseCode.OK,
                            description = "Binary content",
                            content = @Content(mediaType = MediaType.APPLICATION_OCTET_STREAM_VALUE,
                                    schema = @Schema(type = "string", format = "binary"))
                    ),
                    @ApiResponse(responseCode = ResponseCode.NOT_FOUND, description = "Object not found")
            }
    )
    @GetMapping({"/download", "/{storageId}/download"})
    public ResponseEntity<Object> download(
            @Parameter(description = "Storage ID (optional). If omitted, use default.", in = ParameterIn.PATH)
            @PathVariable(name = "storageId", required = false) String storageId,
            @Parameter(description = "Target bucket (optional). If omitted, storage's default bucket is used.")
            @RequestParam(name = "bucket", required = false) String bucket,
            @Parameter(description = "Object key", required = true)
            @RequestParam(name = "key") String key,
            @Parameter(description = "Version ID (optional, if bucket versioning enabled)")
            @RequestParam(name = "versionId", required = false) String versionId,
            @Parameter(description = "true = download, false = inline view", example = "true")
            @RequestParam(name = "attachment", required = false, defaultValue = "true") boolean attachment,
            @Parameter(description = "Override filename (optional)")
            @RequestParam(name = "filename", required = false) String filename) {
        byte[] data = getService(storageId).get(bucket, key, versionId);
        if (data == null) {
            return ResponseBuilder.notFound();
        }
        
        String name = StringUtils.hasText(filename) ? filename : prepareFilename(key);
        String ct = ContentTypeUtils.detect(data, name);
        ContentDisposition cd = ContentDisposition.builder(attachment ? "attachment" : "inline")
                .filename(name, StandardCharsets.UTF_8).build();
        
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, cd.toString())
                .contentType(mediaTypeOrOctet(ct))
                .body(data);
    }
    
    @Operation(
            summary = "View an object inline",
            description = "If the content type is supported (image, PDF, text, JSON, XML), stream inline. Otherwise, fall back to normal download (attachment). Returns 404 if not found.",
            responses = {
                    @ApiResponse(responseCode = ResponseCode.OK, description = "Object streamed inline",
                            content = @Content(mediaType = MediaType.APPLICATION_OCTET_STREAM_VALUE,
                                    schema = @Schema(type = "string", format = "binary"))),
                    @ApiResponse(responseCode = ResponseCode.NOT_FOUND, description = "Object not found")
            }
    )
    @GetMapping({"/view", "/{storageId}/view"})
    public ResponseEntity<Object> view(
            @Parameter(description = "Storage ID (optional). If omitted, use default.", in = ParameterIn.PATH)
            @PathVariable(name = "storageId", required = false) String storageId,
            @Parameter(description = "Target bucket (optional). If omitted, storage's default bucket is used.")
            @RequestParam(name = "bucket", required = false) String bucket,
            @Parameter(description = "Object key", required = true)
            @RequestParam(name = "key") String key,
            @Parameter(description = "Version ID (optional, if bucket versioning enabled)")
            @RequestParam(name = "versionId", required = false) String versionId) {
        FileStorageService storage = getService(storageId);
        byte[] data = storage.get(bucket, key, versionId);
        // Form cũ lưu StoredObject.key thay vì fullKey: thử prefix cấu hình khi không có đối tượng đúng khóa.
        if (data == null) {
            String fullKey = storage.fullKey(null, key);
            if (StringUtils.hasText(fullKey) && !fullKey.equals(key)) {
                data = storage.get(bucket, fullKey, versionId);
            }
        }
        if (data == null) {
            return ResponseBuilder.notFound();
        }
        
        String name = prepareFilename(key);
        String ct = ContentTypeUtils.detect(data, name);
        
        // If inline unsupported -> force download with attachment
        if (!isInlineViewSupported(ct)) {
            ContentDisposition cd = ContentDisposition.attachment()
                    .filename(name, StandardCharsets.UTF_8)
                    .build();
            
            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION, cd.toString())
                    .contentType(mediaTypeOrOctet(ct))
                    .body(data);
        }
        
        return ResponseEntity.ok()
                .contentType(mediaTypeOrOctet(ct))
                .body(data);
    }
    
    // endregion
    
    // region List / Delete / Copy
    
    @Operation(
            summary = "List object keys under a prefix",
            description = "Retrieve a list of object keys under the specified prefix. " +
                    "Supports recursive listing and the option to exclude directory placeholders.",
            responses = {
                    @ApiResponse(
                            responseCode = ResponseCode.OK,
                            description = "List of object keys",
                            content = @Content(
                                    mediaType = MediaType.APPLICATION_JSON_VALUE,
                                    schema = @Schema(implementation = String.class, type = "array")
                            )
                    ),
                    @ApiResponse(
                            responseCode = ResponseCode.NOT_FOUND,
                            description = "Bucket not found or storage ID invalid"
                    )
            }
    )
    @GetMapping({"/list", "/{storageId}/list"})
    public ResponseEntity<Object> list(
            @Parameter(description = "Storage ID (optional). If omitted, use default.", in = ParameterIn.PATH)
            @PathVariable(name = "storageId", required = false) String storageId,
            @Parameter(description = "Target bucket (optional). If omitted, storage's default bucket is used.")
            @RequestParam(name = "bucket", required = false) String bucket,
            @Parameter(description = "Object key prefix. If empty, list all objects in the bucket.")
            @RequestParam(name = "prefix", required = false, defaultValue = "") String prefix,
            @Parameter(description = "true = recursive listing, false = only one level", example = "true")
            @RequestParam(name = "recursive", required = false, defaultValue = "true") boolean recursive,
            @Parameter(description = "true = exclude directory placeholder objects (keys ending with '/')", example = "true")
            @RequestParam(name = "excludeDirectories", required = false, defaultValue = "true") boolean excludeDirectories) {
        return ResponseBuilder.ok(getService(storageId).list(bucket, prefix, recursive, excludeDirectories));
    }
    
    @Operation(
            summary = "List objects under a prefix",
            description = "Retrieve a list of objects under the specified prefix. " +
                    "Each object contains its key and, if versioning is enabled, the associated versionId. " +
                    "Supports recursive listing and the option to exclude directory placeholders.",
            responses = {
                    @ApiResponse(
                            responseCode = ResponseCode.OK,
                            description = "List of object identifiers",
                            content = @Content(
                                    mediaType = MediaType.APPLICATION_JSON_VALUE,
                                    schema = @Schema(implementation = ApiResponseObjectIdentifierList.class)
                            )
                    ),
                    @ApiResponse(
                            responseCode = ResponseCode.NOT_FOUND,
                            description = "Bucket not found or storage ID invalid"
                    )
            }
    )
    @GetMapping({"/list-objects", "/{storageId}/list-objects"})
    public ResponseEntity<Object> listObjects(
            @Parameter(description = "Storage ID (optional). If omitted, use default.", in = ParameterIn.PATH)
            @PathVariable(name = "storageId", required = false) String storageId,
            @Parameter(description = "Target bucket (optional). If omitted, storage's default bucket is used.")
            @RequestParam(name = "bucket", required = false) String bucket,
            @Parameter(description = "Object key prefix. If empty, list all objects in the bucket.")
            @RequestParam(name = "prefix", required = false, defaultValue = "") String prefix,
            @Parameter(description = "true = recursive listing, false = only one level", example = "true")
            @RequestParam(name = "recursive", required = false, defaultValue = "true") boolean recursive,
            @Parameter(description = "true = exclude directory placeholder objects (keys ending with '/')", example = "true")
            @RequestParam(name = "excludeDirectories", required = false, defaultValue = "true") boolean excludeDirectories) {
        return ResponseBuilder.ok(getService(storageId).listObjects(bucket, prefix, recursive, excludeDirectories));
    }
    
    @Operation(
            summary = "Delete a single object by key",
            description = "Delete a single object from the specified bucket.",
            responses = {
                    @ApiResponse(responseCode = ResponseCode.OK, description = "Object deleted successfully")
            }
    )
    @DeleteMapping({"/delete", "/{storageId}/delete"})
    public ResponseEntity<Object> delete(
            @Parameter(description = "Storage ID (optional). If omitted, use default.", in = ParameterIn.PATH)
            @PathVariable(name = "storageId", required = false) String storageId,
            @Parameter(description = "Target bucket (optional). If omitted, storage's default bucket is used.")
            @RequestParam(name = "bucket", required = false) String bucket,
            @Parameter(description = "Object key", required = true)
            @RequestParam(name = "key") String key,
            @Parameter(description = "Version ID (optional, if bucket versioning enabled)")
            @RequestParam(name = "versionId", required = false) String versionId) {
        getService(storageId).delete(bucket, key, versionId);
        return ResponseBuilder.ok();
    }
    
    @Operation(
            summary = "Delete multiple objects by keys",
            description = "Delete multiple objects from the specified bucket in a single batch operation.",
            responses = {
                    @ApiResponse(responseCode = ResponseCode.OK, description = "Objects deleted successfully")
            }
    )
    @DeleteMapping({"/delete-batch", "/{storageId}/delete-batch"})
    public ResponseEntity<Object> deleteBatch(
            @Parameter(description = "Storage ID (optional). If omitted, use default.", in = ParameterIn.PATH)
            @PathVariable(name = "storageId", required = false) String storageId,
            @Parameter(description = "Target bucket (optional). If omitted, storage's default bucket is used.")
            @RequestParam(name = "bucket", required = false) String bucket,
            @Parameter(description = "List of object keys to delete", required = true)
            @RequestBody List<String> keys) {
        getService(storageId).deleteAllByKeys(bucket, keys);
        return ResponseBuilder.ok();
    }
    
    @Operation(
            summary = "Copy an object",
            description = "Copy an object from a source key to a target key (can be cross-bucket).",
            responses = {
                    @ApiResponse(responseCode = ResponseCode.OK, description = "Object copied successfully")
            }
    )
    @PostMapping({"/copy", "/{storageId}/copy"})
    public ResponseEntity<Object> copy(
            @Parameter(description = "Storage ID (optional). If omitted, use default.", in = ParameterIn.PATH)
            @PathVariable(name = "storageId", required = false) String storageId,
            @Parameter(description = "Source bucket (optional). If omitted, storage's default bucket is used.")
            @RequestParam(name = "sourceBucket", required = false) String sourceBucket,
            @Parameter(description = "Source object key", required = true)
            @RequestParam(name = "sourceKey") String sourceKey,
            @Parameter(description = "Source version ID (optional, if bucket versioning enabled)")
            @RequestParam(name = "sourceVersionId", required = false) String sourceVersionId,
            @Parameter(description = "Target bucket (optional). If omitted, storage's default bucket is used.")
            @RequestParam(name = "targetBucket", required = false) String targetBucket,
            @Parameter(description = "Target object key", required = true)
            @RequestParam(name = "targetKey") String targetKey) {
        getService(storageId).copy(sourceBucket, sourceKey, sourceVersionId, targetBucket, targetKey);
        return ResponseBuilder.ok();
    }
    
    // endregion
    
    // region Helpers
    
    private FileStorageService getService(String storageId) {
        if (!StringUtils.hasText(storageId) || "default".equalsIgnoreCase(storageId)) {
            return storageManager.getDefault();
        }
        return storageManager.get(storageId);
    }
    
    private boolean isInlineViewSupported(String contentType) {
        if (contentType == null) {
            return false;
        }
        String ct = contentType.toLowerCase();
        return ct.startsWith("image/") || "application/pdf".equals(ct)
                || ct.startsWith("text/") || "application/json".equals(ct)
                || "application/xml".equals(ct);
    }
    
    private String prepareFilename(String key) {
        FileUploadUtils.NameParts np = FileUploadUtils.splitName(key);
        String name = np.baseName();
        if (np.extension() != null) {
            name += "." + np.extension();
        }
        return name;
    }
    
    /**
     * Resolve a HTTP {@link MediaType} from a string safely.
     * <p>Returns {@code application/octet-stream} when the input is null, blank,
     * or not a valid media type.</p>
     *
     * @param contentType a candidate content type string, may be null/blank
     * @return resolved MediaType, never null
     */
    private MediaType mediaTypeOrOctet(String contentType) {
        if (!StringUtils.hasText(contentType)) {
            return MediaType.APPLICATION_OCTET_STREAM;
        }
        try {
            return MediaType.parseMediaType(contentType);
        } catch (InvalidMediaTypeException ex) {
            log.warn("Invalid Content-Type '{}', fallback to application/octet-stream", contentType);
            return MediaType.APPLICATION_OCTET_STREAM;
        }
    }
    
    // endregion
    
    // region Static Classes
    
    @Schema(name = "ApiResponseStoredObjectList", description = "API response wrapping a List<StoredObject>")
    private static class ApiResponseStoredObjectList extends com.fis.common.model.response.ApiResponse<List<StoredObject>> {
    }
    
    @Schema(name = "ApiResponseStoredObject", description = "API response wrapping a StoredObject")
    private static class ApiResponseStoredObject extends com.fis.common.model.response.ApiResponse<StoredObject> {
    }
    
    @Schema(name = "ApiResponseObjectIdentifierList", description = "API response wrapping a List<ObjectIdentifier>")
    private static class ApiResponseObjectIdentifierList extends com.fis.common.model.response.ApiResponse<List<ObjectIdentifier>> {
    }
    
    // endregion

    @Operation(
            summary = "Generate a presigned PUT URL",
            description = "Returns a temporary URL to download an object directly from S3/MinIO. Supports optional versionId and expiry.",
            responses = {
                    @ApiResponse(
                            responseCode = ResponseCode.OK,
                            description = "URL created",
                            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE)
                    ),
                    @ApiResponse(responseCode = ResponseCode.BAD_REQUEST, description = "Invalid parameters")
            }
    )
    @GetMapping({"/presign-put", "/{storageId}/presign-put"})
    public ResponseEntity<Object> presignPut(
            @Parameter(description = "Storage ID (optional). If omitted, use default.", in = ParameterIn.PATH)
            @PathVariable(name = "storageId", required = false) String storageId,
            @Parameter(description = "Target bucket (optional). If omitted, storage's default bucket is used.")
            @RequestParam(name = "bucket", required = false) String bucket,
            @Parameter(description = "Object key", required = true)
            @RequestParam(name = "key") String key,
            @Parameter(description = "Optional group path, e.g. 'abc/xyz'. Will be prefixed to the key.")
            @RequestParam(name = "group", required = false) String group,
            @Parameter(description = "ContentType")
            @RequestParam(name = "contentType", required = false) String contentType,
            @Parameter(description = "Expiry in seconds (optional, default configured expiry)")
            @RequestParam(name = "seconds", required = false) Long seconds) {
        Duration exp = (seconds != null && seconds > 0) ? Duration.ofSeconds(seconds) : null;
        URL url = getService(storageId).presignPut(bucket, key, group, exp, contentType);
        return ResponseBuilder.ok(Map.of("url", url.toString()));
    }
}
