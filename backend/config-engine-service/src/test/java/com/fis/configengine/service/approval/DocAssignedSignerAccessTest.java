package com.fis.configengine.service.approval;

import com.fis.configengine.repository.DocHeaderRepository;
import com.fis.configengine.repository.DocSignatureRepository;
import com.fis.core.util.CoreUtils;
import com.fis.datapermission.context.DataScopeContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * G2 #10 (29/10): BBGN Điều chuyển nội bộ — người ký bên giao (điểm kho giao) ngoài phạm vi dữ liệu theo kho bên nhận.
 * Chỉ người được giao bước đang mở mới được bỏ phạm vi, và chỉ trong lời gọi đó.
 */
class DocAssignedSignerAccessTest {

    private DocHeaderRepository repo;
    private DocSignPermission permission;
    private DocSignatureRepository signatures;
    private DocAssignedSignerAccess access;

    @BeforeEach
    void setUp() {
        repo = mock(DocHeaderRepository.class);
        permission = mock(DocSignPermission.class);
        signatures = mock(DocSignatureRepository.class);
        access = new DocAssignedSignerAccess(repo, permission, signatures);
    }

    /** existsActiveById trả theo việc đang có/không phạm vi — mô phỏng StatementInspector. */
    private void visible(boolean inScope, boolean exists) {
        when(repo.existsActiveById(2461L)).thenAnswer(inv -> DataScopeContext.isBypassed() ? exists : inScope);
    }

    @Test
    void documentInScopeRunsWithScope() {
        visible(true, true);
        AtomicReference<Boolean> bypassed = new AtomicReference<>();
        access.run(2461L, () -> {
            bypassed.set(DataScopeContext.isBypassed());
            return 1;
        });
        assertFalse(bypassed.get());
        verify(permission, never()).isAssignedSigner(2461L);
    }

    @Test
    void inScopeButConfiguredReadRuleDeniesAssignedSignerRetriesWithReadGrant() {
        // Phase XC 30/10 (BBTK 4095): người ký đích danh ngoài kho — hàng trong phạm vi dữ liệu nhưng luật ĐỌC ACCESS_SCOPE chặn
        visible(true, true);
        when(permission.isAssignedSigner(2461L)).thenReturn(true);
        java.util.concurrent.atomic.AtomicInteger calls = new java.util.concurrent.atomic.AtomicInteger();
        assertEquals("ok", access.run(2461L, () -> {
            calls.incrementAndGet();
            if (!DocAssignedSignerAccess.readGranted()) {
                throw new com.fis.configengine.service.DocConfiguredAccessService.DocAccessDeniedException("denied");
            }
            return "ok";
        }));
        assertEquals(2, calls.get());
        assertFalse(DocAssignedSignerAccess.readGranted());
    }

    @Test
    void inScopeConfiguredDenialForOtherUserIsRethrown() {
        visible(true, true);
        when(permission.isAssignedSigner(2461L)).thenReturn(false);
        org.junit.jupiter.api.Assertions.assertThrows(
                com.fis.configengine.service.DocConfiguredAccessService.DocAccessDeniedException.class,
                () -> access.run(2461L, () -> {
                    throw new com.fis.configengine.service.DocConfiguredAccessService.DocAccessDeniedException("denied");
                }));
    }

    @Test
    void assignedSignerOfTheOpenStepSeesTheDocumentOutsideTheScope() {
        visible(false, true);
        when(permission.isAssignedSigner(2461L)).thenReturn(true);
        AtomicReference<Boolean> bypassed = new AtomicReference<>();
        AtomicReference<Boolean> readGranted = new AtomicReference<>();
        assertEquals("ok", access.run(2461L, () -> {
            bypassed.set(DataScopeContext.isBypassed());
            readGranted.set(DocAssignedSignerAccess.readGranted());
            return "ok";
        }));
        assertTrue(bypassed.get());
        assertTrue(readGranted.get(), "luật đọc ACCESS_SCOPE cũng mở trong lời gọi");
        assertFalse(DataScopeContext.isBypassed());
        assertFalse(DocAssignedSignerAccess.readGranted(), "hết lời gọi là hết quyền");
    }

    @Test
    void otherUserOutsideTheScopeStaysScoped() {
        visible(false, true);
        when(permission.isAssignedSigner(2461L)).thenReturn(false);
        AtomicReference<Boolean> bypassed = new AtomicReference<>();
        access.run(2461L, () -> {
            bypassed.set(DataScopeContext.isBypassed() || DocAssignedSignerAccess.readGranted());
            return 1;
        });
        assertFalse(bypassed.get());
    }

    @Test
    void missingDocumentDoesNotAskBpm() {
        visible(false, false);
        access.run(2461L, () -> 1);
        verify(permission, never()).isAssignedSigner(2461L);
    }

    @Test
    void pastSignerCanReadButNotSignAgain() {
        visible(false, true);
        when(permission.isAssignedSigner(2461L)).thenReturn(false);
        when(signatures.existsByOwnerTableAndOwnerIdAndCreatedByIgnoreCase("DOC_HEADER", 2461L, "demo.ktv.hn02"))
                .thenReturn(true);
        try (MockedStatic<CoreUtils> core = mockStatic(CoreUtils.class)) {
            core.when(CoreUtils::getUsername).thenReturn("demo.ktv.hn02");
            AtomicReference<Boolean> read = new AtomicReference<>();
            access.read(2461L, () -> {
                read.set(DataScopeContext.isBypassed() && DocAssignedSignerAccess.readGranted());
                return 1;
            });
            assertTrue(read.get(), "người vừa ký xem lại được chứng từ");
            AtomicReference<Boolean> write = new AtomicReference<>();
            access.run(2461L, () -> {
                write.set(DataScopeContext.isBypassed());
                return 1;
            });
            assertFalse(write.get(), "phê duyệt / từ chối chỉ cho người được giao bước đang mở");
        }
    }
}
