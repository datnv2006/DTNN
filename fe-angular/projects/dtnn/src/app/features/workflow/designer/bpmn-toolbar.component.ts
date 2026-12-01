import { ChangeDetectionStrategy, Component, Input } from '@angular/core';
import { TranslatePipe } from '@ngx-translate/core';
import { CmmButtonComponent } from '@cdtnn-core/ui';

/** Toolbar thao tác view cho modeler: zoom in / zoom out / vừa khung. */
@Component({
  selector: 'cdtnn-bpmn-toolbar',
  standalone: true,
  imports: [TranslatePipe, CmmButtonComponent],
  template: `
    <div class="bpmn-toolbar">
      <cmm-button
        type="button"
        size="small"
        severity="secondary"
        [outlined]="true"
        icon="pi pi-search-plus"
        [ariaLabel]="'workflow.designer.zoomIn' | translate"
        (onClick)="stepZoom(0.1)"
      ></cmm-button>
      <cmm-button
        type="button"
        size="small"
        severity="secondary"
        [outlined]="true"
        icon="pi pi-search-minus"
        [ariaLabel]="'workflow.designer.zoomOut' | translate"
        (onClick)="stepZoom(-0.1)"
      ></cmm-button>
      <cmm-button
        type="button"
        size="small"
        severity="secondary"
        [outlined]="true"
        icon="pi pi-expand"
        [ariaLabel]="'workflow.designer.fit' | translate"
        (onClick)="fit()"
      ></cmm-button>
    </div>
  `,
  styles: [
    `
      .bpmn-toolbar {
        display: flex;
        gap: 0.5rem;
      }
    `,
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class BpmnToolbarComponent {
  @Input({ required: true }) modelerRef!: { current: any };

  stepZoom(delta: number): void {
    const canvas = this.getCanvas();
    if (canvas) {
      canvas.zoom(canvas.zoom() + delta);
    }
  }

  fit(): void {
    this.getCanvas()?.zoom('fit-viewport', 'auto');
  }

  private getCanvas(): any {
    return this.modelerRef?.current?.get('canvas');
  }
}
