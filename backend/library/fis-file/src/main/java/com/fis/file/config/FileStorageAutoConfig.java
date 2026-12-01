package com.fis.file.config;

import com.fis.core.constants.CoreBeanNames;
import com.fis.core.util.ApplicationContextUtils;
import com.fis.file.config.properties.FileStorageProperties;
import com.fis.file.constants.FileStorageBeanNames;
import com.fis.file.service.FileStorageManager;
import com.fis.file.service.FileStorageService;
import com.fis.file.service.impl.CephFileStorage;
import com.fis.file.service.impl.DefaultFileStorageManager;
import com.fis.file.service.impl.MinioFileStorage;
import com.fis.file.service.impl.S3FileStorage;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.DependsOn;
import org.springframework.context.annotation.Primary;
import org.springframework.util.StringUtils;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * @author Phuc Vu Minh
 * @since 07/09/2025
 */
@AutoConfiguration
@RequiredArgsConstructor
public class FileStorageAutoConfig {
    
    private final FileStorageProperties props;
    
    @Bean(FileStorageBeanNames.FILE_STORAGE_SERVICES)
    public Map<String, FileStorageService> fileStorageServices() {
        Map<String, FileStorageService> services = new LinkedHashMap<>();
        props.getStorages().forEach((id, cfg) -> {
            // switch exhaustive trên enum: thêm provider mới mà quên nhánh ở đây là LỖI BIÊN DỊCH,
            // không phải hỏng im lặng lúc chạy.
            //
            // Mỗi provider một implementation ĐỘC LẬP. CephFileStorage tuy gần giống
            // S3FileStorage (cùng phương ngữ S3, cùng AWS SDK) nhưng cố ý không kế thừa: production
            // chạy 100% MinIO, và các thay đổi phía Ceph không được có đường chạm vào đường S3.
            // Bộ dò lệch giữa hai file là src/test/java/com/fis/file/compat chạy với
            // COMPAT_PROVIDER=s3 rồi COMPAT_PROVIDER=ceph — xem javadoc CephFileStorage.
            FileStorageService service = switch (cfg.getProvider()) {
                case MINIO -> new MinioFileStorage(cfg);
                case S3 -> new S3FileStorage(cfg);
                case CEPH -> new CephFileStorage(cfg);
            };
            services.put(id, service);
        });
        
        return services;
    }
    
    @Bean
    @DependsOn(CoreBeanNames.APPLICATION_CONTEXT_UTILS)
    public FileStorageManager fileStorageManager() {
        Map<String, FileStorageService> services = new LinkedHashMap<>();
        props.getStorages().forEach((id, cfg) -> {
            final String beanName = FileStorageBeanNames.Prefix.FILE_STORAGE_SERVICE + id;
            FileStorageService proxied = ApplicationContextUtils.getBean(beanName, FileStorageService.class);
            services.put(id, proxied);
        });
        return new DefaultFileStorageManager(props.getDefaultStorage(), services);
    }
    
    /**
     * Primary bean for quick `@Autowired FileStorageService`.
     */
    @Primary
    @Bean(FileStorageBeanNames.DEFAULT_FILE_STORAGE_SERVICE)
    public FileStorageService fileStorageService(FileStorageManager manager) {
        Map<String, FileStorageService> all = manager.getAll();
        if (all.isEmpty()) {
            return null;
        }
        
        String id = props.getDefaultStorage();
        if (!StringUtils.hasText(id) || !all.containsKey(id)) {
            id = all.keySet().iterator().next();
        }
        return all.get(id);
    }
}
