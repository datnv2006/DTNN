package com.fis.logging.logbook;

import com.fis.logging.config.properties.LogbookExtraProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.event.Level;
import org.springframework.lang.NonNull;
import org.zalando.logbook.Correlation;
import org.zalando.logbook.HttpLogWriter;
import org.zalando.logbook.Logbook;
import org.zalando.logbook.Precorrelation;

import java.util.Objects;

/**
 * @author Phuc Vu Minh
 * @since 03/09/2025
 */
public final class CustomHttpLogWriter implements HttpLogWriter {
    
    private final Logger logger;
    private final LogbookExtraProperties properties;
    
    public CustomHttpLogWriter(LogbookExtraProperties properties) {
        this.properties = Objects.requireNonNull(properties, "properties must not be null");
        this.logger = resolveLogger(properties.getWriter().getLoggerName());
    }
    
    @Override
    public boolean isActive() {
        return this.properties.getWriter().isEnabled();
    }
    
    @Override
    public void write(@NonNull Precorrelation precorrelation, @NonNull String request) {
        write(request);
    }
    
    @Override
    public void write(@NonNull Correlation correlation, @NonNull String response) {
        write(response);
    }
    
    private void write(String line) {
        Level level = this.properties.getWriter().getLevel();
        this.logger.atLevel(level).log(line);
    }
    
    private static Logger resolveLogger(String loggerName) {
        if (loggerName != null && !loggerName.isBlank()) {
            return LoggerFactory.getLogger(loggerName);
        }
        
        // Match DefaultHttpLogWriter behavior
        return LoggerFactory.getLogger(Logbook.class);
    }
}
