package com.fis.inventory.service.impl;

import com.fis.approval.resolve.RoleScopeDao;
import com.fis.inventory.constants.AppConstants;
import com.fis.inventory.repository.LotCardDetailRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Cột Thủ kho của thẻ lô hàng (the-lo-hang.md §Nguồn từng cột, vòng 11 Q2): người giữ <b>vai ký Thủ kho</b> của điểm kho
 * ({@code SYNC_POSITION.SIGN_ROLE} + quyền Tác động ở kho — cùng cách tra người ký {@link RoleScopeDao}); điểm kho có nhiều thủ kho
 * thì lấy người đã ghi trên biên bản của lô (BB nghiệm thu bảo quản / BB bàn giao kho — khai ở {@code lot-card.keeper-sources}).
 * Không ai giữ vai mà biên bản có ghi ⇒ lấy người ghi trên biên bản.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class LotCardKeeperResolver {

    /** Một thẻ cần tra: nút kho của thẻ, điểm kho chứa nút, số QĐ. */
    public record Target(String key, Long lotId, Long siteId, String decisionNo) {
    }

    private record LotDecision(Long lotId, String decisionNo) {
    }

    private static final List<String> EXCLUDED = List.of(AppConstants.ApprovalStatus.REJECTED,
            AppConstants.ApprovalStatus.CANCELLED);

    private final LotCardDetailRepository repository;
    private final RoleScopeDao roleScopeDao;
    private final LotCardSettings settings;

    /** Khoá thẻ → tên thủ kho (không xác định được thì không có khoá). */
    public Map<String, String> resolve(Collection<Target> targets) {
        if (targets.isEmpty()) {
            return Map.of();
        }
        Map<LotDecision, String> recorded = recordedKeepers(targets);
        Map<Long, List<String>> siteKeepers = siteKeepers(targets);
        Set<String> usernames = new LinkedHashSet<>(recorded.values());
        siteKeepers.values().forEach(usernames::addAll);
        Map<String, String> fullNames = fullNames(usernames);
        Map<String, String> result = new HashMap<>();
        for (Target target : targets) {
            List<String> holders = siteKeepers.getOrDefault(target.siteId(), List.of()).stream()
                    .map(u -> fullNames.getOrDefault(u, u)).distinct().toList();
            String onRecord = recorded.get(new LotDecision(target.lotId(), target.decisionNo()));
            String name = pick(holders, onRecord == null ? null : fullNames.getOrDefault(onRecord, onRecord));
            if (name != null) {
                result.put(target.key(), name);
            }
        }
        return result;
    }

    /** Một người giữ vai ⇒ người đó; nhiều người (hoặc không ai) ⇒ người ghi trên biên bản; không biên bản ⇒ nối các người giữ vai. */
    static String pick(List<String> holders, String onRecord) {
        if (holders.size() == 1) {
            return holders.get(0);
        }
        if (onRecord != null && !onRecord.isBlank()) {
            return onRecord.trim();
        }
        return holders.isEmpty() ? null : String.join(", ", holders);
    }

    private Map<Long, List<String>> siteKeepers(Collection<Target> targets) {
        String role = settings.keeperSignRole();
        Map<Long, List<String>> keepers = new HashMap<>();
        if (role.isEmpty()) {
            return keepers;
        }
        targets.stream().map(Target::siteId).filter(Objects::nonNull).distinct().forEach(site -> {
            RoleScopeDao.Resolution resolution = roleScopeDao.resolve(site, null, role);
            keepers.put(site, resolution == null ? List.of() : resolution.usernames());
        });
        return keepers;
    }

    /** (lô, số QĐ) → giá trị ô thủ kho trên biên bản mới nhất còn hiệu lực có ghi giá trị. */
    private Map<LotDecision, String> recordedKeepers(Collection<Target> targets) {
        List<LotCardSettings.KeeperSource> sources = settings.keeperSources();
        Set<String> decisions = new LinkedHashSet<>();
        targets.stream().map(Target::decisionNo).filter(Objects::nonNull).forEach(decisions::add);
        Map<LotDecision, String> recorded = new HashMap<>();
        if (sources.isEmpty() || decisions.isEmpty()) {
            return recorded;
        }
        Set<String> docTypes = new LinkedHashSet<>();
        sources.forEach(s -> docTypes.add(s.docType()));
        Map<Long, Object[]> records = new LinkedHashMap<>();
        for (Object[] row : repository.records(docTypes, EXCLUDED, decisions)) {
            records.put(((Number) row[0]).longValue(), row);
        }
        Map<Long, String> values = keeperValues(sources, records);
        Set<LotDecision> wanted = new LinkedHashSet<>();
        targets.forEach(t -> wanted.add(new LotDecision(t.lotId(), t.decisionNo())));
        for (Object[] row : records.values()) {
            String value = values.get(((Number) row[0]).longValue());
            if (value == null) {
                continue;
            }
            for (Long lot : lots(row[3])) {
                LotDecision key = new LotDecision(lot, Objects.toString(row[2], "").trim());
                if (wanted.contains(key)) {
                    recorded.putIfAbsent(key, value);
                }
            }
        }
        return recorded;
    }

    /** Biên bản → giá trị thủ kho (ô đầu biên bản, hoặc dòng đầu có giá trị của lưới) theo nguồn khai cho loại biên bản. */
    private Map<Long, String> keeperValues(List<LotCardSettings.KeeperSource> sources, Map<Long, Object[]> records) {
        Map<Long, String> values = new HashMap<>();
        for (LotCardSettings.KeeperSource source : sources) {
            List<Long> ids = records.values().stream()
                    .filter(r -> source.docType().equalsIgnoreCase(Objects.toString(r[1], "")))
                    .map(r -> ((Number) r[0]).longValue()).toList();
            if (ids.isEmpty()) {
                continue;
            }
            List<Object[]> rows = source.gridKey() == null ? repository.headerValues(ids, source.fieldKey())
                    : repository.gridValues(ids, source.gridKey(), source.fieldKey());
            for (Object[] row : rows) {
                String value = Objects.toString(row[1], "").trim();
                if (!value.isEmpty()) {
                    values.putIfAbsent(((Number) row[0]).longValue(), value);
                }
            }
        }
        return values;
    }

    private Map<String, String> fullNames(Set<String> usernames) {
        Map<String, String> names = new HashMap<>();
        if (usernames.isEmpty()) {
            return names;
        }
        for (Object[] row : repository.userNames(usernames)) {
            String full = Objects.toString(row[1], "").trim();
            if (!full.isEmpty()) {
                names.put(Objects.toString(row[0]), full);
            }
        }
        return names;
    }

    /** Ô Lô có thể chứa nhiều id cách dấu phẩy (BB bàn giao kho); phần không phải số bị bỏ. */
    static List<Long> lots(Object value) {
        List<Long> lots = new ArrayList<>();
        for (String part : Objects.toString(value, "").split(",")) {
            String trimmed = part.trim();
            if (trimmed.matches("\\d{1,18}")) {
                lots.add(Long.parseLong(trimmed));
            }
        }
        return lots;
    }
}
