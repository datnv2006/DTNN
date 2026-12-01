package com.fis.core.helper;

import com.fis.common.util.UriUtils;
import com.fis.core.io.NamedByteArrayResource;
import com.fis.core.io.NamedInputStreamResource;
import com.fis.core.util.HttpUtils;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.core.io.Resource;
import org.springframework.http.*;
import org.springframework.lang.Nullable;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.function.Consumer;

/**
 * @author Phuc Vu Minh
 * @since 19/08/2025
 */
@Slf4j
public record RestClientHelper(RestClient restClient) {
    
    // region GET
    
    /**
     * GET and return body.
     */
    public <T> T get(String url, Class<T> responseType) {
        return get(url, null, responseType);
    }
    
    /**
     * GET and return body.
     */
    public <T> T get(String url,
                     @Nullable HttpHeaders headers,
                     Class<T> responseType) {
        return exchange(HttpMethod.GET, url, headers, null, null, null, responseType);
    }
    
    /**
     * GET and return body (generic response type).
     */
    public <T> T get(String url,
                     @Nullable HttpHeaders headers,
                     ParameterizedTypeReference<T> responseType) {
        return exchange(HttpMethod.GET, url, headers, null, null, null, responseType);
    }
    
    /**
     * GET with path/query and return body.
     */
    public <T> T get(String url,
                     @Nullable HttpHeaders headers,
                     @Nullable Map<String, ?> pathVars,
                     @Nullable Map<String, ?> queryParams,
                     Class<T> responseType) {
        return exchange(HttpMethod.GET, url, headers, pathVars, queryParams, null, responseType);
    }
    
    /**
     * GET with path/query and return body (generic response type).
     */
    public <T> T get(String url,
                     @Nullable HttpHeaders headers,
                     @Nullable Map<String, ?> pathVars,
                     @Nullable Map<String, ?> queryParams,
                     ParameterizedTypeReference<T> responseType) {
        return exchange(HttpMethod.GET, url, headers, pathVars, queryParams, null, responseType);
    }
    
    /**
     * GET and return {@link ResponseEntity}.
     */
    public <T> ResponseEntity<T> getEntity(String url,
                                           @Nullable HttpHeaders headers,
                                           Class<T> responseType) {
        return exchangeEntity(HttpMethod.GET, url, headers, null, null, null, responseType);
    }
    
    /**
     * GET with path/query and return {@link ResponseEntity}.
     */
    public <T> ResponseEntity<T> getEntity(String url,
                                           @Nullable HttpHeaders headers,
                                           @Nullable Map<String, ?> pathVars,
                                           @Nullable Map<String, ?> queryParams,
                                           Class<T> responseType) {
        return exchangeEntity(HttpMethod.GET, url, headers, pathVars, queryParams, null, responseType);
    }
    
    /**
     * GET raw bytes (e.g., download).
     */
    public byte[] getBytes(String url, @Nullable HttpHeaders headers) {
        return get(url, headers, byte[].class);
    }
    
    // endregion
    
    // region POST
    
    /**
     * POST and return body.
     */
    public <T> T post(String url, @Nullable Object requestBody, Class<T> responseType) {
        return post(url, null, requestBody, responseType);
    }
    
    /**
     * POST and return body.
     */
    public <T> T post(String url,
                      @Nullable HttpHeaders headers,
                      @Nullable Object requestBody,
                      Class<T> responseType) {
        return exchange(HttpMethod.POST, url, headers, null, null, requestBody, responseType);
    }
    
    /**
     * POST and return body (generic response type).
     */
    public <T> T post(String url,
                      @Nullable HttpHeaders headers,
                      @Nullable Object requestBody,
                      ParameterizedTypeReference<T> responseType) {
        return exchange(HttpMethod.POST, url, headers, null, null, requestBody, responseType);
    }
    
    /**
     * POST with path/query and return body.
     */
    public <T> T post(String url,
                      @Nullable HttpHeaders headers,
                      @Nullable Map<String, ?> pathVars,
                      @Nullable Map<String, ?> queryParams,
                      @Nullable Object requestBody,
                      Class<T> responseType) {
        return exchange(HttpMethod.POST, url, headers, pathVars, queryParams, requestBody, responseType);
    }
    
