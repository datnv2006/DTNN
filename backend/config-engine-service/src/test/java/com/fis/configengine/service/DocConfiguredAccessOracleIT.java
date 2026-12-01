package com.fis.configengine.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fis.configengine.repository.DataPermissionJdbcReader;
import com.fis.configengine.repository.DocFieldKeyRepository;
import com.fis.configengine.entity.DocFieldKey;
import com.fis.configengine.dto.*;
import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;
import com.fis.datapermission.hibernate.DataPermissionStatementInspector;
import com.fis.datapermission.model.RuleDefinition;
import com.fis.datapermission.spi.DataPermissionResolver;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

import java.sql.DriverManager;
import java.sql.Types;
import java.util.*;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Read-only check: real seeded rules, shared compiler and Oracle, with configurable access sources. */
@EnabledIfEnvironmentVariable(named = "DTNN_SCOPE_ORACLE_URL", matches = ".+")
class DocConfiguredAccessOracleIT {
    @Test
    void configuredSourceRulesExecuteAndCanBeTurnedOffWithoutChangingJava() throws Exception {
        try (var connection = DriverManager.getConnection(System.getenv("DTNN_SCOPE_ORACLE_URL"),
                System.getenv("DTNN_SCOPE_ORACLE_USER"), System.getenv("DTNN_SCOPE_ORACLE_PASSWORD"))) {
            connection.setAutoCommit(false);
            var source = new SingleConnectionDataSource(connection, true);
            JdbcTemplate jdbc = new JdbcTemplate(source);
            jdbc.execute("SET TRANSACTION READ ONLY");
            String subject = jdbc.queryForObject("SELECT KEYCLOAK_ID FROM SYNC_USER WHERE USERNAME=? AND STATUS=1",
                    String.class, "demo.thukho.hn02");
            var reader = new DataPermissionJdbcReader(source);
            ObjectMapper mapper = new ObjectMapper();
            DataPermissionResolver resolver = mock(DataPermissionResolver.class);
            when(resolver.scopedEntities()).thenAnswer(call -> reader.findActiveEntityNames());
            when(resolver.currentSubject()).thenReturn(subject);
            when(resolver.resolveForCurrentUser(anyString())).thenAnswer(call -> {
                List<RuleDefinition> definitions = new ArrayList<>();
                for (var row : reader.findEffectiveRules(call.getArgument(0), subject)) {
                    definitions.add(mapper.readValue(row.getRuleJson(), RuleDefinition.class));
                }
                return definitions;
            });
            @SuppressWarnings("unchecked")
            ObjectProvider<DataPermissionResolver> provider = mock(ObjectProvider.class);
            when(provider.getIfAvailable()).thenReturn(resolver);
            var inspector = new DataPermissionStatementInspector(provider);
            String raw = "SELECT WAREHOUSE_ID VALUE FROM V_NH_WAREHOUSE WHERE STATUS=1 ORDER BY WAREHOUSE_ID";
            String scoped = inspector.inspect(raw);
            assertThat(scoped).contains("WAREHOUSE_PERMISSION");
            List<Long> visible = jdbc.queryForList(scoped, Long.class);
            String aclSql = jdbc.queryForObject("SELECT SOURCE_REF FROM DOC_FIELD_KEY WHERE FIELD_KEY='ACL_WH_READ'", String.class);
            var named = new NamedParameterJdbcTemplate(jdbc);
            Set<Long> expected = new HashSet<>(named.query(aclSql,
                    new MapSqlParameterSource().addValue("CURRENT_SUBJECT", subject), (rs,n) -> rs.getLong("VALUE")));
            assertThat(visible).isNotEmpty().containsExactlyInAnyOrderElementsOf(expected);

            // Simulate an administrator disabling this assignment; no database writes or Java switches.
            when(resolver.resolveForCurrentUser("V_NH_WAREHOUSE")).thenReturn(List.of());
            assertThat(inspector.inspect(raw)).isEqualTo(raw);
            when(resolver.resolveForCurrentUser("V_NH_WAREHOUSE")).thenAnswer(call -> {
                List<RuleDefinition> definitions = new ArrayList<>();
                for (var row : reader.findEffectiveRules("V_NH_WAREHOUSE", subject))
                    definitions.add(mapper.readValue(row.getRuleJson(), RuleDefinition.class));
                return definitions;
            });
            String decision = jdbc.queryForObject("SELECT DOC_NO FROM V_NH_LOCATION_SOURCE WHERE WAREHOUSE_ID=10 FETCH FIRST 1 ROW ONLY", String.class);
            var fields = jdbc.queryForList("SELECT SOURCE_REF FROM DOC_TYPE_FIELD WHERE STATUS=1 AND WIDGET='TREESELECT' AND SOURCE_REF LIKE '%V_NH_WAREHOUSE%'");
            for (var field : fields) {
                String query = inspector.inspect(String.valueOf(field.get("SOURCE_REF")));
                var params = new MapSqlParameterSource().addValue("DECISION_NO", decision, Types.VARCHAR);
                var options = named.queryForList(query, params);
                assertThat(options).isNotEmpty().allMatch(row -> expected.contains(((Number) row.get("VALUE")).longValue()));
            }
            assertThat(fields).hasSize(9);
            var goods = jdbc.queryForList("SELECT f.SOURCE_REF FROM DOC_TYPE_FIELD f JOIN DOC_TYPE t ON t.DOC_TYPE_ID=f.DOC_TYPE_ID "
                    + "WHERE t.DOC_TYPE_CODE IN ('LNK','BKCH','PNK') AND f.FIELD_KEY='GOODS_ID' AND f.STATUS=1");
            for (var field : goods) {
                String query = inspector.inspect(String.valueOf(field.get("SOURCE_REF")));
                assertThat(query).contains("WAREHOUSE_PERMISSION");
                var params = new MapSqlParameterSource();
                for (String key : DocFieldOptionService.namedParams(query))
                    params.addValue(key, key.equals("DECISION_NO") ? decision : null, Types.VARCHAR);
                assertThat(named.queryForList(query, params)).isNotEmpty();
                assertThat(named.queryForList(query, params)).isNotEmpty();
            }
            assertThat(goods).hasSize(3);
            var configs = mock(DocTypeConfigService.class);
            var config = new DocTypeConfigDto();
            config.setCode("PNK");
            var configuredRules = jdbc.queryForList("SELECT f.FIELD_KEY,f.GRID_KEY,r.RULE_KIND,r.RULE_PARAM,r.APPLY_WHEN "
                    + "FROM DOC_FIELD_RULE r JOIN DOC_TYPE_FIELD f ON f.DOC_TYPE_FIELD_ID=r.DOC_TYPE_FIELD_ID "
                    + "JOIN DOC_TYPE t ON t.DOC_TYPE_ID=f.DOC_TYPE_ID WHERE t.DOC_TYPE_CODE='PNK' "
                    + "AND f.STATUS=1 AND r.STATUS=1 AND r.RULE_KIND='ACCESS_SCOPE'");
            config.setRules(configuredRules.stream().map(row -> {
                var rule = new DocFieldRuleConfigDto();
                rule.setFieldKey((String) row.get("FIELD_KEY")); rule.setGridKey((String) row.get("GRID_KEY"));
                rule.setRuleKind((String) row.get("RULE_KIND")); rule.setRuleParam((String) row.get("RULE_PARAM"));
                rule.setApplyWhen((String) row.get("APPLY_WHEN")); return rule;
            }).toList());
            assertThat(config.getRules()).isNotEmpty();
            when(configs.fetch("PNK")).thenReturn(config);
            var dictionary = jdbc.query("SELECT FIELD_KEY,SOURCE_REF FROM DOC_FIELD_KEY WHERE FIELD_KEY LIKE 'ACL_WH_%' AND STATUS=1",
                    (rs,n) -> DocFieldKey.builder().fieldKey(rs.getString(1)).sourceRef(rs.getString(2)).sourceKind("SQL").status(1).build());
            var keyRepo = mock(DocFieldKeyRepository.class);
            when(keyRepo.findByFieldKeyIn(anySet())).thenReturn(dictionary);
            var optionService = mock(DocFieldOptionService.class);
            when(optionService.getOptionsForLabel(isNull(), any(), anyString(), anyMap())).thenAnswer(call -> {
                DocFieldKey key = call.getArgument(1);
                Map<String,String> values = call.getArgument(3);
                var params = new MapSqlParameterSource().addValues(values).addValue("CURRENT_SUBJECT", subject);
                return named.query(key.getSourceRef(), params, (rs,n) ->
                        DocFieldOptionDto.builder().value(rs.getString("VALUE")).label(rs.getString("LABEL")).build());
            });
            var access = new DocConfiguredAccessService(configs, keyRepo, optionService, mapper, mock(MessageHelper.class));
            String writeSql = dictionary.stream().filter(k -> k.getFieldKey().equals("ACL_WH_WRITE")).findFirst().orElseThrow().getSourceRef();
            var writable = named.query(writeSql, new MapSqlParameterSource().addValue("CURRENT_SUBJECT", subject),
                    (rs,n) -> rs.getString("VALUE"));
            assertThat(writable).isNotEmpty();
            String ownLocation = writable.getFirst();
            String outside = jdbc.queryForList("SELECT TO_CHAR(WAREHOUSE_ID) FROM WAREHOUSE WHERE STATUS=1", String.class)
                    .stream().filter(id -> !expected.contains(Long.valueOf(id))).findFirst().orElseThrow();
            var ownRow = Map.of("WAREHOUSE_ID", ownLocation, "GOODS_ID", "2");
            var otherRow = Map.of("WAREHOUSE_ID", outside, "GOODS_ID", "2");
            var attrs = Map.of("WAREHOUSE_ID", ownLocation);
            access.validateCreate("PNK", attrs, Map.of("GOODS", List.of(ownRow)));
            var otherGrid = Map.of("GOODS", List.of(otherRow));
            assertThatThrownBy(() -> access.validateCreate("PNK", attrs, otherGrid))
                    .isInstanceOf(ValidationException.class);
            assertThat(access.visibleGrids("PNK", attrs, Map.of("GOODS", List.of(ownRow, otherRow))).get("GOODS"))
                    .containsExactly(ownRow);
            String headerQuery="SELECT h.DOC_HEADER_ID FROM DOC_HEADER h WHERE h.DIRECTION='IMPORT' "
                    + "AND h.DOC_TYPE_CODE IN ('QDNH','LNK','BKCH','PNK','BBGN','BBDC','BBXNKL','BBKK','BCKK_KCL','BCKK_DXXL','BCKQ') ORDER BY h.DOC_HEADER_ID";
            String headerScoped=inspector.inspect(headerQuery);
            assertThat(headerScoped).contains("V_NH_DOCUMENT_SCOPE");
            var expectedDocuments=named.queryForList("SELECT s.DOC_HEADER_ID FROM V_NH_DOCUMENT_SCOPE s JOIN DOC_HEADER h "
                    + "ON h.DOC_HEADER_ID=s.DOC_HEADER_ID WHERE s.USER_ID=:subject AND h.DIRECTION='IMPORT' "
                    + "AND h.DOC_TYPE_CODE IN ('QDNH','LNK','BKCH','PNK','BBGN','BBDC','BBXNKL','BBKK','BCKK_KCL','BCKK_DXXL','BCKQ') ORDER BY s.DOC_HEADER_ID",
                    new MapSqlParameterSource().addValue("subject",subject),Long.class);
            var visibleDocuments=jdbc.queryForList(headerScoped,Long.class);
            assertThat(visibleDocuments).isNotEmpty().containsExactlyElementsOf(expectedDocuments);
            assertThat(jdbc.queryForList(headerScoped+" FETCH FIRST 5 ROWS ONLY",Long.class))
                    .containsExactlyElementsOf(expectedDocuments.stream().limit(5).toList());
            when(resolver.resolveForCurrentUser("DOC_HEADER")).thenReturn(List.of());
            assertThat(inspector.inspect(headerQuery)).isEqualTo(headerQuery);
            System.out.println("Oracle READ ONLY: configured scopes, ancestor nodes, 9 trees and assignment-off behavior verified.");
            connection.rollback();
        }
    }
}
