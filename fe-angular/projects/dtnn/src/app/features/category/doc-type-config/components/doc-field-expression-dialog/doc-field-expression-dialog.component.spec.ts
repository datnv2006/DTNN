import { TestBed } from '@angular/core/testing';
import { provideNoopAnimations } from '@angular/platform-browser/animations';
import { provideCdtnnTheme } from '@cdtnn-core/theme';
import { TranslateModule } from '@ngx-translate/core';
import { DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';
import { ApDomainService } from '../../../ap-domain/services/ap-domain.service';
import { DocFieldExpressionDialogComponent, type DocFieldExpressionDialogData } from './doc-field-expression-dialog.component';

describe('DocFieldExpressionDialogComponent', () => {
  function setup(data: Partial<DocFieldExpressionDialogData> = {}) {
    TestBed.configureTestingModule({
      imports: [DocFieldExpressionDialogComponent, TranslateModule.forRoot()],
      providers: [provideNoopAnimations(), provideCdtnnTheme('dtnn_v1'),
        { provide: DynamicDialogConfig, useValue: { data: {
          kind: 'visibleWhen', currentFieldKey: 'BODY', grids: [], fields: [], ...data,
        } } },
        { provide: DynamicDialogRef, useValue: { close: jasmine.createSpy('close') } },
        { provide: ApDomainService, useValue: {} },
      ],
    });
    return TestBed.createComponent(DocFieldExpressionDialogComponent);
  }

  it('keeps scalar static options and rejects object values', () => {
    const fixture = setup({ value: "STATUS IN ('0', 'A')", fields: [{
      fieldKey: 'STATUS', label: 'Trạng thái', widget: 'SELECT', sourceKind: 'STATIC',
      sourceRef: '[{"value":0,"label":"Ẩn"},{"value":{"bad":1}},true,"A",{"code":"B","name":"Bee"}]',
    }] });
    expect(fixture.componentInstance.valueOptions('STATUS')).toEqual([
      { value: '0', label: 'Ẩn' }, { value: 'true', label: 'true' },
      { value: 'A', label: 'A' }, { value: 'B', label: 'Bee' },
    ]);
    expect(fixture.componentInstance.validationError()).toBeNull();
  });

  it('labels the multiselect by its visible row caption', () => {
    const fixture = setup({ value: "STATUS IN ('A')", fields: [{
      fieldKey: 'STATUS', label: 'Trạng thái', widget: 'SELECT', sourceKind: 'STATIC', sourceRef: '["A","B"]',
    }] });
    fixture.detectChanges();
    const element = fixture.nativeElement as HTMLElement;
    const combobox = element.querySelector('cmm-multiselect [role="combobox"]');
    const labelId = combobox?.getAttribute('aria-labelledby');
    expect(labelId).toBeTruthy();
    expect(element.querySelector('#' + labelId)?.textContent).toContain('docType.expressionBuilder.value');
  });

  it('validates missing aggregate inputs and accepts a complete default', () => {
    const fixture = setup({ kind: 'defaultExpr' });
    const component = fixture.componentInstance;
    component.defaultMode.set('aggregate');
    expect(component.validationError()).toBe('docType.expressionBuilder.errorNeedAggregate');
    component.aggregateGridKey.set('GOODS');
    expect(component.validationError()).toBe('docType.expressionBuilder.errorNeedAggregate');
    component.aggregateFieldKey.set('QTY');
    expect(component.expression()).toBe('SUM(GOODS.QTY)');
    expect(component.validationError()).toBeNull();
    component.aggregateFunction.set('ROW_COUNT');
    component.aggregateFieldKey.set('');
    expect(component.expression()).toBe('ROW_COUNT(GOODS)');
    expect(component.validationError()).toBeNull();
  });

  it('builds FIRST_ROW(GRID.FIELD) and reads it back from an existing value', () => {
    const fixture = setup({ kind: 'defaultExpr' });
    const component = fixture.componentInstance;
    component.defaultMode.set('aggregate');
    component.aggregateGridKey.set('GOODS');
    component.aggregateFieldKey.set('WAREHOUSE_ID');
    component.aggregateFunction.set('FIRST_ROW');
    expect(component.expression()).toBe('FIRST_ROW(GOODS.WAREHOUSE_ID)');
    expect(component.validationError()).toBeNull();
    component.aggregateFieldKey.set('');
    expect(component.validationError()).toBe('docType.expressionBuilder.errorNeedAggregate');
  });

  it('reads an existing FIRST_ROW default back into the aggregate builder', () => {
    const reopened = setup({ kind: 'defaultExpr', value: 'FIRST_ROW(GOODS.WAREHOUSE_ID)' }).componentInstance;
    expect(reopened.defaultMode()).toBe('aggregate');
    expect(reopened.aggregateFunction()).toBe('FIRST_ROW');
    expect(reopened.aggregateFieldKey()).toBe('WAREHOUSE_ID');
  });

  it('configures and reloads a source default for any field with SQL or API source', () => {
    for (const sourceKind of ['SQL', 'API']) {
      const fixture = setup({ kind: 'defaultExpr', value: 'SOURCE_VALUE()', fields: [{
        fieldKey: 'BODY', widget: 'TEXT', sourceKind,
      }] });
      const component = fixture.componentInstance;
      expect(component.defaultMode()).toBe('source');
      expect(component.expression()).toBe('SOURCE_VALUE()');
      expect(component.validationError()).toBeNull();
      fixture.destroy();
      TestBed.resetTestingModule();
    }
  });

  it('requires a configured remote source before saving a source default', () => {
    const fixture = setup({ kind: 'defaultExpr', fields: [{ fieldKey: 'BODY', widget: 'TEXT' }] });
    fixture.componentInstance.defaultMode.set('source');
    expect(fixture.componentInstance.validationError()).toBe('docType.expressionBuilder.errorNeedSource');
  });
});