    /**
     * POST with path/query and return body (generic response type).
     */
    public <T> T post(String url,
                      @Nullable HttpHeaders headers,
                      @Nullable Map<String, ?> pathVars,
                      @Nullable Map<String, ?> queryParams,
                      @Nullable Object requestBody,
                      ParameterizedTypeReference<T> responseType) {
        return exchange(HttpMethod.POST, url, headers, pathVars, queryParams, requestBody, responseType);
    }
    
    /**
     * POST with path/query and return {@link ResponseEntity}.
     */
    public <T> ResponseEntity<T> postEntity(String url,
                                            @Nullable HttpHeaders headers,
                                            @Nullable Map<String, ?> pathVars,
                                            @Nullable Map<String, ?> queryParams,
                                            @Nullable Object requestBody,
                                            Class<T> responseType) {
        return exchangeEntity(HttpMethod.POST, url, headers, pathVars, queryParams, requestBody, responseType);
    }
    
    /**
     * POST with path/query and return {@link ResponseEntity} (generic response type).
     */
    public <T> ResponseEntity<T> postEntity(String url,
                                            @Nullable HttpHeaders headers,
                                            @Nullable Map<String, ?> pathVars,
                                            @Nullable Map<String, ?> queryParams,
                                            @Nullable Object requestBody,
                                            ParameterizedTypeReference<T> responseType) {
        return exchangeEntity(HttpMethod.POST, url, headers, pathVars, queryParams, requestBody, responseType);
    }
    
    /**
     * POST form (application/x-www-form-urlencoded).
     */
    public <T> T postForm(String url,
                          @Nullable HttpHeaders headers,
                          MultiValueMap<String, String> form,
                          Class<T> responseType) {
        HttpHeaders h = HttpUtils.contentTypeIfMissing(headers, MediaType.APPLICATION_FORM_URLENCODED);
        return post(url, h, form, responseType);
    }
    
    /**
     * POST multipart/form-data.
     */
    public <T> T postMultipart(String url,
                               @Nullable HttpHeaders headers,
                               MultiValueMap<String, Object> parts,
                               Class<T> responseType) {
        HttpHeaders h = HttpUtils.contentTypeIfMissing(headers, MediaType.MULTIPART_FORM_DATA);
        return post(url, h, parts, responseType);
    }
    
    // endregion
    
    // region Multipart
    
    /**
     * POST multipart/form-data with a single file (byte array) and optional extra fields.
     *
     * @param url          target URL
     * @param headers      optional HTTP headers (e.g., Authorization)
     * @param partName     form field name for the file part (e.g., "file")
     * @param filename     original filename to propagate (UTF-8 safe)
     * @param content      file content in bytes
     * @param contentType  optional content type of the file; defaults to application/octet-stream
     * @param otherParts   optional key-value pairs for additional form fields
     * @param responseType expected response type
     * @param <T>          generic response type
     * @return response body
     */
    public <T> T postMultipartFile(String url,
                                   @Nullable HttpHeaders headers,
                                   String partName,
                                   String filename,
                                   byte[] content,
                                   @Nullable MediaType contentType,
                                   @Nullable Map<String, ?> otherParts,
                                   Class<T> responseType) {
        LinkedMultiValueMap<String, Object> parts = new LinkedMultiValueMap<>();
        Resource resource = new NamedByteArrayResource(content, filename);
        parts.add(partName, buildFilePart(partName, filename, resource, contentType));
        
        putOtherParts(parts, otherParts);
        
        return postMultipart(url, headers, parts, responseType);
    }
    
