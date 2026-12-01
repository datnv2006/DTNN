package com.fis.jobrunr.thread;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fis.core.helper.MessageHelper;
import com.fis.feed.model.FeedConfigException;
import com.fis.feed.service.FeedBackfillService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.slf4j.Logger;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.context.support.ResourceBundleMessageSource;

import java.util.List;
import java.util.Locale;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Log job backfill phải ra tiếng Việt, không in key thô (vd {@code feedConfig.notFound [999999]}). */
class FeedBackfillMessageKeyTest {

    private final ResourceBundleMessageSource source = new ResourceBundleMessageSource();
    private final MessageHelper messages = new MessageHelper(source);

    @BeforeEach
    void setUp() {
        source.setBasenames("messages/messages");
        source.setDefaultEncoding("UTF-8");
        source.setFallbackToSystemLocale(false);
        LocaleContextHolder.setLocale(Locale.forLanguageTag("vi"));
    }

    @AfterEach
    void reset() {
        LocaleContextHolder.resetLocaleContext();
    }

    @Test
    void moiKeyFeedConfigCoTrongBundleCaHaiNgonNgu() {
        List<String> keys = List.of("feedConfig.notFound", "feedConfig.backfill.disabled",
                "feedConfig.validation.sourceKind.invalid", "feedConfig.validation.identifier.invalid",
                "feedConfig.validation.table.unknown", "feedConfig.validation.column.unknown",
                "feedConfig.validation.table.noPrimaryKey", "feedConfig.validation.table.notAllowed",
                "feedConfig.validation.column.sensitive");
        for (String key : keys) {
            String vi = source.getMessage(key, new Object[]{"A", "B"}, Locale.forLanguageTag("vi"));
            String en = source.getMessage(key, new Object[]{"A", "B"}, Locale.ENGLISH);
            assertThat(vi).isNotEqualTo(key).contains("A");
            assertThat(en).isNotEqualTo(key).isNotEqualTo(vi);
        }
    }

    @Test
    void thongBaoKhongTimThayRaTiengViet() {
        assertThat(messages.getMessage("feedConfig.notFound", "999999"))
                .isEqualTo("Không tìm thấy cấu hình đẩy dữ liệu với ID 999999");
        assertThat(messages.getMessage("feedConfig.backfill.disabled", "5")).isEqualTo("Cấu hình đẩy dữ liệu 5 đang tắt");
    }

    @Test
    void logBackfillKhongInKeyTho() {
        FeedBackfillService service = mock(FeedBackfillService.class);
        when(service.backfill(eq(999999L), any(), any())).thenThrow(new FeedConfigException("feedConfig.notFound", "999999"));
        FeedBackfillThread thread = new FeedBackfillThread(service, new ObjectMapper());
        thread.setMessageHelper(messages);
        Logger logger = mock(Logger.class);
        thread.setLogger(logger);
        thread.setParams(Map.of("feedConfigIds", List.of(999999)));

        assertThatThrownBy(thread::run).isInstanceOf(IllegalStateException.class);

        ArgumentCaptor<Object> arg = ArgumentCaptor.forClass(Object.class);
        verify(logger).error(anyString(), eq((Object) 999999L), arg.capture(), any(Throwable.class));
        assertThat(arg.getValue()).isEqualTo("Không tìm thấy cấu hình đẩy dữ liệu với ID 999999");
        assertThat(String.valueOf(arg.getValue())).doesNotContain("feedConfig.");
    }
}
