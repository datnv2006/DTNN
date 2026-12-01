package com.fis.fakesms;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * Gateway SMS GIẢ cho môi trường DEV (14/10/2026): nhận tin như một nhà cung cấp SMS brandname, KHÔNG
 * gửi đi đâu, ghi mỗi tin thành một dòng JSON vào file theo ngày để bên tích hợp kiểm lại được.
 *
 * <p>notify-service gọi tới qua điểm kết nối {@code ITG_ENDPOINT} như gateway thật — đổi sang nhà cung
 * cấp thật chỉ là đổi điểm kết nối, không sửa code.
 */
@SpringBootApplication
@ConfigurationPropertiesScan
public class FakeSmsGatewayApplication {

    public static void main(String[] args) {
        SpringApplication.run(FakeSmsGatewayApplication.class, args);
    }
}
