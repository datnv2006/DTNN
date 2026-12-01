import io
import os

B = os.path.join(os.path.dirname(os.path.abspath(__file__)), 'src', 'main', 'java', 'com', 'fis', 'quality')
R = os.path.join(os.path.dirname(os.path.abspath(__file__)), 'src', 'main', 'resources', 'messages')

# =============== 1. Entity: REJECT_REASON ===============
p = os.path.join(B, 'entity', 'QualityInspection.java')
s = io.open(p, encoding='utf-8').read()
assert 'rejectReason' not in s
anchor = '    @Column(name = "CREATED_BY", length = 100)'
assert anchor in s
s = s.replace(anchor, '''    /**
     * Lý do từ chối — chỉ có nghĩa khi APPROVAL_STATUS = TuChoi (thêm 2026-09-14).
     *
     * KHÔNG dùng chung cột NOTE: đó là ghi chú nghiệp vụ của người lập, ghi đè lên là xóa dữ liệu
     * của họ.
     */
    @Column(name = "REJECT_REASON", length = 1000)
    private String rejectReason;

''' + anchor, 1)
io.open(p, 'w', encoding='utf-8', newline='').write(s)

# =============== 2. DTO ===============
p = os.path.join(B, 'dto', 'QualityInspectionDto.java')
s = io.open(p, encoding='utf-8').read()
assert 'rejectReason' not in s
old = '    private String approvalStatus;'
assert old in s
s = s.replace(old, old + '\n    /** Lý do từ chối — CHỈ ĐỌC với create/update, chỉ endpoint /reject mới đặt được. */\n'
                        '    private String rejectReason;', 1)
io.open(p, 'w', encoding='utf-8', newline='').write(s)

# =============== 3. Service interface ===============
p = os.path.join(B, 'service', 'QualityInspectionService.java')
s = io.open(p, encoding='utf-8').read()
assert 'submit(' not in s
idx = s.rstrip().rfind('}')
s = s.rstrip()[:idx] + '''
    /**
     * Gửi duyệt: DuThao/TuChoi -> ChoDuyet.
     *
     * <p>Nhận kèm hình thức gửi duyệt (trong hệ thống hay bên ngoài, số + ngày văn bản đã duyệt) —
     * cùng khuôn với {@code BusinessMinutesService.submit}.</p>
     */
    QualityInspectionDto submit(Long id, QualityInspectionDto dto);

    /** Phê duyệt: ChoDuyet -> DaDuyet, ghi ngày duyệt. */
    QualityInspectionDto approve(Long id);

    /** Từ chối: ChoDuyet -> TuChoi, bắt buộc có lý do. */
    QualityInspectionDto reject(Long id, String reason);
''' + '}\n'
io.open(p, 'w', encoding='utf-8', newline='').write(s)

# =============== 4. Service impl ===============
p = os.path.join(B, 'service', 'impl', 'QualityInspectionServiceImpl.java')
s = io.open(p, encoding='utf-8').read()
assert 'STATUS_PENDING' not in s

# Hằng trạng thái — đặt ngay đầu thân lớp
import re
m = re.search(r'public class QualityInspectionServiceImpl implements QualityInspectionService \{\n', s)
assert m
s = s[:m.end()] + '''
    /**
     * Trạng thái duyệt — CÙNG bộ mã với biên bản (`BusinessMinutesServiceImpl`).
     *
     * Lệch mã giữa hai bảng là FE phải rẽ nhánh theo bảng khi vẽ badge và khi chặn nút.
     */
    private static final String STATUS_DRAFT = "DuThao";
    private static final String STATUS_PENDING = "ChoDuyet";
    private static final String STATUS_APPROVED = "DaDuyet";
    private static final String STATUS_REJECTED = "TuChoi";
''' + s[m.end():]

# 3 method mới — chèn trước method private đầu tiên, nếu không có thì chèn cuối lớp
add = '''
    @Override
    public QualityInspectionDto submit(Long id, QualityInspectionDto dto) {
        log.info("Gửi duyệt phiếu kiểm tra chất lượng: id={}", id);
        QualityInspection entity = findOrThrow(id);
        // Chỉ bản nháp hoặc bản bị từ chối mới gửi (lại) được — ẩn nút trên UI không ngăn được
        // request gọi thẳng.
        if (!STATUS_DRAFT.equals(entity.getApprovalStatus())
                && !STATUS_REJECTED.equals(entity.getApprovalStatus())) {
            throw new ValidationException(messageHelper.getMessage("qualityInspection.validation.submit.invalidStatus"));
        }
        if (dto != null) {
            entity.setSignSubmitMode(dto.getSignSubmitMode());
            entity.setExtApprovalNo(dto.getExtApprovalNo());
            entity.setExtApprovalDate(dto.getExtApprovalDate());
        }
        // Gửi lại sau khi bị từ chối: xóa lý do cũ, nếu không phiếu đang chờ duyệt vẫn hiện lý do
        // từ chối của vòng trước.
        entity.setRejectReason(null);
        entity.setApprovalStatus(STATUS_PENDING);
        entity.setUpdatedAt(LocalDateTime.now());
        entity.setUpdatedBy(CoreUtils.getUsername());
        repository.save(entity);
        log.info("Gửi duyệt phiếu kiểm tra chất lượng thành công: id={}", id);
        return getQualityInspectionById(id);
    }

    @Override
    public QualityInspectionDto approve(Long id) {
        log.info("Phê duyệt phiếu kiểm tra chất lượng: id={}", id);
        QualityInspection entity = findOrThrow(id);
        if (!STATUS_PENDING.equals(entity.getApprovalStatus())) {
            throw new ValidationException(messageHelper.getMessage("qualityInspection.validation.approve.invalidStatus"));
        }
        entity.setApprovalStatus(STATUS_APPROVED);
        entity.setApprovedDate(LocalDate.now());
        entity.setRejectReason(null);
        entity.setUpdatedAt(LocalDateTime.now());
        entity.setUpdatedBy(CoreUtils.getUsername());
        repository.save(entity);
        log.info("Phê duyệt phiếu kiểm tra chất lượng thành công: id={}", id);
        return getQualityInspectionById(id);
    }

    @Override
    public QualityInspectionDto reject(Long id, String reason) {
        log.info("Từ chối phiếu kiểm tra chất lượng: id={}", id);
        if (ValidationUtils.isNullOrEmpty(reason)) {
            throw new ValidationException(messageHelper.getMessage("qualityInspection.validation.reject.reasonRequired"));
        }
        QualityInspection entity = findOrThrow(id);
        if (!STATUS_PENDING.equals(entity.getApprovalStatus())) {
            throw new ValidationException(messageHelper.getMessage("qualityInspection.validation.reject.invalidStatus"));
        }
        entity.setApprovalStatus(STATUS_REJECTED);
        entity.setRejectReason(reason.trim());
        entity.setUpdatedAt(LocalDateTime.now());
        entity.setUpdatedBy(CoreUtils.getUsername());
        repository.save(entity);
        log.info("Từ chối phiếu kiểm tra chất lượng thành công: id={}", id);
        return getQualityInspectionById(id);
    }

    /** Lấy bản ghi hoặc ném lỗi nghiệp vụ — dùng chung cho 3 bước duyệt. */
    private QualityInspection findOrThrow(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new ValidationException(
                        messageHelper.getMessage("qualityInspection.notFound")));
    }
'''
idx = s.rstrip().rfind('}')
s = s.rstrip()[:idx] + add + '}\n'

