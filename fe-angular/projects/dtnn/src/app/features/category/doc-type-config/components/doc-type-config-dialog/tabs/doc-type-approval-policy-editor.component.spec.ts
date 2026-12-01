import { ComponentFixture, TestBed } from '@angular/core/testing';
import { TranslateModule } from '@ngx-translate/core';
import { DocTypeApprovalPolicyEditorComponent } from './doc-type-approval-policy-editor.component';

describe('DocTypeApprovalPolicyEditorComponent', () => {
  let fixture: ComponentFixture<DocTypeApprovalPolicyEditorComponent>;

  beforeEach(() => {
    TestBed.configureTestingModule({ imports: [DocTypeApprovalPolicyEditorComponent, TranslateModule.forRoot()] });
    fixture = TestBed.createComponent(DocTypeApprovalPolicyEditorComponent);
    fixture.componentRef.setInput('param', '{}');
    fixture.detectChanges();
  });

  it('có đúng 1 gợi ý PIN dưới ô "Hệ thống ký số"', () => {
    const hints = Array.from<HTMLElement>(fixture.nativeElement.querySelectorAll('.remote-pin-hint'));
    expect(hints).toHaveSize(1);
    expect(hints[0].textContent?.trim()).toBe('Máy chủ ký thay — PIN nhập trên web không được xác minh.');
    const label = hints[0].previousElementSibling as HTMLElement;
    expect(label.textContent).toContain('Hệ thống ký số');
  });

  it('tham số JSON hỏng ⇒ không hiện gợi ý', () => {
    fixture.componentRef.setInput('param', '{oops');
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('.remote-pin-hint')).toBeNull();
  });
});
