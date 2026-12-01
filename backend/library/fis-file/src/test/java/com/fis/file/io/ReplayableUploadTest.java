package com.fis.file.io;

import com.fis.file.config.properties.FileStorageProperties;
import com.fis.file.constants.ChecksumAlgorithm;
import com.fis.file.model.StoredObject;
import com.fis.file.service.FileStorageService;
import com.fis.file.util.ChecksumUtils;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.util.Random;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ReplayableUploadTest {
    @Test void sdkCanRewindBeyondItsReadLimitForBothMemoryAndDiskPayloads() throws Exception {
        for (int length : new int[]{480_000, 2_000_000}) {
            byte[] data = new byte[length];
            new Random(608).nextBytes(data);
            ReplayableUpload payload = ReplayableUpload.buffer(new ByteArrayInputStream(data));
            try (payload; InputStream stream = payload.openStream()) {
                stream.mark(128 * 1024);
                assertThat(stream.readAllBytes()).isEqualTo(data);
                stream.reset();
                assertThat(stream.readAllBytes()).isEqualTo(data);
                assertThat(payload.size()).isEqualTo(data.length);
            }
            assertThatThrownBy(payload::openStream).isInstanceOf(java.io.IOException.class);
        }
    }

    @Test void sdkReplaysDoNotInflateTheReportedSizeOrTheChecksum() {
        var config = new FileStorageProperties.Storage();
        config.getUpload().setChecksumAlgorithm(ChecksumAlgorithm.SHA256);
        var storage = mock(FileStorageService.class, CALLS_REAL_METHODS);
        when(storage.getConfig()).thenReturn(config);
        byte[] data = new byte[2_000_000];
        new Random(608).nextBytes(data);
        when(storage.putStream(eq("ims"), eq("category"), anyString(), any(InputStream.class), anyLong(), anyString()))
                .thenAnswer(call -> {
                    InputStream stream = call.getArgument(3);
                    stream.mark(128 * 1024);
                    assertThat(stream.readAllBytes()).isEqualTo(data);
                    stream.reset();
                    assertThat(stream.readAllBytes()).isEqualTo(data);
                    return StoredObject.builder().etag("qa").build();
                });
        StoredObject stored = storage.doUploadStream("CEPH", "ims", "category", "qa", new ByteArrayInputStream(data), -1, "fixture.png");
        assertThat(stored.getSize()).isEqualTo(data.length);
        assertThat(stored.getChecksum()).isEqualTo(ChecksumUtils.calculateChecksum(data, ChecksumAlgorithm.SHA256));
    }
}
