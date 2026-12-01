package com.fis.configengine.service.impl;

import com.fis.configengine.constants.AppConstants;
import com.fis.configengine.dto.DocSignatureDto;
import com.fis.configengine.entity.DocSignature;
import com.fis.configengine.model.mapper.DocSignatureMapper;
import com.fis.configengine.repository.DocSignatureRepository;
import com.fis.configengine.service.DocSignatureService;
import com.fis.core.util.CoreUtils;
import com.fis.data.service.impl.BaseServiceImpl;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanWrapper;
import org.springframework.beans.BeanWrapperImpl;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.beans.PropertyDescriptor;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Nghiệp vụ Chữ ký của chứng từ dùng chung (DOC_SIGNATURE).
 * FE gửi cả khối ký trong 1 lần ghi; BE so theo SIGN_ROLE để chỉ thêm / sửa / xoá ô thật sự đổi.
 */
@Slf4j
@Service
@Transactional
@RequiredArgsConstructor
public class DocSignatureServiceImpl
        extends BaseServiceImpl<DocSignature, Long, DocSignatureRepository>
        implements DocSignatureService {

    /**
     * Service này CHỈ ký chứng từ nghiệp vụ nên {@code OWNER_TABLE} là hằng số, không nhận từ
     * caller — truyền tay là có cơ hội ghi sai giá trị mà {@code UK(OWNER_TABLE, OWNER_ID,
     * SIGN_ROLE)} không bắt được (giá trị sai vẫn unique). Chuỗi ký của bản báo cáo động dùng
     * {@code OWNER_TABLE='REPORT_INSTANCE'} và nằm ở {@code report-service}.
     */
    private static final String OWNER_TABLE = AppConstants.DocOwnerTable.DOC_HEADER;

    /** Thuộc tính không phải nội dung ô ký: khoá + audit, không chép khi cập nhật. */
    private static final Set<String> NOT_CONTENT = Set.of("class", "id", "ownerTable", "ownerId", "signRole",
            "createdAt", "createdBy", "updatedAt", "updatedBy");

    /**
     * Cột KẾT QUẢ KÝ: chỉ luồng ký duyệt phía máy chủ ghi ({@code SignatureStore} của fis-approval, callback hệ thống thứ 3).
     * Client chỉ gửi khối chữ ký nhập tay trên bản nháp (họ tên, chức vụ, thứ tự) nên các cột này của client bị bỏ: trước
     * đây gửi {@code signResult=SIGNED} là hiện "Đã ký số" không có chữ ký thật (review 02/11).
     */
    private static final Set<String> SIGNING_RESULT = Set.of("signResult", "rejectReason", "signedAt", "signMode",
            "hashAlgorithm", "signedHash", "signatureValue", "certType", "certificateNo", "extRef");

    private final DocSignatureMapper docSignatureMapper;

    @Override
    @Transactional(readOnly = true)
    public List<DocSignatureDto> getSignatures(Long docHeaderId) {
        log.info("Lấy chữ ký chứng từ: docHeaderId={}", docHeaderId);
        return docSignatureMapper.toDtos(
                repo.findByOwnerTableAndOwnerIdOrderBySignOrderAscIdAsc(OWNER_TABLE, docHeaderId));
    }

    /**
     * Ghi ô ký theo khoá {@code SIGN_ROLE}: ô đã lưu chỉ cập nhật khi đổi nội dung (giữ CREATED_*),
     * ô mới thì thêm, ô không còn gửi lên thì xoá.
     */
    @Override
    public void replaceSignatures(Long docHeaderId, List<DocSignatureDto> signatures) {
        log.info("Bắt đầu lưu chữ ký chứng từ: docHeaderId={}, số dòng={}",
                docHeaderId, signatures == null ? 0 : signatures.size());
        Map<String, DocSignature> leftover = new HashMap<>();
        for (DocSignature saved : repo.findByOwnerTableAndOwnerIdOrderBySignOrderAscIdAsc(OWNER_TABLE, docHeaderId)) {
            leftover.put(saved.getSignRole(), saved);
        }
        String username = CoreUtils.getUsername();
        LocalDateTime now = LocalDateTime.now(ZoneId.systemDefault());
        for (DocSignatureDto dto : signatures == null ? List.<DocSignatureDto>of() : signatures) {
            DocSignature incoming = docSignatureMapper.toEntity(dto);
            DocSignature saved = leftover.remove(incoming.getSignRole());
            if (saved == null) {
                clearSigningResult(incoming);
                incoming.setId(null);
                incoming.setOwnerTable(OWNER_TABLE);
                incoming.setOwnerId(docHeaderId);
                incoming.setCreatedAt(now);
                incoming.setCreatedBy(username);
                incoming.setUpdatedAt(null);
                incoming.setUpdatedBy(null);
                repo.save(incoming);
                // Dòng đã có kết quả ký do máy chủ ghi: khối client gửi không sửa được.
            } else if (saved.getSignResult() == null && copyChanged(incoming, saved)) {
                saved.setUpdatedAt(now);
                saved.setUpdatedBy(username);
                repo.save(saved);
            }
        }
        // Khoá thêm mới không trùng khoá bị xoá nên không vỡ UNIQUE của DOC_SIGNATURE dù Hibernate chạy INSERT trước DELETE.
        // Dòng đã có kết quả ký (máy chủ ghi) không xoá theo khối client gửi.
        repo.deleteAll(leftover.values().stream().filter(s -> s.getSignResult() == null).toList());
        log.info("Lưu chữ ký chứng từ thành công: docHeaderId={}", docHeaderId);
    }

    private static void clearSigningResult(DocSignature row) {
        BeanWrapper w = new BeanWrapperImpl(row);
        SIGNING_RESULT.forEach(name -> w.setPropertyValue(name, null));
    }

    /** Chép mọi cột nội dung (trừ khoá, cột audit, cột kết quả ký) sang ô đã lưu; trả {@code true} khi có gì đổi. */
    private static boolean copyChanged(DocSignature from, DocSignature to) {
        BeanWrapper src = new BeanWrapperImpl(from);
        BeanWrapper dst = new BeanWrapperImpl(to);
        boolean changed = false;
        for (PropertyDescriptor pd : src.getPropertyDescriptors()) {
            String name = pd.getName();
            if (NOT_CONTENT.contains(name) || SIGNING_RESULT.contains(name) || !src.isReadableProperty(name)
                    || !dst.isWritableProperty(name)) {
                continue;
            }
            Object value = src.getPropertyValue(name);
            if (!StoredValues.same(value, dst.getPropertyValue(name))) {
                dst.setPropertyValue(name, value);
                changed = true;
            }
        }
        return changed;
    }

    // Ghi dòng ký của từng bước duyệt (ký trong hệ thống / từ chối) do library/fis-approval phụ trách —
    // {@code SignatureStore} ghi thẳng vào DOC_SIGNATURE qua JDBC, không qua service này.
}
