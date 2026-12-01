package com.fis.cache.controller;

import com.fis.cache.service.CacheAdminService;
import com.fis.common.constants.ResponseCode;
import com.fis.common.constants.ResponseDescription;
import com.fis.core.http.ResponseBuilder;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

import static com.fis.cache.constants.CacheConstants.IN_MEM;
import static com.fis.cache.constants.CacheConstants.REDIS;

/**
 * @author Phuc Vu Minh
 * @since 26/08/2025
 */
@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("${cache.admin.base-path:/cache}")
@ConditionalOnProperty(prefix = "cache.admin", name = "enabled", havingValue = "true")
@Tag(name = "Cache Admin", description = "Admin endpoints for listing caches, get/put entries, evict and clear.")
public class CacheAdminController {
    
    private final CacheAdminService cacheAdminService;
    
    private static final String PRIMARY = "primary";
    
    @Operation(
            summary = "List cache engines",
            description = "Return available engines and which one is primary.",
            responses = @ApiResponse(responseCode = ResponseCode.OK, description = ResponseDescription.OK)
    )
    @GetMapping("/engines")
    public ResponseEntity<Object> engines() {
        return ResponseBuilder.ok(cacheAdminService.engines());
    }
    
    @Operation(
            summary = "List caches",
            description = "List cache names of the selected engine (or primary if not specified).",
            parameters = {
                    @Parameter(name = "engine", in = ParameterIn.QUERY,
                            description = "Target engine. Defaults to primary.",
                            schema = @Schema(allowableValues = {IN_MEM, REDIS, PRIMARY}))
            },
            responses = {
                    @ApiResponse(responseCode = ResponseCode.OK, description = ResponseDescription.OK)
            }
    )
    @GetMapping("/caches")
    public ResponseEntity<Object> listCaches(@RequestParam(value = "engine", required = false) String engine) {
        return ResponseBuilder.ok(cacheAdminService.listCaches(engine));
    }
    
    @Operation(
            summary = "Get a cache entry",
            description = "Retrieve one entry by cache name and key. Returns 204 if absent or wrong-typed.",
            parameters = {
                    @Parameter(name = "cache", in = ParameterIn.PATH, required = true),
                    @Parameter(name = "key", in = ParameterIn.PATH, required = true,
                            examples = @ExampleObject(name = "exampleKey", value = "user:123")),
                    @Parameter(name = "engine",
                            in = ParameterIn.QUERY,
                            description = "Target engine. Defaults to primary.",
                            schema = @Schema(type = "string"),
                            examples = {
                                    @ExampleObject(name = "primary", value = PRIMARY),
                                    @ExampleObject(name = "in-memory", value = IN_MEM),
                                    @ExampleObject(name = "redis", value = REDIS)
                            })
            },
            responses = {
                    @ApiResponse(responseCode = ResponseCode.OK, description = "Value present",
                            content = @Content(mediaType = "application/json")),
                    @ApiResponse(responseCode = ResponseCode.NO_CONTENT, description = ResponseDescription.NO_CONTENT),
                    @ApiResponse(responseCode = ResponseCode.BAD_REQUEST, description = ResponseDescription.BAD_REQUEST)
            }
    )
    @GetMapping("/{cache}/{key}")
    public ResponseEntity<Object> get(@PathVariable("cache") String cacheName,
                                      @PathVariable("key") String key,
                                      @RequestParam(value = "engine", required = false) String engine) {
        return cacheAdminService.get(cacheName, key, Object.class, engine)
                .map(ResponseBuilder::ok)
                .orElseGet(ResponseBuilder::noContent);
    }
    
    @Operation(
            summary = "Put (upsert) a cache entry",
            description = "Upsert a value at cache/key. Body is arbitrary JSON.",
            parameters = {
                    @Parameter(name = "cache", in = ParameterIn.PATH, required = true),
                    @Parameter(name = "key", in = ParameterIn.PATH, required = true),
                    @Parameter(name = "engine",
                            in = ParameterIn.QUERY,
                            description = "Target engine. Defaults to primary.",
                            schema = @Schema(type = "string"),
                            examples = {
                                    @ExampleObject(name = "primary", value = PRIMARY),
                                    @ExampleObject(name = "in-memory", value = IN_MEM),
                                    @ExampleObject(name = "redis", value = REDIS)
                            })
            },
            responses = {
                    @ApiResponse(responseCode = ResponseCode.OK, description = ResponseDescription.OK,
                            content = @Content(mediaType = "application/json",
                                    examples = @ExampleObject(value = "{\"status\":\"OK\"}"))),
                    @ApiResponse(responseCode = ResponseCode.BAD_REQUEST, description = ResponseDescription.BAD_REQUEST)
            }
    )
    @PutMapping("/{cache}/{key}")
    public ResponseEntity<Object> put(@PathVariable("cache") String cacheName,
                                      @PathVariable("key") String key,
                                      @RequestBody Object value,
                                      @RequestParam(value = "engine", required = false) String engine) {
        cacheAdminService.put(cacheName, key, value, engine);
        return ResponseBuilder.ok(Map.of(ResponseField.STATUS, "OK"));
    }
    
