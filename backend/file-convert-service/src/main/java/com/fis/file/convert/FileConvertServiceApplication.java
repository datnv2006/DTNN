package com.fis.file.convert;

import com.fis.core.annotation.DisableDatabaseAutoConfig;
import com.fis.core.config.ComponentScanConfig;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Import;

@SpringBootApplication
@DisableDatabaseAutoConfig
@Import(ComponentScanConfig.class)
public class FileConvertServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(FileConvertServiceApplication.class, args);
    }
}
