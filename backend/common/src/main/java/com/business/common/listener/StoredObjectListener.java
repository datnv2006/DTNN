package com.business.common.listener;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * @author Phuc Vu Minh
 * @since 12/09/2025
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "file.events", name = "publish-on-upload", havingValue = "true")
public class StoredObjectListener {

    // Hiện chưa xử lý sự kiện StoredObject: đăng ký lại listener tại đây khi có nhu cầu lưu metadata tệp.
}