    /**
     * POST multipart/form-data with a single file (InputStream) and optional extra fields.
     * Use this overload to avoid buffering the whole file into memory.
     *
     * @param url          target URL
     * @param headers      optional HTTP headers (e.g., Authorization)
     * @param partName     form field name for the file part (e.g., "file")
     * @param filename     original filename to propagate (UTF-8 safe)
     * @param inputStream  input stream of the file content (caller manages lifecycle)
     * @param contentType  optional content type of the file; defaults to application/octet-stream
     * @param otherParts   optional key-value pairs for additional form fields
     * @param responseType expected response type
     * @param <T>          generic response type
     * @return response body
     */
    public <T> T postMultipartStream(String url,
                                     @Nullable HttpHeaders headers,
                                     String partName,
                                     String filename,
                                     InputStream inputStream,
                                     @Nullable MediaType contentType,
                                     @Nullable Map<String, ?> otherParts,
                                     Class<T> responseType) {
        LinkedMultiValueMap<String, Object> parts = new LinkedMultiValueMap<>();
        Resource resource = new NamedInputStreamResource(inputStream, filename);
        parts.add(partName, buildFilePart(partName, filename, resource, contentType));
        putOtherParts(parts, otherParts);
        return postMultipart(url, headers, parts, responseType);
    }
    
    /**
     * POST multipart/form-data with a Spring {@code MultipartFile}.
     *
     * @param url          target URL
     * @param headers      optional HTTP headers (e.g., Authorization)
     * @param partName     form field name for the file part (e.g., "file")
     * @param file         Spring MultipartFile
     * @param otherParts   optional key-value pairs for additional form fields
     * @param responseType expected response type
     * @param <T>          generic response type
     * @return response body
     */
    public <T> T postMultipartFile(String url,
                                   @Nullable HttpHeaders headers,
                                   String partName,
                                   MultipartFile file,
                                   @Nullable Map<String, ?> otherParts,
                                   Class<T> responseType) {
        MediaType ct = null;
        String fileContentType = file.getContentType();
        if (fileContentType != null && !fileContentType.isBlank()) {
            ct = MediaType.parseMediaType(fileContentType);
        }
        try {
            // Prefer streaming to avoid large heap usage
            return postMultipartStream(url, headers, partName, file.getOriginalFilename(), file.getInputStream(), ct, otherParts, responseType);
        } catch (IOException ex) {
            // Fallback to bytes if stream cannot be opened
            try {
                return postMultipartFile(url, headers, partName, file.getOriginalFilename(), file.getBytes(), ct, otherParts, responseType);
            } catch (IOException ioEx) {
                throw new IllegalStateException("Failed to read MultipartFile content", ioEx);
            }
        }
    }
    
    /**
     * Shorthand overload: upload a single file (bytes) without extra fields.
     */
    public <T> T postMultipartFile(String url,
                                   String partName,
                                   String filename,
                                   byte[] content,
                                   Class<T> responseType) {
        return postMultipartFile(url, null, partName, filename, content, null, null, responseType);
    }
    
    // endregion
    
    // region PUT
    
    /**
     * PUT and return body.
     */
    public <T> T put(String url, @Nullable Object requestBody, Class<T> responseType) {
        return put(url, null, requestBody, responseType);
    }
    
    /**
     * PUT and return body.
     */
    public <T> T put(String url,
                     @Nullable HttpHeaders headers,
                     @Nullable Object requestBody,
                     Class<T> responseType) {
        return exchange(HttpMethod.PUT, url, headers, null, null, requestBody, responseType);
    }
    
    /**
     * PUT and return body (generic response type).
     */
    public <T> T put(String url,
                     @Nullable HttpHeaders headers,
                     @Nullable Object requestBody,
                     ParameterizedTypeReference<T> responseType) {
        return exchange(HttpMethod.PUT, url, headers, null, null, requestBody, responseType);
    }
    
    /**
     * PUT with path/query and return body.
     */
    public <T> T put(String url,
                     @Nullable HttpHeaders headers,
                     @Nullable Map<String, ?> pathVars,
                     @Nullable Map<String, ?> queryParams,
                     @Nullable Object requestBody,
                     Class<T> responseType) {
        return exchange(HttpMethod.PUT, url, headers, pathVars, queryParams, requestBody, responseType);
    }
    
    /**
     * PUT with path/query and return {@link ResponseEntity}.
     */
    public <T> ResponseEntity<T> putEntity(String url,
                                           @Nullable HttpHeaders headers,
                                           @Nullable Map<String, ?> pathVars,
                                           @Nullable Map<String, ?> queryParams,
                                           @Nullable Object requestBody,
                                           Class<T> responseType) {
        return exchangeEntity(HttpMethod.PUT, url, headers, pathVars, queryParams, requestBody, responseType);
    }
    
