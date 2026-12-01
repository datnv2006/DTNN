package com.fis.category.service.impl;

import com.business.common.entity.SyncOrgUnit;
import com.business.common.entity.SyncPosition;
import com.business.common.repository.SyncOrgUnitRepository;
import com.business.common.repository.SyncPositionRepository;
import com.fis.category.dto.KeycloakUserDto;
import com.fis.category.dto.SyncOrgUnitOptionDto;
import com.fis.category.dto.SyncPositionOptionDto;
import com.fis.category.model.mapper.KeycloakUserOptionMapper;
import com.fis.category.model.request.KeycloakUserFilterRequest;
import com.fis.category.model.request.KeycloakUserRequest;
import com.fis.category.service.KeycloakUserService;
import com.fis.common.model.Pagination;
import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;
import com.fis.core.exception.BadRequestException;
import com.fis.core.exception.NotFoundException;
import com.fis.core.helper.MessageHelper;
import com.fis.security.config.properties.KeycloakProperties;
import com.fis.security.service.KeycloakS2STokenService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

@Slf4j
@Service
public class KeycloakUserServiceImpl implements KeycloakUserService {

    private static final int MAX_PAGE_SIZE = 100;
    /** Byte, không phải ký tự: DB AL32UTF8 + NLS_LENGTH_SEMANTICS=BYTE (đo 05/10), chữ có dấu chiếm 2-3 byte. */
    private static final int MAX_FULL_NAME_BYTES = 255;
    private static final int MAX_USERNAME_BYTES = 100;
    private static final int MAX_REASON_LENGTH = 200;
    private static final Integer ACTIVE = 1;
    private static final String POSITION_ATTRIBUTE = "positionId";
    private static final String ORG_UNIT_ATTRIBUTE = "orgUnitId";
    private static final String ATTRIBUTES_KEY = "attributes";
    private static final String EMAIL_FIELD = "email";
    private static final String USERNAME_FIELD = "username";
    private static final String ADMIN_PATH_SEGMENT = "admin";
    private static final String REALMS_PATH_SEGMENT = "realms";
    private static final String USERS_PATH_SEGMENT = "users";
    private static final List<String> KEYCLOAK_REASON_FIELDS = List.of("error_description", "errorMessage", "error");
    private static final ParameterizedTypeReference<List<Map<String, Object>>> USERS_TYPE =
            new ParameterizedTypeReference<>() { };
    private static final ParameterizedTypeReference<Map<String, Object>> USER_TYPE =
            new ParameterizedTypeReference<>() { };

    private final RestClient restClient;
    private final KeycloakS2STokenService tokenService;
    private final SyncPositionRepository positionRepository;
    private final SyncOrgUnitRepository orgUnitRepository;
    private final KeycloakUserOptionMapper optionMapper;
    private final KeycloakSyncUserWriter syncUserWriter;
    private final MessageHelper messageHelper;
    private final String adminBaseUrl;
    private final String realm;

    public KeycloakUserServiceImpl(RestClient.Builder restClientBuilder,
                                   KeycloakS2STokenService tokenService,
                                   KeycloakProperties keycloakProperties,
                                   SyncPositionRepository positionRepository,
                                   SyncOrgUnitRepository orgUnitRepository,
                                   KeycloakUserOptionMapper optionMapper,
                                   KeycloakSyncUserWriter syncUserWriter,
                                   MessageHelper messageHelper) {
        this.restClient = restClientBuilder.build();
        this.tokenService = tokenService;
        this.positionRepository = positionRepository;
        this.orgUnitRepository = orgUnitRepository;
        this.optionMapper = optionMapper;
        this.syncUserWriter = syncUserWriter;
        this.messageHelper = messageHelper;

        String issuerUri = keycloakProperties.getIssuerUri();
        String realmMarker = "/" + REALMS_PATH_SEGMENT + "/";
        if (!StringUtils.hasText(issuerUri)) {
            throw new IllegalStateException("usersManagement.issuer-uri phải có dạng .../realms/{realm}");
        }
        int realmIndex = issuerUri.lastIndexOf(realmMarker);
        if (realmIndex < 0) {
            throw new IllegalStateException("usersManagement.issuer-uri phải có dạng .../realms/{realm}");
        }
        String realmPath = issuerUri.substring(realmIndex + realmMarker.length());
        if (!StringUtils.hasText(realmPath)) {
            throw new IllegalStateException("usersManagement.issuer-uri phải có dạng .../realms/{realm}");
        }
        this.adminBaseUrl = issuerUri.substring(0, realmIndex);
        this.realm = stripTrailingSlashes(realmPath);
    }