    @Operation(
            summary = "Evict a key",
            description = "Evict (remove) a single key from the given cache.",
            parameters = {
                    @Parameter(name = "cache", in = ParameterIn.PATH, required = true),
                    @Parameter(name = "key", in = ParameterIn.QUERY, required = true),
                    @Parameter(name = "engine",
                            in = ParameterIn.QUERY,
                            description = "Target engine. Defaults to primary.",
                            schema = @Schema(type = "string"),
                            examples = {
                                    @ExampleObject(name = "primary", value = PRIMARY),
                                    @ExampleObject(name = "in-memory", value = IN_MEM),
                                    @ExampleObject(name = "redis", value = REDIS)
                            })
            },
            responses = {
                    @ApiResponse(responseCode = ResponseCode.OK, description = ResponseDescription.OK,
                            content = @Content(examples = @ExampleObject(value = "{\"removed\":true}")))
            }
    )
    @DeleteMapping("/{cache}")
    public ResponseEntity<Object> evict(@PathVariable("cache") String cacheName,
                                        @RequestParam("key") String key,
                                        @RequestParam(value = "engine", required = false) String engine) {
        boolean removed = cacheAdminService.evictIfPresent(cacheName, key, engine);
        return ResponseBuilder.ok(Map.of(ResponseField.REMOVED, removed));
    }
    
    @Operation(
            summary = "Clear a cache",
            description = "Remove all entries in a single cache.",
            parameters = {
                    @Parameter(name = "cache", in = ParameterIn.PATH, required = true),
                    @Parameter(name = "engine",
                            in = ParameterIn.QUERY,
                            description = "Target engine. Defaults to primary.",
                            schema = @Schema(type = "string"),
                            examples = {
                                    @ExampleObject(name = "primary", value = PRIMARY),
                                    @ExampleObject(name = "in-memory", value = IN_MEM),
                                    @ExampleObject(name = "redis", value = REDIS)
                            })
            },
            responses = @ApiResponse(responseCode = ResponseCode.OK, description = ResponseDescription.OK,
                    content = @Content(examples = @ExampleObject(value = "{\"status\":\"CLEARED\"}")))
    )
    @PostMapping("/clear/{cache}")
    public ResponseEntity<Object> clear(@PathVariable("cache") String cacheName,
                                        @RequestParam(value = "engine", required = false) String engine) {
        cacheAdminService.clear(cacheName, engine);
        return ResponseBuilder.ok(Map.of(ResponseField.STATUS, "CLEARED"));
    }
    
    @Operation(
            summary = "Clear all caches",
            description = "Remove all entries in all caches of the selected engine.",
            parameters = {
                    @Parameter(name = "engine",
                            in = ParameterIn.QUERY,
                            description = "Target engine. Defaults to primary.",
                            schema = @Schema(type = "string"),
                            examples = {
                                    @ExampleObject(name = "primary", value = PRIMARY),
                                    @ExampleObject(name = "in-memory", value = IN_MEM),
                                    @ExampleObject(name = "redis", value = REDIS)
                            })
            },
            responses = @ApiResponse(responseCode = ResponseCode.OK, description = ResponseDescription.OK,
                    content = @Content(examples = @ExampleObject(value = "{\"status\":\"CLEARED_ALL\"}")))
    )
    @PostMapping("/clear-all")
    public ResponseEntity<Object> clearAll(@RequestParam(value = "engine", required = false) String engine) {
        cacheAdminService.clearAllCaches(engine);
        return ResponseBuilder.ok(Map.of(ResponseField.STATUS, "CLEARED_ALL"));
    }
    
    @Operation(
            summary = "Cache stats",
            description = "Return basic stats for a cache. For Caffeine: size and hit/miss if `recordStats=true`.",
            parameters = {
                    @Parameter(name = "cache", in = ParameterIn.PATH, required = true),
                    @Parameter(name = "engine",
                            in = ParameterIn.QUERY,
                            description = "Target engine. Defaults to primary.",
                            schema = @Schema(type = "string"),
                            examples = {
                                    @ExampleObject(name = "primary", value = PRIMARY),
                                    @ExampleObject(name = "in-memory", value = IN_MEM),
                                    @ExampleObject(name = "redis", value = REDIS)
                            })
            },
            responses = @ApiResponse(responseCode = ResponseCode.OK, description = ResponseDescription.OK)
    )
    @GetMapping("/stats/{cache}")
    public ResponseEntity<Object> stats(@PathVariable("cache") String cacheName,
                                        @RequestParam(value = "engine", required = false) String engine) {
        return ResponseBuilder.ok(cacheAdminService.stats(cacheName, engine));
    }
    
    // region Internals
    
    @NoArgsConstructor(access = AccessLevel.PRIVATE)
    private static final class ResponseField {
        static final String STATUS = "status";
        static final String REMOVED = "removed";
    }
    
    // endregion
}
