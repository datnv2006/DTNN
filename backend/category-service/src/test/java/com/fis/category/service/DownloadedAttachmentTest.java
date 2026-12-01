package com.fis.category.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

class DownloadedAttachmentTest {

    @Test
    void goodsAttachment_EqualityUsesContentBytes() {
        GoodsAttachmentService.DownloadedAttachment first =
                new GoodsAttachmentService.DownloadedAttachment("report.pdf", "application/pdf",
                        new byte[]{1, 2, 3});
        GoodsAttachmentService.DownloadedAttachment equal =
                new GoodsAttachmentService.DownloadedAttachment("report.pdf", "application/pdf",
                        new byte[]{1, 2, 3});
        GoodsAttachmentService.DownloadedAttachment different =
                new GoodsAttachmentService.DownloadedAttachment("report.pdf", "application/pdf",
                        new byte[]{1, 2, 4});

        assertEquals(first, equal);
        assertEquals(first.hashCode(), equal.hashCode());
        assertNotEquals(first, different);
        assertNotEquals(first.toString(), different.toString());
        assertFalse(first.toString().contains("[1, 2, 3]"));
    }

}
