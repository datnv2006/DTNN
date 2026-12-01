package com.fis.fakesms;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;

import org.springframework.stereotype.Component;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Hộp thư đi của gateway giả: mỗi ngày một file {@code sms-yyyy-MM-dd.jsonl}, mỗi tin một dòng JSON.
 *
 * <p>JSONL thay vì một mảng JSON: ghi nối đuôi không phải đọc lại cả file, và {@code tail -f} /
 * {@code grep} đọc được ngay trên host.
 */
@Component
public class SmsOutboxStore {

    private static final TypeReference<Map<String, Object>> RECORD = new TypeReference<>() { };

    private final Path dataDir;
    private final ObjectMapper mapper;

    public SmsOutboxStore(FakeSmsProperties props, ObjectMapper mapper) throws IOException {
        this.dataDir = props.dataDir();
        this.mapper = mapper;
        Files.createDirectories(dataDir);
    }

    /** Đường dẫn file của một ngày. Nhận {@link LocalDate} nên không thể trỏ ra ngoài thư mục dữ liệu. */
    public Path file(LocalDate date) {
        return dataDir.resolve("sms-" + date + ".jsonl");
    }

    public synchronized void append(LocalDate date, Map<String, Object> entry) {
        try {
            String line = mapper.writeValueAsString(entry) + "\n";
            Files.writeString(file(date), line, StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException ex) {
            throw new UncheckedIOException("Không ghi được hộp thư đi " + file(date), ex);
        }
    }

    /** Tin của một ngày, MỚI NHẤT trước, lọc theo điều kiện, tối đa {@code limit} dòng. */
    public List<Map<String, Object>> read(LocalDate date, Predicate<Map<String, Object>> filter, int limit) {
        Path f = file(date);
        if (!Files.exists(f)) {
            return List.of();
        }
        List<String> lines;
        try {
            lines = Files.readAllLines(f, StandardCharsets.UTF_8);
        } catch (IOException ex) {
            throw new UncheckedIOException("Không đọc được " + f, ex);
        }
        Collections.reverse(lines);
        List<Map<String, Object>> out = new ArrayList<>();
        for (String line : lines) {
            Optional<Map<String, Object>> rec = parseLine(line).filter(filter);
            if (rec.isPresent()) {
                out.add(rec.get());
                if (out.size() >= limit) {
                    break;
                }
            }
        }
        return out;
    }

    /** Dòng trống hoặc hỏng (ghi dở lúc container bị kill) trả rỗng — bỏ qua, không làm chết cả trang. */
    private Optional<Map<String, Object>> parseLine(String line) {
        if (line.isBlank()) {
            return Optional.empty();
        }
        try {
            return Optional.ofNullable(mapper.readValue(line, RECORD));
        } catch (JsonProcessingException ex) {
            return Optional.empty();
        }
    }
}