    /**
     * PUT with path/query and return {@link ResponseEntity} (generic response type).
     */
    public <T> ResponseEntity<T> putEntity(String url,
                                           @Nullable HttpHeaders headers,
                                           @Nullable Map<String, ?> pathVars,
                                           @Nullable Map<String, ?> queryParams,
                                           @Nullable Object requestBody,
                                           ParameterizedTypeReference<T> responseType) {
        return exchangeEntity(HttpMethod.PUT, url, headers, pathVars, queryParams, requestBody, responseType);
    }
    
    // endregion
    
    // region DELETE
    
    /**
     * DELETE (bodiless).
     */
    public void delete(String url) {
        delete(url, null);
    }
    
    /**
     * DELETE (bodiless).
     */
    public void delete(String url, @Nullable HttpHeaders headers) {
        exchangeBodiless(HttpMethod.DELETE, url, headers, null, null, null);
    }
    
    /**
     * DELETE (bodiless) that supports an optional body.
     */
    public void delete(String url,
                       @Nullable HttpHeaders headers,
                       @Nullable Object requestBody) {
        exchangeBodiless(HttpMethod.DELETE, url, headers, null, null, requestBody);
    }
    
    /**
     * DELETE with path/query (bodiless).
     */
    public void delete(String url,
                       @Nullable HttpHeaders headers,
                       @Nullable Map<String, ?> pathVars,
                       @Nullable Map<String, ?> queryParams,
                       @Nullable Object requestBody) {
        exchangeBodiless(HttpMethod.DELETE, url, headers, pathVars, queryParams, requestBody);
    }
    
    /**
     * DELETE and return bodiless entity.
     */
    public ResponseEntity<Void> deleteEntity(String url, @Nullable HttpHeaders headers) {
        return exchangeBodiless(HttpMethod.DELETE, url, headers, null, null, null);
    }
    
    /**
     * DELETE with path/query and return bodiless entity.
     */
    public ResponseEntity<Void> deleteEntity(String url,
                                             @Nullable HttpHeaders headers,
                                             @Nullable Map<String, ?> pathVars,
                                             @Nullable Map<String, ?> queryParams,
                                             @Nullable Object requestBody) {
        return exchangeBodiless(HttpMethod.DELETE, url, headers, pathVars, queryParams, requestBody);
    }
    
    /**
     * DELETE and return body if server provides one.
     */
    public <T> T delete(String url,
                        @Nullable HttpHeaders headers,
                        @Nullable Object requestBody,
                        Class<T> responseType) {
        return exchange(HttpMethod.DELETE, url, headers, null, null, requestBody, responseType);
    }
    
    // endregion
    
    // region Others
    
    /**
     * Execute HEAD request.
     */
    public ResponseEntity<Void> head(String url, @Nullable HttpHeaders headers) {
        return exchangeBodiless(HttpMethod.HEAD, url, headers, null, null, null);
    }
    
    /**
     * Execute OPTIONS request.
     */
    public ResponseEntity<Void> options(String url, @Nullable HttpHeaders headers) {
        return exchangeBodiless(HttpMethod.OPTIONS, url, headers, null, null, null);
    }
    
    // region
    
    // region Exchangers
    
    public <T> T exchange(HttpMethod method,
                          String url,
                          @Nullable HttpHeaders headers,
                          @Nullable Map<String, ?> pathVars,
                          @Nullable Map<String, ?> queryParams,
                          @Nullable Object body,
                          Class<T> responseType) {
        URI uri = uriOf(url, pathVars, queryParams);
        return toBody(prepare(method, uri, headers, body), responseType);
    }
    
    public <T> T exchange(HttpMethod method,
                          String url,
                          @Nullable HttpHeaders headers,
                          @Nullable Map<String, ?> pathVars,
                          @Nullable Map<String, ?> queryParams,
                          @Nullable Object body,
                          ParameterizedTypeReference<T> responseType) {
        URI uri = uriOf(url, pathVars, queryParams);
        return toBody(prepare(method, uri, headers, body), responseType);
    }
    