for imp, after in (('import java.time.LocalDate;', 'import java.time.LocalDateTime;'),):
    if imp not in s:
        s = s.replace(after, imp + '\n' + after, 1)
io.open(p, 'w', encoding='utf-8', newline='').write(s)

# =============== 5. Controller ===============
p = os.path.join(B, 'controller', 'QualityInspectionController.java')
s = io.open(p, encoding='utf-8').read()
assert '/submit' not in s
idx = s.rstrip().rfind('}')
s = s.rstrip()[:idx] + '''
    @PutMapping("/{id}/submit")
    @Operation(summary = "Gửi duyệt phiếu kiểm tra chất lượng (DuThao/TuChoi -> ChoDuyet)")
    public ResponseEntity<Object> submit(
            @PathVariable("id") Long id,
            @RequestBody(required = false) QualityInspectionDto dto) {
        return ResponseBuilder.ok(qualityInspectionService.submit(id, dto));
    }

    @PutMapping("/{id}/approve")
    @Operation(summary = "Phê duyệt phiếu kiểm tra chất lượng (ChoDuyet -> DaDuyet)")
    public ResponseEntity<Object> approve(@PathVariable("id") Long id) {
        return ResponseBuilder.ok(qualityInspectionService.approve(id));
    }

    @PutMapping("/{id}/reject")
    @Operation(summary = "Từ chối phiếu kiểm tra chất lượng (ChoDuyet -> TuChoi), bắt buộc có lý do")
    public ResponseEntity<Object> reject(
            @PathVariable("id") Long id,
            @RequestBody BusinessMinutesRejectRequest request) {
        return ResponseBuilder.ok(
                qualityInspectionService.reject(id, request == null ? null : request.getReason()));
    }
''' + '}\n'
if 'BusinessMinutesRejectRequest' not in s.split('public class')[0]:
    s = s.replace('import com.fis.quality.dto.QualityInspectionDto;',
                  'import com.fis.quality.dto.QualityInspectionDto;\n'
                  'import com.fis.quality.model.request.BusinessMinutesRejectRequest;', 1)
io.open(p, 'w', encoding='utf-8', newline='').write(s)

# =============== 6. Message keys ===============
VI = [
    ('qualityInspection.validation.submit.invalidStatus',
     'Chỉ phiếu ở trạng thái Dự thảo hoặc Từ chối mới được gửi duyệt'),
    ('qualityInspection.validation.approve.invalidStatus', 'Chỉ phiếu đang Chờ duyệt mới được phê duyệt'),
    ('qualityInspection.validation.reject.invalidStatus', 'Chỉ phiếu đang Chờ duyệt mới được từ chối'),
    ('qualityInspection.validation.reject.reasonRequired', 'Vui lòng nhập lý do từ chối'),
]
EN = [
    ('qualityInspection.validation.submit.invalidStatus',
     'Only draft or rejected records can be submitted for approval'),
    ('qualityInspection.validation.approve.invalidStatus', 'Only pending records can be approved'),
    ('qualityInspection.validation.reject.invalidStatus', 'Only pending records can be rejected'),
    ('qualityInspection.validation.reject.reasonRequired', 'Rejection reason is required'),
]
ESC = chr(92) + 'u%04X'


def esc(v):
    return ''.join(c if ord(c) < 128 else ESC % ord(c) for c in v)


def patch_msg(fname, table):
    path = os.path.join(R, fname)
    text = io.open(path, encoding='utf-8').read()
    anchor = 'qualityInspection.validation.duplicate='
    i = text.index(anchor)
    j = text.index('\n', i) + 1
    add_lines = ''.join('%s=%s\n' % (k, esc(v)) for k, v in table if (k + '=') not in text)
    io.open(path, 'w', encoding='utf-8', newline='').write(text[:j] + add_lines + text[j:])


patch_msg('messages_vi.properties', VI)
patch_msg('messages.properties', EN)
print('patched inspection workflow')
