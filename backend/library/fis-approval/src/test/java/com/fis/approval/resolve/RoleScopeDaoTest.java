package com.fis.approval.resolve;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

/**
 * Nơi gán quyền Tác động GẦN NHẤT thắng (hanx 12/10). Cây mẫu: Cục 5 → Chi cục 6 → Điểm kho 9 → Nhà kho 16. SQL thật
 * đã chạy thử trên DEV (rollback) — ở đây chỉ kiểm phần chọn của Java.
 */
class RoleScopeDaoTest {

    private NamedParameterJdbcTemplate jdbc;
    private RoleScopeDao dao;

    @BeforeEach
    void setUp() {
        jdbc = mock(NamedParameterJdbcTemplate.class);
        dao = new RoleScopeDao(jdbc, true);
    }

    @SuppressWarnings("unchecked")
    private void holdersAt(long wh, String role, RoleScopeDao.Holder... rows) {
        when(jdbc.query(eq(RoleScopeDao.HOLDERS), eq(Map.of("wh", wh, "role", role)), any(RowMapper.class)))
                .thenReturn(List.of(rows));
    }

    @Test
    void coCap_chiCucCoNguoi_khongLenCuc() {
        when(jdbc.queryForList(RoleScopeDao.CLIMB_TO_LEVEL, Map.of("wh", 16L, "level", "BRANCH"), Long.class))
                .thenReturn(List.of(6L));
        holdersAt(6L, "QUALITY_HEAD",
                new RoleScopeDao.Holder("tp.ktbq", 1, 6L, "BRANCH"),
                new RoleScopeDao.Holder("tb.khcn", 2, 5L, "DEPT"));

        var r = dao.resolve(16L, "BRANCH", "QUALITY_HEAD");

        assertThat(r.usernames()).containsExactly("tp.ktbq");
        assertThat(r.candidateGroup()).isEqualTo("QUALITY_HEAD@BRANCH:6");
    }

    @Test
    void coCap_chiCucKhongCoAi_lenCuc() {
        when(jdbc.queryForList(RoleScopeDao.CLIMB_TO_LEVEL, Map.of("wh", 16L, "level", "BRANCH"), Long.class))
                .thenReturn(List.of(6L));
        holdersAt(6L, "QUALITY_HEAD", new RoleScopeDao.Holder("tb.khcn", 2, 5L, "DEPT"));

        assertThat(dao.resolve(16L, "BRANCH", "QUALITY_HEAD").usernames()).containsExactly("tb.khcn");
    }

    @Test
    void khongCap_layNoiGanGanNhat_giuMoiNguoiCungNut() {
        holdersAt(16L, "KEEPER",
                new RoleScopeDao.Holder("thukho.a", 2, 9L, "SITE"),
                new RoleScopeDao.Holder("thukho.b", 2, 9L, "SITE"),
                new RoleScopeDao.Holder("thukho.cc", 3, 6L, "BRANCH"));

        var r = dao.resolve(16L, null, "KEEPER");

        assertThat(r.usernames()).containsExactly("thukho.a", "thukho.b");
        assertThat(r.candidateGroup()).isEqualTo("KEEPER@SITE:9");
    }

    @Test
    void capSauHonKhoCuaHoSo_traRong_khongTraNguoi() {
        when(jdbc.queryForList(RoleScopeDao.CLIMB_TO_LEVEL, Map.of("wh", 9L, "level", "BUILDING"), Long.class))
                .thenReturn(List.of());

        var r = dao.resolve(9L, "BUILDING", "KEEPER");

        assertThat(r.usernames()).isEmpty();
        assertThat(r.candidateGroup()).isNull();
    }

    @Test
    void tat_hoacThieuKho_khongDocDb() {
        assertThat(new RoleScopeDao(jdbc, false).resolve(9L, null, "KEEPER")).isNull();
        assertThat(dao.resolve(null, null, "KEEPER").usernames()).isEmpty();
        verify(jdbc, never()).query(any(String.class), anyMap(), any(RowMapper.class));
    }
}
