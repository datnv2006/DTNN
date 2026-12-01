package com.fis.inventory.service.impl;

import com.fis.core.helper.MessageHelper;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.context.support.ResourceBundleMessageSource;

import java.util.Locale;

/** {@link MessageHelper} thật đọc messages_vi.properties — để test kiểm đúng nguyên văn thông báo BA quy định. */
final class TestMessages {

    private TestMessages() {
    }

    static MessageHelper vi() {
        ResourceBundleMessageSource source = new ResourceBundleMessageSource();
        source.setBasename("messages/messages");
        source.setDefaultEncoding("UTF-8");
        source.setFallbackToSystemLocale(false);
        LocaleContextHolder.setLocale(Locale.forLanguageTag("vi"));
        return new MessageHelper(source);
    }
}