    @Override
    public PageableResponse<KeycloakUserDto> search(SearchRequest<KeycloakUserFilterRequest> request) {
        SearchRequest<KeycloakUserFilterRequest> searchRequest = request == null ? new SearchRequest<>() : request;
        KeycloakUserFilterRequest filter = searchRequest.getFilter() == null
            ? new KeycloakUserFilterRequest() : searchRequest.getFilter();
        Pagination pagination = searchRequest.getPagination();
        long requestedPage = pagination == null ? 0 : (long) pagination.getPage() - 1;
        int pageNumber = (int) Math.max(0, requestedPage);
        int pageSize = pagination == null ? 10 : pagination.getSize();
        if (pageSize < 1 || pageSize > MAX_PAGE_SIZE || (long) pageNumber * pageSize > Integer.MAX_VALUE) {
            throw new BadRequestException(messageHelper.getMessage("usersManagement.validation.pagination"));
        }
        int first = pageNumber * pageSize;
        try {
            List<Map<String, Object>> users = restClient.get()
                .uri(usersUri(filter, first, pageSize))
                    .headers(this::addAuthorization)
                    .retrieve()
                    .body(USERS_TYPE);
            Long totalElements = restClient.get()
                .uri(usersCountUri(filter))
                .headers(this::addAuthorization)
                .retrieve()
                .body(Long.class);
            List<KeycloakUserDto> content = mapUsers(users == null ? List.of() : users);
            long total = totalElements == null ? 0 : totalElements;
            return PageableResponse.<KeycloakUserDto>builder()
                .content(content)
                .pageNumber(pageNumber)
                .pageSize(pageSize)
                .totalPages((int) Math.ceil((double) total / pageSize))
                .totalElements(total)
                .numberOfElements(content.size())
                .build();
        } catch (HttpClientErrorException e) {
            throw translate(e, null);
        } catch (RestClientException e) {
            throw providerUnavailable(e);
        }
    }

    @Override
    public KeycloakUserDto getById(String id) {
        requireId(id);
        return mapUser(loadUser(id));
    }

