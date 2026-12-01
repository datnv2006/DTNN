# bca-backend

BCA Backend Project

## Mô tả dự án

Dự án backend cho BCA được xây dựng bằng Spring Boot 3 với kiến trúc microservices, bao gồm:

- **API Gateway**: Cổng vào chính của hệ thống, xử lý routing và load balancing
- **Business Service**: Service xử lý logic nghiệp vụ chính
- **Library modules**: Các thư viện chia sẻ (core, common, data, logging, security, multi-tenant)

## Yêu cầu hệ thống

- **Java**: JDK 21 (chuẩn liên danh — cố định, không dùng bản khác)
- **Gradle**: 8.8 (dùng Gradle Wrapper có sẵn — bản này đã hỗ trợ Java 21)
- **IDE**: IntelliJ IDEA, Eclipse, hoặc VS Code

## Cấu trúc dự án

```
bca-backend/
├── api-gateway/           # API Gateway service
├── business-service/      # Business logic service
├── file-convert-service/  # Convert Office → PDF (LibreOffice/JODConverter), port 8090
├── library/              # Shared libraries
│   ├── fis-core/         # Core utilities
│   ├── fis-common/       # Common components
│   ├── fis-data/         # Data access layer
│   ├── fis-logging/      # Logging utilities
│   ├── fis-security/     # Security components
│   └── fis-multi-tenant/ # Multi-tenant support
├── gradle/               # Gradle wrapper
├── build.gradle.kts      # Root build configuration
├── settings.gradle.kts   # Project settings
└── libs.versions.toml    # Dependency versions
```

## Cài đặt và cấu hình

### 1. Clone dự án

```bash
git clone <repository-url>
cd bca-backend
```



## Chạy dự án

### Sử dụng Gradle Wrapper

#### Chạy toàn bộ dự án (build và test)

```bash
# Windows
.\gradlew.bat build

# Linux/Mac
./gradlew build
```

#### Chạy từng service riêng lẻ

```bash
# Chạy API Gateway
.\gradlew.bat :api-gateway:bootRun

# Chạy Business Service
.\gradlew.bat :business-service:bootRun
```



### Sử dụng IDE

1. **IntelliJ IDEA**:
   - Mở project trong IntelliJ IDEA
   - Chạy file `Application.java` trong từng module
   - Hoặc sử dụng Gradle tool window để chạy tasks

2. **Eclipse**:
   - Import project dưới dạng Gradle project
   - Chạy `Application.java` files

3. **VS Code**:
   - Cài đặt extension Java và Gradle
   - Sử dụng Command Palette để chạy Gradle tasks

## Build và Deploy

### Build JAR files

```bash
# Build toàn bộ project
.\gradlew.bat clean build

# Build từng module
.\gradlew.bat :api-gateway:build
.\gradlew.bat :business-service:build
```



### Deploy

```bash
# Chạy JAR files
java -jar api-gateway/build/libs/api-gateway-1.0.0.jar
java -jar business-service/build/libs/business-service-1.0.0.jar


```

## Testing

### Chạy unit tests

```bash
# Chạy tất cả tests
.\gradlew.bat test

# Chạy tests cho module cụ thể
.\gradlew.bat :api-gateway:test
.\gradlew.bat :business-service:test
```



## Sinh tài liệu: fill DOCX & convert PDF

Chức năng điền dữ liệu vào template `.docx` và convert sang PDF gồm 2 phần:

- **`library/fis-file`** (package `com.fis.file.document`) — fill template + client gọi convert.
- **`file-convert-service`** — microservice riêng chạy **LibreOffice** (qua JODConverter) để render PDF chất lượng cao, giữ đúng layout với docx phức tạp.

### Kiến trúc

```
business-service                          file-convert-service (port 8090)
┌──────────────────────────────┐         ┌───────────────────────────────┐
│ DocumentGenerator (@Service)  │         │ ConverterController            │
│  ├── DocxTemplateFiller       │  HTTP   │  POST /convert/pdf             │
│  │    (docx4j: fill ${KEY} +  │ ──────► │        │                       │
│  │     nhân dòng bảng động)   │multipart│  ConverterServiceImpl          │
│  └── LibreOfficeHttpPdfConverter◄────── │   JODConverter + LibreOffice   │
│       (PdfConverter, gọi HTTP)│  pdf    │                                │
└──────────────────────────────┘         └───────────────────────────────┘
```

