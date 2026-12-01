package com.fis.configengine.service.impl;

import com.business.common.service.support.ApDomainCatalog;
import com.business.common.service.support.DocExecutionConfig;
import com.business.common.service.support.DocExecutionConfigHealth;
import com.business.common.service.support.DocExecutionRequiredKeys;

import jakarta.validation.ValidationException;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** DOC_EXECUTION_CONFIG: thiếu khoá ⇒ lỗi rõ (không tắt im lặng); VALUE rỗng = tắt có chủ ý; sai định dạng ⇒ lỗi lúc nạp. */
class DocExecutionConfigTest {

    private static DocExecutionConfig config(String... codeValue) {
        TestApDomain catalog = new TestApDomain();
        for (int i = 0; i < codeValue.length; i += 2) {
            catalog.add(DocExecutionConfig.TYPE, codeValue[i], null, codeValue[i + 1]);
        }
        return new DocExecutionConfig(catalog);
    }

    @Test
    void missingKeyIsAClearErrorNotASilentOff() {
        var exec = config("doc-type-codes", "QDNH");
        assertThat(exec.list("doc-type-codes")).containsExactly("QDNH");
        assertThatThrownBy(() -> exec.text("replacement.kinds")).isInstanceOf(ValidationException.class)
                .hasMessage("Thiếu cấu hình DOC_EXECUTION_CONFIG.replacement.kinds");
        assertThatThrownBy(() -> exec.list("transfer-outgoing-values")).hasMessageContaining("transfer-outgoing-values");
    }

    @Test
    void blankValueIsAnExplicitOff() {
        var exec = config("legacy-start-before", "  ", "finish-exempt-doc-types", "");
        assertThat(exec.text("legacy-start-before")).isEmpty();
        assertThat(exec.list("finish-exempt-doc-types")).isEmpty();
    }

    @Test
    void badLegacyStartBeforeIsRejectedWhenTheCacheIsLoaded() {
        var exec = config("legacy-start-before", "29/10/2026");
        assertThatThrownBy(() -> exec.text("legacy-start-before")).isInstanceOf(ValidationException.class)
                .hasMessageContaining("legacy-start-before").hasMessageContaining("sai định dạng");
        assertThat(config("legacy-start-before", "2026-10-29T00:00:00").text("legacy-start-before"))
                .isEqualTo("2026-10-29T00:00:00");
    }

    @Test
    void oneBadKeyDoesNotBreakTheOtherKeys() {
        var exec = config("doc-type-codes", "QDNH", "serial-progress.type-grids", "1:SERIAL_LOT,2");
        assertThat(exec.text("doc-type-codes")).isEqualTo("QDNH");
        assertThatThrownBy(() -> exec.text("serial-progress.type-grids")).hasMessageContaining("serial-progress.type-grids");
        assertThat(exec.invalidKeys()).containsExactly("serial-progress.type-grids");
        assertThat(config("serial-progress.type-grids", "1:SERIAL_LOT,2:SERIAL", "serial-progress.part-grids", "3:SERIAL_PART")
                .text("serial-progress.type-grids")).isEqualTo("1:SERIAL_LOT,2:SERIAL");
    }

    /** Danh mục thay đổi / lỗi theo kịch bản: mỗi lần gọi trả bước kế tiếp (Throwable ⇒ ném). */
    private static final class ScriptedCatalog extends ApDomainCatalog {
        private final java.util.ArrayDeque<Object> steps = new java.util.ArrayDeque<>();
        private Object last;

        ScriptedCatalog() {
            super(null);
        }

        ScriptedCatalog then(Object step) {
            steps.add(step);
            return this;
        }

        static List<Entry> rows(String... codeValue) {
            List<Entry> out = new java.util.ArrayList<>();
            for (int i = 0; i < codeValue.length; i += 2) {
                out.add(new Entry(codeValue[i], null, codeValue[i + 1]));
            }
            return out;
        }

        @Override
        @SuppressWarnings("unchecked")
        public List<Entry> entries(String type) {
            if (!steps.isEmpty()) {
                last = steps.poll();
            }
            if (last instanceof RuntimeException e) {
                throw e;
            }
            return (List<Entry>) last;
        }
    }

    @Test
    void failedReloadKeepsTheLastGoodSnapshot() {
        var catalog = new ScriptedCatalog().then(ScriptedCatalog.rows("doc-type-codes", "QDNH"));
        var exec = new DocExecutionConfig(catalog);
        assertThat(exec.text("doc-type-codes")).isEqualTo("QDNH");
        catalog.then(new IllegalStateException("db down"));
        assertThat(exec.text("doc-type-codes")).isEqualTo("QDNH");
    }

    @Test
    void failureBeforeAnySnapshotIsStillAnError() {
        var exec = new DocExecutionConfig(new ScriptedCatalog().then(new IllegalStateException("db down")));
        assertThatThrownBy(() -> exec.text("doc-type-codes")).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void aNewMalformedValueKeepsTheOldGoodValueOfThatKeyOnly() {
        var catalog = new ScriptedCatalog().then(ScriptedCatalog.rows("legacy-start-before", "2026-10-29T00:00:00",
                "doc-type-codes", "QDNH"));
        var exec = new DocExecutionConfig(catalog);
        assertThat(exec.text("legacy-start-before")).isEqualTo("2026-10-29T00:00:00");
        catalog.then(ScriptedCatalog.rows("legacy-start-before", "hôm qua", "doc-type-codes", "QDXH"));
        assertThat(exec.text("legacy-start-before")).isEqualTo("2026-10-29T00:00:00");
        assertThat(exec.text("doc-type-codes")).isEqualTo("QDXH");
    }

    private static DocExecutionConfigHealth healthOf(DocExecutionConfig config) {
        var beans = new org.springframework.beans.factory.support.StaticListableBeanFactory(
                java.util.Map.of("keys", new ConfigEngineRequiredKeys()));
        return new DocExecutionConfigHealth(config, new TestApDomain(), beans.getBeanProvider(DocExecutionRequiredKeys.class));
    }

    @Test
    @SuppressWarnings("unchecked")
    void healthIsDownWhenKeysAreMissingOrMalformedAndUpWhenComplete() {
        var health = healthOf(config("doc-type-codes", "QDNH", "legacy-start-before", "x"));
        var down = health.health();
        assertThat(down.getStatus().getCode()).isEqualTo("DOWN");
        assertThat((List<Object>) down.getDetails().get("missing")).contains("replacement.kinds");
        assertThat((List<Object>) down.getDetails().get("invalid")).containsExactly("legacy-start-before");
        String[] all = new String[ConfigEngineRequiredKeys.REQUIRED_KEYS.size() * 2];
        for (int i = 0; i < ConfigEngineRequiredKeys.REQUIRED_KEYS.size(); i++) {
            all[2 * i] = ConfigEngineRequiredKeys.REQUIRED_KEYS.get(i);
            all[2 * i + 1] = "";
        }
        assertThat(healthOf(config(all)).health().getStatus().getCode()).isEqualTo("UP");
    }

    @Test
    void missingKeysListsEveryRequiredKeyWithoutARow() {
        var exec = config("doc-type-codes", "QDNH");
        List<String> missing = exec.missingKeys(ConfigEngineRequiredKeys.REQUIRED_KEYS);
        assertThat(missing).doesNotContain("doc-type-codes").contains("replacement.kinds", "legacy-start-before",
                "serial-progress.progress-field")
                .hasSize(ConfigEngineRequiredKeys.REQUIRED_KEYS.size() - 1);
    }
}