    @Override
    public KeycloakUserDto create(KeycloakUserRequest request) {
        validate(request, true);
        Map<String, Object> representation = new LinkedHashMap<>();
        representation.put(USERNAME_FIELD, request.getUsername().trim());
        representation.put(EMAIL_FIELD, request.getEmail().trim());
        representation.put("enabled", true);
        putFullName(representation, request);
        representation.put(ATTRIBUTES_KEY, mergeAttributes(null, request));
        representation.put("credentials", List.of(Map.of(
                "type", "password",
                "value", request.getPassword(),
                "temporary", false)));

        String id;
        try {
            URI location = restClient.post()
                    .uri(usersUri(null, null, null))
                    .headers(this::addAuthorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(representation)
                    .retrieve()
                    .toBodilessEntity()
                    .getHeaders()
                    .getLocation();
            if (location == null || !StringUtils.hasText(location.getPath())) {
                throw new IllegalStateException("Keycloak không trả về ID của user vừa tạo");
            }
            id = stripTrailingSlashes(location.getPath());
            id = id.substring(id.lastIndexOf('/') + 1);
            log.info("Đã tạo user trên Keycloak: username={}", request.getUsername());
        } catch (HttpClientErrorException e) {
            throw translate(e, null);
        } catch (RestClientException e) {
            throw providerUnavailable(e);
        }

        KeycloakUserDto created;
        try {
            created = getById(id);
            syncUserWriter.upsert(created);
        } catch (RuntimeException e) {
            // Đọc lại hoặc ghi SYNC_USER lỗi thì gỡ user vừa tạo, để 2 bên không lệch và tạo lại không vướng 409.
            log.error("Không ghi được SYNC_USER cho user mới, gỡ user khỏi Keycloak: username={}", request.getUsername(), e);
            deleteQuietly(id);
            throw new BadRequestException(messageHelper.getMessage("usersManagement.sync.failed"), e);
        }
        return created;
    }

    @Override
    public KeycloakUserDto update(KeycloakUserRequest request) {
        validate(request, false);
        requireId(request.getId());
        Map<String, Object> representation = new LinkedHashMap<>(loadUser(request.getId()));
        representation.put(USERNAME_FIELD, request.getUsername().trim());
        representation.put(EMAIL_FIELD, request.getEmail().trim());
        putFullName(representation, request);
        representation.put(ATTRIBUTES_KEY, mergeAttributes(representation.get(ATTRIBUTES_KEY), request));
        if (StringUtils.hasText(request.getPassword())) {
            representation.put("credentials", List.of(Map.of(
                    "type", "password",
                    "value", request.getPassword(),
                    "temporary", false)));
        }

        try {
            restClient.put()
                    .uri(userUri(request.getId()))
                    .headers(this::addAuthorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(representation)
                    .retrieve()
                    .toBodilessEntity();
            log.info("Đã cập nhật user trên Keycloak: id={}, username={}", request.getId(), request.getUsername());
        } catch (HttpClientErrorException e) {
            throw translate(e, request.getId());
        } catch (RestClientException e) {
            throw providerUnavailable(e);
        }

        KeycloakUserDto updated = getById(request.getId());
        try {
            syncUserWriter.upsert(updated);
        } catch (RuntimeException e) {
            log.error("Đã cập nhật Keycloak nhưng không ghi được SYNC_USER: username={}", updated.getUsername(), e);
            throw new BadRequestException(messageHelper.getMessage("usersManagement.sync.failed"), e);
        }
        return updated;
    }

    @Override
    public void delete(String id) {
        requireId(id);
        String username = stringValue(loadUser(id).get(USERNAME_FIELD));
        try {
            restClient.delete()
                    .uri(userUri(id))
                    .headers(this::addAuthorization)
                    .retrieve()
                    .toBodilessEntity();
            log.info("Đã xóa user trên Keycloak: id={}", id);
        } catch (HttpClientErrorException e) {
            throw translate(e, id);
        } catch (RestClientException e) {
            throw providerUnavailable(e);
        }
        try {
            syncUserWriter.deactivate(username, id);
        } catch (RuntimeException e) {
            // User đã mất trên Keycloak — không báo lỗi ngược cho thao tác đã xong, chỉ để lại dấu vết.
            log.error("Đã xóa user trên Keycloak nhưng không khoá được SYNC_USER: username={}", username, e);
        }
    }

    @Override
    public List<SyncPositionOptionDto> getPositions() {
        List<SyncPosition> rows = positionRepository.findByStatus(ACTIVE).stream()
                .sorted(defaultOrder(SyncPosition::getCreatedAt, SyncPosition::getPositionId))
                .toList();
        return optionMapper.toPositionOptions(rows);
    }

    @Override
    public List<SyncOrgUnitOptionDto> getOrgUnits() {
        List<SyncOrgUnit> rows = orgUnitRepository.findByStatus(ACTIVE).stream()
                .sorted(defaultOrder(SyncOrgUnit::getCreatedAt, SyncOrgUnit::getOrgUnitId))
                .toList();
        return optionMapper.toOrgUnitOptions(rows);
    }

    /** Thứ tự mặc định chung: mới tạo lên đầu ({@code CREATED_AT DESC NULLS LAST}), hoà thì ID lớn trước. */
    private static <T> Comparator<T> defaultOrder(Function<T, LocalDateTime> createdAt, Function<T, Long> id) {
        return Comparator.comparing(createdAt, Comparator.nullsLast(Comparator.<LocalDateTime>reverseOrder()))
                .thenComparing(id, Comparator.nullsLast(Comparator.<Long>reverseOrder()));
    }

    private Map<String, Object> loadUser(String id) {
        try {
            Map<String, Object> user = restClient.get()
                    .uri(userUri(id))
                    .headers(this::addAuthorization)
                    .retrieve()
                    .body(USER_TYPE);
            if (user == null) {
                throw new NotFoundException("Keycloak user", "id", id);
            }
            return user;
        } catch (HttpClientErrorException e) {
            throw translate(e, id);
        } catch (RestClientException e) {
            throw providerUnavailable(e);
        }
    }

    private void deleteQuietly(String id) {
        try {
            restClient.delete().uri(userUri(id)).headers(this::addAuthorization).retrieve().toBodilessEntity();
        } catch (RestClientException e) {
            log.error("Không gỡ được user khỏi Keycloak sau khi ghi SYNC_USER lỗi: id={}", id, e);
        }
    }

    /** Tên hiển thị dùng cho danh sách — gồm cả đơn vị/chức vụ đã hết hiệu lực để user cũ vẫn hiện tên. */
    private List<KeycloakUserDto> mapUsers(List<Map<String, Object>> users) {
        Map<Long, String> positions = new LinkedHashMap<>();
        for (SyncPosition position : positionRepository.findAll()) {
            positions.put(position.getPositionId(), position.getName());
        }
        Map<Long, String> orgUnits = new LinkedHashMap<>();
        for (SyncOrgUnit orgUnit : orgUnitRepository.findAll()) {
            orgUnits.put(orgUnit.getOrgUnitId(), orgUnit.getName());
        }
        return users.stream().map(user -> mapUser(user, positions, orgUnits)).toList();
    }

    private KeycloakUserDto mapUser(Map<String, Object> user) {
        return mapUsers(List.of(user)).get(0);
    }

    private KeycloakUserDto mapUser(Map<String, Object> user,
                                    Map<Long, String> positions,
                                    Map<Long, String> orgUnits) {
        Map<?, ?> attributes = user.get(ATTRIBUTES_KEY) instanceof Map<?, ?> map ? map : Map.of();
        Long positionId = parseLong(attributeValue(attributes.get(POSITION_ATTRIBUTE)));
        Long orgUnitId = parseLong(attributeValue(attributes.get(ORG_UNIT_ATTRIBUTE)));
        return KeycloakUserDto.builder()
                .id(stringValue(user.get("id")))
                .username(stringValue(user.get(USERNAME_FIELD)))
                .fullName(fullName(user))
                .email(stringValue(user.get(EMAIL_FIELD)))
                .enabled(user.get("enabled") instanceof Boolean enabled ? enabled : null)
                .positionId(positionId)
                .positionName(positions.get(positionId))
                .orgUnitId(orgUnitId)
                .orgUnitName(orgUnits.get(orgUnitId))
                .build();
    }

    /** Họ tên = firstName + lastName (xem {@link #splitFullName}); tên một chữ thì 2 trường trùng nhau. */
    private static String fullName(Map<String, Object> user) {
        String first = textOrEmpty(user.get("firstName"));
        String last = textOrEmpty(user.get("lastName"));
        String joined = first.equals(last) ? first : (first + " " + last).trim();
        return joined.isEmpty() ? null : joined;
    }

    private static void putFullName(Map<String, Object> representation, KeycloakUserRequest request) {
        String[] parts = splitFullName(request.getFullName());
        representation.put("firstName", parts[0]);
        representation.put("lastName", parts[1]);
    }

    /**
     * Realm {@code dtnn} BẮT BUỘC cả firstName lẫn lastName cho role user và bật VERIFY_PROFILE (đo 05/10) —
     * để trống một trường là user bị ép điền hồ sơ lúc đăng nhập. Claim {@code name} của Keycloak ghép
     * "firstName lastName", nên firstName = họ + đệm, lastName = tên: "Nguyễn Văn" + "An" ra đúng "Nguyễn Văn An".
     * Tên một chữ thì đặt chữ đó vào cả hai trường. (Realm không bật unmanaged attribute nên KHÔNG lưu được
     * attribute {@code fullName} riêng — Keycloak âm thầm bỏ.)
     */
    static String[] splitFullName(String fullName) {
        String normalized = String.join(" ", fullName.trim().split("\\s+"));
        int lastSpace = normalized.lastIndexOf(' ');
        if (lastSpace < 0) {
            return new String[] {normalized, normalized};
        }
        return new String[] {normalized.substring(0, lastSpace), normalized.substring(lastSpace + 1)};
    }

    private static String textOrEmpty(Object value) {
        String text = stringValue(value);
        return StringUtils.hasText(text) ? text.trim() : "";
    }

    private static Map<String, Object> mergeAttributes(Object current, KeycloakUserRequest request) {
        Map<String, Object> attributes = new LinkedHashMap<>();
        if (current instanceof Map<?, ?> existing) {
            existing.forEach((key, value) -> attributes.put(String.valueOf(key), value));
        }
        attributes.put(POSITION_ATTRIBUTE, List.of(request.getPositionId().toString()));
        attributes.put(ORG_UNIT_ATTRIBUTE, List.of(request.getOrgUnitId().toString()));
        return attributes;
    }

    private void validate(KeycloakUserRequest request, boolean creating) {
        if (request == null || !StringUtils.hasText(request.getUsername())
                || !StringUtils.hasText(request.getFullName())
                || !StringUtils.hasText(request.getEmail())
                || request.getPositionId() == null || request.getOrgUnitId() == null
                || (creating && !StringUtils.hasText(request.getPassword()))) {
            throw new BadRequestException(messageHelper.getMessage("usersManagement.validation.required"));
        }
        if (utf8Bytes(request.getFullName().trim()) > MAX_FULL_NAME_BYTES) {
            throw new BadRequestException(messageHelper.getMessage(
                    "usersManagement.validation.fullName.maxLength", MAX_FULL_NAME_BYTES));
        }
        if (utf8Bytes(request.getUsername().trim()) > MAX_USERNAME_BYTES) {
            throw new BadRequestException(messageHelper.getMessage(
                    "usersManagement.validation.username.maxLength", MAX_USERNAME_BYTES));
        }
        SyncPosition position = positionRepository.findById(request.getPositionId()).orElse(null);
        validateReference(position, POSITION_ATTRIBUTE);
        validateReference(orgUnitRepository.findById(request.getOrgUnitId()).orElse(null), ORG_UNIT_ATTRIBUTE);
        // Chức vụ gắn đơn vị thì phải đúng đơn vị đã chọn; ORG_UNIT_ID null = dùng chung mọi đơn vị.
        if (position.getOrgUnitId() != null && !position.getOrgUnitId().equals(request.getOrgUnitId())) {
            throw new BadRequestException(messageHelper.getMessage("usersManagement.validation.position.orgUnitMismatch"));
        }
    }

    private void validateReference(SyncPosition position, String field) {
        if (position == null || (position.getStatus() != null && position.getStatus() != 1)) {
            throw new BadRequestException(messageHelper.getMessage("usersManagement.validation.reference.invalid", field));
        }
    }

    private void validateReference(SyncOrgUnit orgUnit, String field) {
        if (orgUnit == null || (orgUnit.getStatus() != null && orgUnit.getStatus() != 1)) {
            throw new BadRequestException(messageHelper.getMessage("usersManagement.validation.reference.invalid", field));
        }
    }

    private URI usersUri(KeycloakUserFilterRequest filter, Integer first, Integer max) {
        UriComponentsBuilder builder = UriComponentsBuilder.fromUriString(adminBaseUrl)
                .pathSegment(ADMIN_PATH_SEGMENT, REALMS_PATH_SEGMENT, realm, USERS_PATH_SEGMENT);
        addSearchFilters(builder, filter);
        if (first != null) {
            builder.queryParam("first", first);
        }
        if (max != null) {
            builder.queryParam("max", max);
        }
        return builder.build().encode().toUri();
    }

    private URI usersCountUri(KeycloakUserFilterRequest filter) {
        UriComponentsBuilder builder = UriComponentsBuilder.fromUriString(adminBaseUrl)
                .pathSegment(ADMIN_PATH_SEGMENT, REALMS_PATH_SEGMENT, realm, USERS_PATH_SEGMENT, "count");
        addSearchFilters(builder, filter);
        return builder.build().encode().toUri();
    }

    private void addSearchFilters(UriComponentsBuilder builder, KeycloakUserFilterRequest filter) {
        if (filter == null) {
            return;
        }
        if (StringUtils.hasText(filter.getKeyword())) {
            builder.queryParam("search", filter.getKeyword().trim());
        }
        if (StringUtils.hasText(filter.getUsername())) {
            builder.queryParam(USERNAME_FIELD, filter.getUsername().trim());
        }
        if (StringUtils.hasText(filter.getEmail())) {
            builder.queryParam(EMAIL_FIELD, filter.getEmail().trim());
        }
    }

    private URI userUri(String id) {
        return UriComponentsBuilder.fromUriString(adminBaseUrl)
                .pathSegment(ADMIN_PATH_SEGMENT, REALMS_PATH_SEGMENT, realm, USERS_PATH_SEGMENT, id)
                .build()
                .encode()
                .toUri();
    }

    private void addAuthorization(HttpHeaders headers) {
        headers.setBearerAuth(tokenService.getAccessToken());
    }

    /**
     * 404 / 409 / 403 có câu báo riêng; mọi lỗi 4xx khác (vd vi phạm chính sách mật khẩu, email sai định
     * dạng) trả về đúng lý do Keycloak đưa ra thay vì gộp thành "lỗi hệ thống".
     */
    private RuntimeException translate(HttpClientErrorException exception, String id) {
        int status = exception.getStatusCode().value();
        if (status == 404 && id != null) {
            return new NotFoundException("Keycloak user", "id", id);
        }
        if (status == 409) {
            return new BadRequestException(messageHelper.getMessage("usersManagement.validation.usernameORemail.duplicate"));
        }
        if (status == 403) {
            return new BadRequestException(messageHelper.getMessage("usersManagement.adminPermission.required"));
        }
        String reason = keycloakReason(exception);
        log.warn("Keycloak từ chối yêu cầu: status={}, reason={}", status, reason);
        return new BadRequestException(messageHelper.getMessage("usersManagement.provider.rejected", reason));
    }

    /**
     * Body lỗi Keycloak có 3 dạng: {@code {error, error_description}} (vd chính sách mật khẩu),
     * {@code {field, errorMessage}} (1 lỗi user profile) và {@code {errors: [{field, errorMessage}]}} (nhiều lỗi).
     * Body không phải JSON (vd trang lỗi HTML của proxy) thì chỉ trả status, không đẩy nội dung thô ra ngoài.
     */
    static String keycloakReason(HttpClientErrorException exception) {
        HttpHeaders headers = exception.getResponseHeaders();
        MediaType type = headers == null ? null : headers.getContentType();
        if (type != null && MediaType.APPLICATION_JSON.isCompatibleWith(type)) {
            String reason = jsonReason(exception);
            if (StringUtils.hasText(reason)) {
                return reason.length() <= MAX_REASON_LENGTH ? reason : reason.substring(0, MAX_REASON_LENGTH) + "…";
            }
        }
        return exception.getStatusCode().value() + " " + exception.getStatusText();
    }

    /** Lý do đọc từ body JSON; null nếu body rỗng, không có lý do hoặc JSON hỏng. */
    private static String jsonReason(HttpClientErrorException exception) {
        try {
            Map<?, ?> body = exception.getResponseBodyAs(Map.class);
            if (body == null) {
                return null;
            }
            String reason = reasonOf(body);
            if (reason == null && body.get("errors") instanceof List<?> errors) {
                reason = errors.stream()
                        .map(item -> item instanceof Map<?, ?> map ? reasonOf(map) : null)
                        .filter(StringUtils::hasText)
                        .reduce((a, b) -> a + "; " + b)
                        .orElse(null);
            }
            return reason;
        } catch (RuntimeException ignored) {
            // JSON hỏng — để nơi gọi trả status
            return null;
        }
    }

    private static String reasonOf(Map<?, ?> body) {
        for (String field : KEYCLOAK_REASON_FIELDS) {
            String value = stringValue(body.get(field));
            if (StringUtils.hasText(value)) {
                String source = stringValue(body.get("field"));
                return StringUtils.hasText(source) ? source + ": " + value : value;
            }
        }
        return null;
    }

    /** Bỏ mọi dấu {@code /} ở cuối, không dùng regex để tránh backtracking trên đầu vào từ ngoài. */
    private static String stripTrailingSlashes(String path) {
        int end = path.length();
        while (end > 0 && path.charAt(end - 1) == '/') {
            end--;
        }
        return path.substring(0, end);
    }

    private static int utf8Bytes(String text) {
        return text.getBytes(StandardCharsets.UTF_8).length;
    }

    private BadRequestException providerUnavailable(Exception exception) {
        log.error("Không gọi được Keycloak Admin API: {}", exception.getMessage());
        return new BadRequestException(messageHelper.getMessage("usersManagement.provider.unavailable"));
    }

    private void requireId(String id) {
        if (!StringUtils.hasText(id)) {
            throw new BadRequestException(messageHelper.getMessage("usersManagement.validation.id.required"));
        }
    }

    private static String attributeValue(Object value) {
        if (value instanceof List<?> values) {
            return values.isEmpty() ? null : stringValue(values.get(0));
        }
        return stringValue(value);
    }

    private static String stringValue(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    private static Long parseLong(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        try {
            return Long.valueOf(value);
        } catch (NumberFormatException ignored) {
            return null;
        }
    }
}
