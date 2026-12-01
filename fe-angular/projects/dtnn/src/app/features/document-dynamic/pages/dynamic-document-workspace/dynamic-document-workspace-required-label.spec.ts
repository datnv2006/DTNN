import { NgClass } from '@angular/common';
import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { CmmTypographyDirective } from '@cdtnn-core/ui';
import { CONDITIONAL_REQUIRED_LABEL_CLASS, DynamicDocumentWorkspaceComponent } from './dynamic-document-workspace.component';

/** Nhãn ô của cmm-dynamic-form (core 0.8.20): `[type]` theo item.isRequired + `[ngClass]` theo item.classes.label. */
@Component({
  standalone: true,
  imports: [CmmTypographyDirective, NgClass],
  template: `<label cmmTypography [type]="isRequired ? 'form-required' : 'default'" [ngClass]="labelClass">Số hợp đồng</label>`,
})
class CoreLabelHostComponent {
  isRequired = false;
  labelClass = '';
}

describe('DynamicDocumentWorkspaceComponent: dấu * của ô bắt buộc có điều kiện (APPLY_WHEN)', () => {
  const build = (requiredNow: boolean) => {
    const ws: any = Object.create(DynamicDocumentWorkspaceComponent.prototype);
    ws.isRequiredNow = () => requiredNow;
    return ws.buildItemClasses({ fieldKey: 'CONTRACT_NO' }, { code: 'PKTCL' }, 'col-span-12', false, true);
  };

  it('điều kiện đúng ⇒ nhãn có class dấu * riêng; sai ⇒ không có', () => {
    expect(build(true).label).toBe(`cmm-form-label ${CONDITIONAL_REQUIRED_LABEL_CLASS}`);
    expect(build(false).label).toBe('cmm-form-label');
  });

  it('class dấu * không bị cmmTypography gỡ khi item.isRequired = false (PKTCL Số hợp đồng / Số quyết định)', () => {
    const fixture = TestBed.createComponent(CoreLabelHostComponent);
    fixture.componentInstance.labelClass = build(true).label;
    fixture.detectChanges();
    const label: HTMLElement = fixture.nativeElement.querySelector('label');

    expect(label.classList).toContain(CONDITIONAL_REQUIRED_LABEL_CLASS);
  });
});
