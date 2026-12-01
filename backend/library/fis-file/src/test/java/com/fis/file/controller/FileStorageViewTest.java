package com.fis.file.controller;

import com.fis.file.service.FileStorageManager;
import com.fis.file.service.FileStorageService;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class FileStorageViewTest {
    @Test void oldRelativeKeysCanBeViewedWithoutRewritingTheSavedDocument() {
        var manager = mock(FileStorageManager.class);
        var storage = mock(FileStorageService.class);
        when(manager.getDefault()).thenReturn(storage);
        String relative = "2026/10/21/a.png", full = "category/" + relative;
        byte[] data = java.util.Base64.getDecoder().decode("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+jRZkAAAAASUVORK5CYII=");
        when(storage.fullKey(null, relative)).thenReturn(full);
        when(storage.get(null, full, null)).thenReturn(data);
        var response = new FileStorageController(manager).view(null, null, relative, null);
        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.getBody()).isEqualTo(data);
        verify(storage).get(null, relative, null);
        verify(storage).get(null, full, null);
        verify(storage, never()).put(any(), any(), any(), any(), any());
    }
}