    public <T> ResponseEntity<T> exchangeEntity(HttpMethod method,
                                                String url,
                                                @Nullable HttpHeaders headers,
                                                @Nullable Map<String, ?> pathVars,
                                                @Nullable Map<String, ?> queryParams,
                                                @Nullable Object body,
                                                Class<T> responseType) {
        URI uri = uriOf(url, pathVars, queryParams);
        return toEntity(prepare(method, uri, headers, body), responseType);
    }
    
    public <T> ResponseEntity<T> exchangeEntity(HttpMethod method,
                                                String url,
                                                @Nullable HttpHeaders headers,
                                                @Nullable Map<String, ?> pathVars,
                                                @Nullable Map<String, ?> queryParams,
                                                @Nullable Object body,
                                                ParameterizedTypeReference<T> responseType) {
        URI uri = uriOf(url, pathVars, queryParams);
        return toEntity(prepare(method, uri, headers, body), responseType);
    }
    
    public ResponseEntity<Void> exchangeBodiless(HttpMethod method,
                                                 String url,
                                                 @Nullable HttpHeaders headers,
                                                 @Nullable Map<String, ?> pathVars,
                                                 @Nullable Map<String, ?> queryParams,
                                                 @Nullable Object body) {
        URI uri = uriOf(url, pathVars, queryParams);
        return toBodiless(prepare(method, uri, headers, body));
    }
    
    // endregion
    
    // region Utilities
    
    private static HttpEntity<Resource> buildFilePart(String partName,
                                                      String filename,
                                                      Resource resource,
                                                      @Nullable MediaType contentType) {
        HttpHeaders partHeaders = new HttpHeaders();
        partHeaders.setContentType(contentType != null ? contentType : MediaType.APPLICATION_OCTET_STREAM);
        partHeaders.setContentDisposition(ContentDisposition
                .builder("form-data")
                .name(partName)
                .filename(filename, StandardCharsets.UTF_8)
                .build());
        return new HttpEntity<>(resource, partHeaders);
    }
    
    private static void putOtherParts(LinkedMultiValueMap<String, Object> parts,
                                      @Nullable Map<String, ?> otherParts) {
        if (otherParts == null || otherParts.isEmpty()) {
            return;
        }
        for (Map.Entry<String, ?> e : otherParts.entrySet()) {
            Object value = e.getValue();
            if (value == null) {
                continue;
            }
            parts.add(e.getKey(), String.valueOf(value));
        }
    }
    
    private static URI uriOf(String url,
                             @Nullable Map<String, ?> pathVars,
                             @Nullable Map<String, ?> queryParams) {
        return UriUtils.buildUri(url, pathVars, queryParams);
    }
    
    private static Consumer<HttpHeaders> applyHeaders(@Nullable HttpHeaders headers) {
        return target -> {
            if (headers != null && !headers.isEmpty()) {
                target.addAll(headers);
            }
        };
    }
    
    private RestClient.RequestHeadersSpec<?> prepare(HttpMethod method,
                                                     URI uri,
                                                     @Nullable HttpHeaders headers,
                                                     @Nullable Object body) {
        RestClient.RequestBodySpec base = restClient.method(method).uri(uri).headers(applyHeaders(headers));
        if (HttpUtils.isBodySupported(method) && body != null) {
            return base.body(body);
        }
        return base;
    }
    
    private static <T> T toBody(RestClient.RequestHeadersSpec<?> spec, Class<T> type) {
        return spec.retrieve().body(type);
    }
    
    private static <T> T toBody(RestClient.RequestHeadersSpec<?> spec, ParameterizedTypeReference<T> type) {
        return spec.retrieve().body(type);
    }
    
    private static <T> ResponseEntity<T> toEntity(RestClient.RequestHeadersSpec<?> spec, Class<T> type) {
        return spec.retrieve().toEntity(type);
    }
    
    private static <T> ResponseEntity<T> toEntity(RestClient.RequestHeadersSpec<?> spec, ParameterizedTypeReference<T> type) {
        return spec.retrieve().toEntity(type);
    }
    
    private static ResponseEntity<Void> toBodiless(RestClient.RequestHeadersSpec<?> spec) {
        return spec.retrieve().toBodilessEntity();
    }
    
    // endregion
}
