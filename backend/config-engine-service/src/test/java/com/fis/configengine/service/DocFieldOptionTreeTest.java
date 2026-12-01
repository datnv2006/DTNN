package com.fis.configengine.service;

import jakarta.persistence.Tuple;
import jakarta.persistence.TupleElement;
import org.junit.jupiter.api.Test;
import java.util.ArrayList;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class DocFieldOptionTreeTest {
    @Test
    void readsOptionalSelectGroupAlias() {
        assertEquals("G1", DocFieldOptionService.toOption(tuple(new String[]{"VALUE", "LABEL", "SELECT_GROUP"},
                new Object[]{1L, "A", "G1"})).getSelectGroup());
        assertNull(DocFieldOptionService.toOption(tuple(new String[]{"VALUE", "LABEL"}, new Object[]{1L, "A"}))
                .getSelectGroup());
    }

    @Test
    void readsOptionalToneAlias() {
        assertEquals("DANGER", DocFieldOptionService.toOption(tuple(new String[]{"VALUE", "LABEL", "TONE"},
                new Object[]{"1", "Không đạt", "DANGER"})).getTone());
        assertNull(DocFieldOptionService.toOption(tuple(new String[]{"VALUE", "LABEL"}, new Object[]{"0", "Đạt"}))
                .getTone());
    }

    @Test
    void treeWidgetsGetLargerRowCap() {
        assertEquals(DocFieldOptionService.MAX_ROWS, DocFieldOptionService.maxRowsFor(null));
        assertEquals(DocFieldOptionService.MAX_ROWS,
                DocFieldOptionService.maxRowsFor(com.fis.configengine.entity.DocTypeField.builder().widget("SELECT").build()));
        for (String w : new String[]{"TREESELECT", "multitreeselect"}) {
            assertEquals(DocFieldOptionService.TREE_MAX_ROWS,
                    DocFieldOptionService.maxRowsFor(com.fis.configengine.entity.DocTypeField.builder().widget(w).build()));
        }
        assertTrue(DocFieldOptionService.TREE_MAX_ROWS > DocFieldOptionService.MAX_ROWS);
    }

    private static Tuple tuple(String[] aliases, Object[] values) {
        Tuple tuple = mock(Tuple.class);
        List<TupleElement<?>> elements = new ArrayList<>();
        for (int i = 0; i < aliases.length; i++) {
            TupleElement<?> element = mock(TupleElement.class);
            when(element.getAlias()).thenReturn(aliases[i]);
            elements.add(element);
            when(tuple.get(i)).thenReturn(values[i]);
        }
        when(tuple.getElements()).thenReturn(elements);
        return tuple;
    }

    @Test
    void retainsParentAndSelectableMetadataFromSqlAliases() {
        Tuple tuple = mock(Tuple.class);
        List<TupleElement<?>> elements = new ArrayList<>();
        String[] aliases = {"VALUE", "LABEL", "PARENT_ID", "SELECTABLE"};
        Object[] values = {16L, "Nhà kho", 9L, 0};
        for (int i = 0; i < aliases.length; i++) {
            TupleElement<?> element = mock(TupleElement.class);
            when(element.getAlias()).thenReturn(aliases[i]);
            elements.add(element);
            when(tuple.get(i)).thenReturn(values[i]);
        }
        when(tuple.getElements()).thenReturn(elements);
        var option = DocFieldOptionService.toOption(tuple);
        assertEquals("16", option.getValue());
        assertEquals("9", option.getParentId());
        assertFalse(option.getSelectable());
    }
}