> **Lưu ý:** `file-convert-service` cần **LibreOffice** cài trên host chạy service (đã đóng gói sẵn trong Docker image — xem [Deploy file-convert-service](#deploy-file-convert-service)). PDF fidelity cao hơn hẳn convert thuần Java, phù hợp biên bản có bảng/font phức tạp.

`DocumentGenerator` là Spring bean (package `com.fis.file` đã được `ComponentScanConfig` quét sẵn) → chỉ cần inject để dùng ở bất kỳ service nào. Hai hàm public:

| Hàm | Mô tả | Trả về |
|-----|-------|--------|
| `fillDocx(byte[] template, DocxFillData data)` | Chỉ điền dữ liệu vào template | bytes `.docx` |
| `fillToPdf(byte[] template, DocxFillData data, String pdfFilename)` | Điền dữ liệu rồi convert PDF | bytes `.pdf` |

Dữ liệu truyền động qua `DocxFillData` — mỗi biên bản chỉ cần truyền key/value:

```java
DocxFillData data = DocxFillData.create()
    .put("CONTRACT_NO", "HD-2026-001")            // placeholder ${CONTRACT_NO}
    .put("KHACH_HANG", "Công ty ABC")
    .addRow(Map.of("TT", 1, "NOI_DUNG", "Vật tư A", "DVT", "cái"))  // dòng bảng động
    .addRow(Map.of("TT", 2, "NOI_DUNG", "Vật tư B", "DVT", "bộ"));

byte[] pdf = documentGenerator.fillToPdf(templateBytes, data, "bien-ban.pdf");
```

- Cú pháp placeholder trong template: `${KEY}` (key truyền vào có/không có `${}` đều được).
- Dòng bảng động: đặt `${...}` trong 1 dòng của bảng → dòng đó được nhân theo danh sách `rows`.

### Cấu hình (business-service)

```yaml
fis:
  document:
    # enabled: true              # mặc định bật; đặt false ở service không dùng (vd file-convert-service)
    pdf:
      libreoffice:
        base-url: http://10.15.24.72:8090   # URL file-convert-service
        convert-endpoint: /convert/pdf
```

- Bean sinh tài liệu được gate bằng `fis.document.enabled` (mặc định `true`). `file-convert-service` tự đặt `false` để không nạp `DocumentGenerator`/`LibreOfficeHttpPdfConverter` (những bean này cần `RestClientHelper`, vốn tắt trong service đó).

### API test (TestHubController)

Hai endpoint để thử nhanh, upload template + JSON dữ liệu (multipart form-data). Base context path của business-service là `/api`.

| Method | Path | Body (form-data) | Trả về |
|--------|------|------------------|--------|
| POST | `/api/test-hub/doc/docx` | `file` (File, template .docx), `data` (Text, JSON) | file `.docx` đã fill |
| POST | `/api/test-hub/doc/pdf` | `file` (File, template .docx), `data` (Text, JSON) | file `.pdf` |

Định dạng `data`:

```json
{
  "placeholders": { "CONTRACT_NO": "HD-2026-001", "KHACH_HANG": "Công ty ABC" },
  "rows": [
    { "TT": "1", "NOI_DUNG": "Vật tư A", "DVT": "cái" },
    { "TT": "2", "NOI_DUNG": "Vật tư B", "DVT": "bộ" }
  ]
}
```

Ví dụ curl:

```bash
curl -X POST http://localhost:8080/api/test-hub/doc/pdf \
  -H "Authorization: Bearer <token>" \
  -F "file=@bien-ban-nghiem-thu-template.docx" \
  -F "data=<data.json" \
  --output ket-qua.pdf
```

### file-convert-service

Microservice convert Office → PDF bằng LibreOffice (JODConverter). Chạy port **8090**, `security.require-authentication: false`.

| Method | Path | Body | Trả về |
|--------|------|------|--------|
| POST | `/convert/pdf` | `file` (multipart), `filename?` | PDF |
| POST | `/convert?format=<ext>` | `file` (multipart), `format`, `filename?` | file định dạng bất kỳ (pdf/html/txt/odt…) |

Test trực tiếp:

```bash
curl -X POST "http://10.15.24.72:8090/convert/pdf" \
  -F "file=@bien-ban-nghiem-thu-template.docx" --output out.pdf
```

<a id="deploy-file-convert-service"></a>
#### Deploy (Docker)

Dockerfile đóng gói sẵn LibreOffice + font Unicode (`font-noto`, hỗ trợ tiếng Việt).

```bash
# 1. Build jar
./gradlew :file-convert-service:bootJar

# 2. Build image (cần Dockerfile + build/libs/file-convert-service-1.0.0.jar cùng thư mục module)
cd file-convert-service && docker build -t file-convert-service:1.0.0 .

# 3. Run
docker run -d --name file-convert-service --restart unless-stopped \
  -p 8090:8090 file-convert-service:1.0.0

# 4. Health
curl http://localhost:8090/actuator/health   # {"status":"UP"}
```

> Hiện đã deploy ở host dev **10.15.24.72:8090**. business-service trỏ tới qua `fis.document.pdf.libreoffice.base-url`.

## Monitoring và Logging

### Health check endpoints

- API Gateway: `http://localhost:8080/actuator/health`
- Business Service: `http://localhost:8081/actuator/health` (nếu được cấu hình)

### Logging

Logs được cấu hình thông qua module `fis-logging`. Kiểm tra logs trong:
- Console output
- Log files (nếu được cấu hình)

## Troubleshooting

### Lỗi thường gặp

1. **Port đã được sử dụng**:
   ```bash
   # Kiểm tra port đang sử dụng
   netstat -ano | findstr :8080
   
   # Thay đổi port trong application.yml
   server:
     port: 8082
   ```

2. **Lỗi database connection**:
   - Kiểm tra cấu hình database
   - Đảm bảo database server đang chạy
   - Kiểm tra credentials

3. **Lỗi Gradle build**:
   ```bash
   # Clean và rebuild
   .\gradlew.bat clean build --refresh-dependencies
   ```

### Debug mode

```bash
# Chạy với debug mode
.\gradlew.bat :api-gateway:bootRun --debug-jvm
```

## Contributing

1. Tạo branch mới từ `main`
2. Thực hiện thay đổi
3. Chạy tests để đảm bảo không có lỗi
4. Tạo Pull Request
