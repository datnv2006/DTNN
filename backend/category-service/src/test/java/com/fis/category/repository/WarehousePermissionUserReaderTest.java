package com.fis.category.repository;

import com.fis.category.dto.WarehousePermissionDto.User;
import com.fis.core.exception.BadRequestException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import java.util.List;
import java.util.UUID;
import static org.assertj.core.api.Assertions.*;

/** Thực thi SQL thật: join danh bạ, tìm theo đơn vị, phân trang và escape ký tự LIKE. */
class WarehousePermissionUserReaderTest {
    JdbcTemplate jdbc;
    WarehousePermissionUserReader reader;
    @BeforeEach void setup() {
        var ds = new DriverManagerDataSource("jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=Oracle;DB_CLOSE_DELAY=-1", "sa", "");
        jdbc = new JdbcTemplate(ds);
        reader = new WarehousePermissionUserReader(new NamedParameterJdbcTemplate(ds));
        jdbc.execute("CREATE TABLE SYNC_ORG_UNIT (ORG_UNIT_ID NUMBER, NAME VARCHAR2(255))");
        jdbc.execute("CREATE TABLE SYNC_POSITION (POSITION_ID NUMBER, NAME VARCHAR2(255))");
        jdbc.execute("CREATE TABLE SYNC_USER (USER_ID NUMBER, KEYCLOAK_ID VARCHAR2(64), EMPLOYEE_CODE VARCHAR2(30), USERNAME VARCHAR2(100), FULL_NAME VARCHAR2(255), ORG_UNIT_ID NUMBER, POSITION_ID NUMBER, STATUS NUMBER)");
        jdbc.update("INSERT INTO SYNC_ORG_UNIT VALUES (1, 'Chi cục Đông Anh')");
        jdbc.update("INSERT INTO SYNC_POSITION VALUES (1, 'Thủ kho')");
        insert(1, "uuid-an", "CB001", "an", "Nguyễn Văn An", 1);
        insert(2, "uuid-binh", "CB002", "binh", "Trần Thị Bình", 1);
        insert(3, "uuid-locked", "CB003", "locked", "Bị khóa", 0);
        insert(4, null, "CB004", "unsynced", "Chưa có UUID", 1);
    }
    void insert(int id, String uuid, String code, String username, String fullName, int status) {
        jdbc.update("INSERT INTO SYNC_USER VALUES (?, ?, ?, ?, ?, 1, 1, ?)", id, uuid, code, username, fullName, status);
    }
    @Test void searchesEmployeeCodeNameAndOrganization() {
        assertThat(reader.search("cb001", 1, 20).content()).singleElement().satisfies(user -> {
            assertThat(user.userId()).isEqualTo("uuid-an");
            assertThat(user.positionName()).isEqualTo("Thủ kho");
            assertThat(user.orgUnitName()).isEqualTo("Chi cục Đông Anh");
        });
        assertThat(reader.search("nguyễn", 1, 20).content()).hasSize(1);
        assertThat(reader.search("BÌNH", 1, 20).content()).hasSize(1);
        assertThat(reader.search("Đông Anh", 1, 20).content()).hasSize(2);
    }
    @Test void usernameMatchesOnlyWhenShownInPlaceOfCodeOrName() {
        insert(5, "uuid-ketoan", "CB005", "ketoan01", "Lê Thị Kế", 1);
        insert(6, "uuid-nocode", null, "postman.user01", "Duy vu", 1);
        insert(7, "uuid-noname", "CB007", "noname01", null, 1);
        // Username ẩn (đã có mã CB và họ tên) — không được khớp.
        assertThat(reader.search("binh", 1, 20).content()).isEmpty();
        assertThat(reader.search("01", 1, 20).content()).extracting(User::userId)
                .containsExactlyInAnyOrder("uuid-an", "uuid-nocode", "uuid-noname");
    }
    @Test void pagingHasCorrectCountAndExcludesLockedAndUnsyncedUsers() {
        var page1 = reader.search("", 1, 1);
        var page2 = reader.search("", 2, 1);
        assertThat(page1.totalElements()).isEqualTo(2);
        assertThat(page1.content()).hasSize(1);
        assertThat(page2.content()).hasSize(1);
        assertThat(page1.content().getFirst().userId()).isNotEqualTo(page2.content().getFirst().userId());
        assertThat(reader.search("", 3, 1).content()).isEmpty();
    }
    @Test void percentAndUnderscoreAreLiteralAndNotUnboundedWildcards() {
        insert(5, "uuid-literal", null, "literal_100%", "Tên đặc biệt", 1);
        assertThat(reader.search("_100%", 1, 20).content()).hasSize(1);
        assertThat(reader.search("%", 1, 20).content()).hasSize(1);
        assertThat(reader.search("' OR 1=1 --", 1, 20).content()).isEmpty();
    }
    @Test void readsLockedUsersForExistingAssignmentsWithoutChangingDirectory() {
        assertThat(reader.findByIds(List.of("uuid-locked"))).singleElement().satisfies(user -> assertThat(user.active()).isFalse());
        assertThat(reader.findByIds(List.of())).isEmpty();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM SYNC_USER", Long.class)).isEqualTo(4);
    }
    @Test void invalidPaginationAndOversizedKeywordAreRejected() {
        assertThatThrownBy(() -> reader.search("", 0, 20)).isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> reader.search("", 1, 101)).isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> reader.search("", Integer.MAX_VALUE, 100)).isInstanceOf(BadRequestException.class);
        var invalidInput1 = "x".repeat(256);
        assertThatThrownBy(() -> reader.search(invalidInput1, 1, 20)).isInstanceOf(BadRequestException.class);
    }
}
