import { CommonModule, Location } from '@angular/common';
import {
  ChangeDetectorRef,
  Component,
  computed,
  DestroyRef,
  ElementRef,
  EventEmitter,
  effect,
  Input,
  inject,
  OnInit,
  Output,
  QueryList,
  signal,
  TemplateRef,
  untracked,
  ViewChild,
  ViewChildren,
} from '@angular/core';
import { takeUntilDestroyed, toSignal } from '@angular/core/rxjs-interop';
import { type AbstractControl, type FormGroup, FormsModule, type ValidationErrors, type ValidatorFn } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';
import {
  CDTNNTableModule,
  CdtnnFileUploadComponent,
  CmmAutoCompleteComponent,
  CmmBadgeComponent,
  CmmButtonComponent,
  CmmCheckboxComponent,
  CmmDatepickerComponent,
  CmmDynamicFormModule,
  CmmEditorComponent,
  CmmInputnumberComponent,
  CmmInputText,
  CmmMultiselectComponent,
  CmmSearchInputComponent,
  CmmSelectComponent,
  CmmTagComponent,
  CmmTreeSelectComponent,
  type ColumnDefinition,
  CommonDialogService,
  DIALOG_ICON_ENUM,
  DialogConfirmComponent,
  DynamicFieldTypes,
  DynamicFormItem,
  StatusBadgeDirective,
  ToastService,
} from '@cdtnn-core/ui';
import { ProcessTreePanelComponent } from '@components/process-tree/components/process-tree-panel/process-tree-panel.component';
import { IMPORT_DECISION_FIELD } from '@components/process-tree/constants/import-tree.const';
import type { ProcessTreeOpenStep } from '@components/process-tree/dto/process-tree.dto';
import { ApDomainService } from '@features/category/ap-domain/services/ap-domain.service';
import { DocFieldRule, DocType, DocTypeField } from '@features/category/doc-type/dto/doc-type.dto';
import { DocTypeService } from '@features/category/doc-type/services/doc-type.service';
import { DocTypeConfigChangeService } from '@features/category/doc-type/services/doc-type-config-change.service';
import { PinDialogComponent } from '@features/quality/shared/components/pin-dialog/pin-dialog.component';
import {
  SubmitApprovalDialogComponent,
  type SubmitApprovalDialogData,
} from '@features/quality/shared/components/submit-approval-dialog/submit-approval-dialog.component';
import { SIM_SIGN_BASE, SimSignLauncher } from '@features/sim-sign/services/sim-sign-launcher.service';
import {
  type ReasonDialogLabels,
  RejectDialogComponent,
} from '@features/quality/shared/components/reject-dialog/reject-dialog.component';
import { TranslateService } from '@ngx-translate/core';
import { formatDate, toApiDate } from '@utils/format-date';
import { isDateTimeWidget, parseDateTimeValue, toIsoDateTimeMinute } from '../../utils/datetime-field.util';
import { approvesWithoutPin } from '../../utils/document-file-name.util';
import { fixedSingleRow, isFixedSingleRowGrid, prefilledGridRows } from '../../utils/grid-prefill.util';
import { isGridRowDeletable } from '../../utils/grid-row-delete.util';
import { type SerialGateAction, serialGateReason } from '../../utils/serial-gate.util';
import { scalarText } from '@utils/scalar-text';
import { saveAs } from 'file-saver';
import type { TreeNode } from 'primeng/api';
import type { DynamicDialogRef } from 'primeng/dynamicdialog';
import {
  catchError,
  debounceTime,
  finalize,
  firstValueFrom,
  forkJoin,
  map,
  type Observable,
  of,
  type Subscription,
  skip,
  switchMap,
  take,
} from 'rxjs';
import {
  type DocumentPrintPreviewData,
  DocumentPrintPreviewDialogComponent,
} from '../../components/document-print-preview-dialog/document-print-preview-dialog.component';
import { AttachmentViewDialogComponent } from '../../components/attachment-view-dialog/attachment-view-dialog.component';
import { VtSignDialogComponent, type VtSignDialogData } from '../../components/vt-sign-dialog/vt-sign-dialog.component';
import { ProcessContextBarComponent } from '../../components/process-context-bar/process-context-bar.component';
import {
  type SerialImportRow,
  type SerialItem,
  SerialPickerComponent,
  type SerialPickerStatus,
} from '../../components/serial-picker/serial-picker.component';
import { SignerPlanApiService } from '../../components/signer-plan-dialog/signer-plan-api.service';
import { confirmExtSign, confirmSigners } from '../../components/signer-plan-dialog/signer-plan-dialog.component';
import type { DocHeaderDto } from '../../dto/document-dynamic.dto';
import { DocApprovalFlowService, type SubmitChoice } from '../../services/doc-approval-flow.service';

/** Lựa chọn ở popup Hình thức gửi duyệt + mã PIN người lập đã nhập ở popup "Gửi duyệt — Ký số" (md 08). */
type VtSubmitChoice = SubmitChoice & { pin?: string };
import type { GridImportResult, SerialContext } from '../../services/document-dynamic.service';
import { DocumentDynamicService } from '../../services/document-dynamic.service';
import { ProcessContextStore } from '../../services/process-context.store';
import {
  type DocRuleContext,
  firstHeaderFieldError,
  isActiveRule,
  maxLengthOf,
  RULE_STEP,
  type RuleStep,
  type RuleViolation,
  ruleDependencyKeys,
  ruleMentionsStep,
  todayRelativeDate,
  uniqueSelectColumns,
  validateDocRules,
} from '../../utils/doc-field-rule.util';
import {
  type DocLookupConfig,
  type DocLookupResult,
  findLookupFor,
  isLookupApplicable,
  LOOKUP_DEBOUNCE_MS,
  LOOKUP_ON_EDIT,
  lookupEditMode,
  planLookupFill,
  toLookupControlValue,
} from '../../utils/doc-lookup.util';
import { DELETE_CONFIRM_TITLE_KEY, deleteConfirmDescription } from '../../utils/document-delete-confirm.util';
import {
  buildDependencyParams,
  evaluateApplyWhen,
  evaluateDefaultExpr,
  evaluateGridCellReadonly,
  isGridLockedByCondition,
  evaluateReadonlyWhen,
  evaluateRowFormula,
  evaluateVisibleWhen,
  type FieldValues,
  GOODS_GROUP_FIELD_KEY,
  isAggregateDefaultExpr,
  isAlwaysHidden,
  isEmptyValue,
  isRowFormulaExpr,
  isSingleCheckRuleFor,
  isSourceDefaultExpr,
  soleChoice,
  isSumDefaultExprFor,
  optionalFieldKeys,
  PROCESS_INSTANCE_FIELD_KEY,
  parseFieldKeys,
} from '../../utils/document-field-dependency.util';
import {
  buildLayoutSegments,
  DOCUMENT_FORM_GRID_STYLES,
  gridEmptyMessageFor,
  isGroupedNumberKey,
  isPlainNumberText,
  isRemoteOptionSource,
  isSourceSuggestCol,
  isUntitledSection,
  isYearFieldKey,
  resolveColSpanClass,
  sectionTitleFor,
  sortItemsBySectionOrder,
  sqlColOptionKey,
} from '../../utils/document-form-layout.util';
import { matchImportOption, normalizeImportDate } from '../../utils/grid-import.util';
import {
  buildSourceParams,
  gridSourceParams,
  isGridSourceParent,
  isSqlSourceGrid,
  mergeSourceRows,
  rowIdentityKeys,
  toGridRows,
} from '../../utils/grid-row-source.util';
import {
  groupsMissingSigner,
  isSignerExclusiveGrid,
  isSignerGroupGrid,
  missingSignerMessage,
  SIGNER_GROUP_KEY,
  SIGNER_TICK_KEY,
  tickIfFirstOfGroup,
  untickOthersInExclusiveGroup,
  untickOthersInGroup,
} from '../../utils/grid-signer-group.util';
import { resolveGridTitle } from '../../utils/grid-title.util';
import { toneTextClass } from '../../utils/option-tone.util';
import { kindFieldLabel } from '../../utils/kind-field-label.util';
import type { DocumentDirection } from '../../utils/menu-process-context.util';
import {
  cleanInspectionTimes,
  cleanNumberInput,
  enteredQualityCriterion,
  HANDOVER_DECIMAL_FIELDS,
  QUALITY_INSPECTION_TIMES_NOTICE,
  QUALITY_STANDARD_HINT,
  qualityBlankGrid,
  QUALITY_HANDOVER_REF_FIELD,
  QUALITY_HANDOVER_REF_GRID,
  qualityHandoverRefApplies,
  qualityInlineErrorsApply,
  qualityKind,
  qualityLabStyleDocApplies,
  qualityLocationComplete,
  QUALITY_LOCATION_FIELD,
  QUALITY_LOCATION_FULL_MESSAGE,
  qualityLocationFullyChosen,
  qualityLocationError,
  isDigitsTextField,
  applyDigitsTextProps,
  LAB_SAMPLING_MINUTES_COPY,
  qualityStandardHintApplies,
  QUALITY_VT_EXTERNAL_SUBMITTED_MESSAGE,
  QUALITY_VT_PREVIEW_SECTION_TITLE,
  QUALITY_VT_SEARCH_KEYS,
  accessTokenUsername,
  qualityVtFirstSignerMismatch,
  qualityVtNoSignerMessage,
  QUALITY_VT_FILE_ACCEPT,
  QUALITY_VT_FILE_MAX_BYTES,
  QUALITY_VT_GRID_EMPTY_VIEW,
  QUALITY_VT_GRID_HINT_ADD,
  QUALITY_VT_GOODS_KEY,
  QUALITY_VT_GRID_HINT_EMPTY,
  QUALITY_VT_NEXT_STEP_NOTICE,
  QUALITY_VT_SUBMIT_FILE_ACCEPT,
  QUALITY_VT_SUBMIT_SIGN_CONFIRM,
  QUALITY_VT_SUBMIT_SIGN_HINT,
  QUALITY_VT_SUBMIT_SIGN_TITLE,
  qualityVtSignedMessage,
  qualityVtSignLabel,
  qualityVtSignProgress,
  qualityVtSignSteps,
  qualityVtContractDetail,
  qualityVtContractSuggestions,
  qualityVtFileAccepted,
  qualityVtFileTooLarge,
  qualityVtPrototypeApplies,
  qualityVtSavedMessage,
  sensoryQualityCell,
  summarizeQuality,
} from '../../utils/quality-document-policy.util';
import { CurrentUserService } from '@core/services/current-user.service';
import { TokenService } from '@core/services/token.service';
import { openRequiredTextDialog } from '../../utils/required-text-dialog.util';
import {
  inspectionTimeKeys,
  inspectionTimePrefill,
  isInspectionFilterEntry,
} from '../../utils/route-inspection-prefill.util';
import {
  DOCUMENT_APPROVAL_STATUS,
  DOCUMENT_APPROVAL_STATUS_OPTIONS,
  DOCUMENT_EXECUTION_STATUS,
  DOCUMENT_EXECUTION_STATUS_LABELS,
} from '../document-list/document-list.const';
import { cancelReservedForOther, isImportDecisionApprovalOpen } from '../document-list/document-list-row-actions';

export type { DocumentDirection };

/** Giá trị bất kỳ → chuỗi: null/undefined là rỗng, object được JSON hoá thay vì "[object Object]". */
function stringifyValue(value: unknown): string {
  if (value === null || value === undefined) {
    return '';
  }
  if (Array.isArray(value)) {
    return value.join(',');
  }
  return typeof value === 'object' ? JSON.stringify(value) : scalarText(value);
}

type TreeSelectModel = TreeNode | TreeNode[] | null;

/** 3 bảng Thành phần tham dự của Biên bản bàn giao hồ sơ. */
const HANDOVER_REP_GRIDS: ReadonlySet<string> = new Set(['RECEIVER_REPS', 'WAREHOUSE_REPS', 'DELIVERER_REPS']);

/** Khoá trường của ô chọn vị trí kho trên form động (cây Chi cục → Điểm kho → Nhà kho → Ngăn → Lô). */
const LOCATION_TREE_KEYS: ReadonlySet<string> = new Set([
  'QUALITY_LOCATION_ID',
  'WAREHOUSE_ID',
  'STOREHOUSE_ID',
  'COMPARTMENT_ID',
  'LOT_ID',
]);
/** Class của nút cha không chọn được — ăn style toàn cục `.preservation-location-panel` (con trỏ tay). */
const LOCATION_GROUP_CLASS = 'preservation-location-group';
/**
 * Nhãn ô bắt buộc có điều kiện. Không dùng `cmm-typography-form-required`: nhãn của core có
 * `[type]="item.isRequired ? 'form-required' : 'default'"` nên cmmTypography gỡ đúng class đó khi isRequired = false.
 */
export const CONDITIONAL_REQUIRED_LABEL_CLASS = 'workspace-required-label';
const WH_LEVEL_ORDER: readonly string[] = ['BRANCH', 'SITE', 'BUILDING', 'COMPARTMENT', 'LOT'];
/** Cùng bộ icon với cây kho của Sổ theo dõi bảo quản (preservation-diary-tree-select). */
const WH_LEVEL_ICON: Readonly<Record<string, string>> = {
  BRANCH: 'pi pi-building',
  SITE: 'pi pi-warehouse',
  BUILDING: 'pi pi-home',
  COMPARTMENT: 'pi pi-server',
  LOT: 'pi pi-box',
};

/** Chép vào `target` các cặp có giá trị (khác null/undefined/''); cặp sau đè cặp trước. */
function assignNonEmpty(target: Record<string, unknown>, entries: Iterable<readonly [string, unknown]>): void {
  for (const [key, value] of entries) {
    if (value !== null && value !== undefined && value !== '') {
      target[key] = value;
    }
  }
}

function startOfDay(d: Date): Date {
  const copy = new Date(d);
  copy.setHours(0, 0, 0, 0);
  return copy;
}

/** Nhãn option là ngày ISO `yyyy-MM-dd`, có thể kèm giờ (`T…` hoặc cách một khoảng trắng). */
const ISO_DATE_LABEL_RE = /^\d{4}-\d{2}-\d{2}(?:[T ].*)?$/;

/** Giá trị ô ngày (Date, chuỗi ISO yyyy-MM-dd…) → Date đầu ngày; rỗng / sai dạng ⇒ null. */
function toDateOrNull(value: unknown): Date | null {
  if (value === null || value === undefined || value === '') {
    return null;
  }
  let d: Date;
  if (value instanceof Date) {
    d = value;
  } else if (typeof value === 'string' || typeof value === 'number') {
    d = new Date(String(value));
  } else {
    return null;
  }
  return Number.isNaN(d.getTime()) ? null : startOfDay(d);
}

function sameDay(a: unknown, b: Date | null): boolean {
  const da = toDateOrNull(a);
  return da === null || b === null ? da === b : da.getTime() === b.getTime();
}

type DateBounds = { min: Date | null; max: Date | null };

const DATE_LOWER_OPS = new Set(['GTE', 'GT', '>=', '>']);
const DATE_UPPER_OPS = new Set(['LTE', 'LT', '<=', '<']);

/** Ô ngày so sánh được dùng làm ngưỡng khi phép so thuộc nhóm `ops`. */
const boundFrom = (other: Date | null, op: string, ops: ReadonlySet<string>): Date | null =>
  other && ops.has(op) ? other : null;

/** Bề rộng tối thiểu cột lưới theo widget — không khai thì core co cột bằng chữ tiêu đề, ô nhập bị bóp nhỏ. */
const GRID_COL_MIN_WIDTH: Record<string, string> = {
  INPUT: '200px',
  TEXTAREA: '240px',
  SELECT: '200px',
  RADIO: '200px',
  MULTISELECT: '240px',
  TREESELECT: '240px',
  MULTITREESELECT: '240px',
  NUMBER: '200px',
  DATE: '200px',
  FILE: '240px',
  LABEL: '200px',
  PREVIEW: '200px',
  CHECKBOX: '90px',
  TOGGLE: '200px',
};

/** Ngưỡng của một luật trên ô ngày: MIN/MAX theo TODAY, COMPARE theo ô ngày khác. */
function ruleDateBound(r: any, values: FieldValues): DateBounds {
  const kind = String(r.ruleKind ?? '').toUpperCase();
  const op = String(r.compareOp ?? '').toUpperCase();
  // TODAY / TODAY-2 / TODAY+1 — cùng luật kiểm khi lưu (`todayRelativeDate`)
  const today = kind === 'MIN' || kind === 'MAX' ? todayRelativeDate(r.ruleParam) : null;
  const other = kind === 'COMPARE' && r.compareField ? toDateOrNull(values[r.compareField]) : null;
  const lower = kind === 'MIN' ? today : boundFrom(other, op, DATE_LOWER_OPS);
  const upper = kind === 'MAX' ? today : boundFrom(other, op, DATE_UPPER_OPS);
  return { min: lower, max: upper };
}

/** Gộp mọi luật của ô ngày, lấy ngưỡng chặt hơn. */
function dateBoundsOf(fieldKey: string, rules: any[], values: FieldValues): DateBounds {
  const bounds: DateBounds = { min: null, max: null };
  for (const r of rules) {
    if (r.fieldKey !== fieldKey) {
      continue;
    }
    const { min, max } = ruleDateBound(r, values);
    if (min && (!bounds.min || min > bounds.min)) {
      bounds.min = min;
    }
    if (max && (!bounds.max || max < bounds.max)) {
      bounds.max = max;
    }
  }
  return bounds;
}

/** Khoá cây tiến trình điền Số QĐ của nhánh (IMPORT_DECISION_FIELD.parentDecisionNo) và vai liên kết của ô đó. */
const TREE_DECISION_PREFILL_KEY = IMPORT_DECISION_FIELD.parentDecisionNo;
const DECISION_LINK_TYPE = 'DECISION';
/** Chờ form dựng xong để điền giá trị cây tiến trình gửi sang: 60 lượt × 50 ms ≈ 3 giây (form nhiều lưới dựng lâu). */
const PREFILL_RETRY_LIMIT = 60;
const PREFILL_RETRY_MS = 50;

/** Form có control `key`, kể cả control đang disabled (`FormGroup.contains` bỏ qua control disabled). */
const hasControl = (form: FormGroup, key: string): boolean => form.get(key) !== null;

/** Khoá các ô đầu form của biểu mẫu (cột lưới nằm ở `grids`, không thuộc đây). */
const headerKeys = (doc: DocType): ReadonlySet<string> => new Set((doc.fields ?? []).map((f) => f.fieldKey));

/** Mục cây phẳng: một bước quy trình (khoá `stepKey`) — cùng mã chứng từ có thể ở nhiều bước (BBLM trước / sau nhập kho). */
type TreeDocType = DocType & { stepKey?: string };

/**
 * Khoá so sánh 2 giá trị ô — giữ đúng kết quả của `String(v ?? '')` trước đây (mảng nối bằng dấu phẩy,
 * `[]` ⇒ '', Date theo `Date#toString`, object khác ⇒ "[object Object]"), nhưng viết tường minh.
 */
function fieldValueKey(value: unknown): string {
  if (value === null || value === undefined) {
    return '';
  }
  if (Array.isArray(value)) {
    return value.map((item) => fieldValueKey(item)).join(',');
  }
  if (typeof value === 'string') {
    return value;
  }
  if (typeof value === 'number' || typeof value === 'boolean' || typeof value === 'bigint') {
    return String(value);
  }
  if (value instanceof Date) {
    return value.toString();
  }
  return Object.prototype.toString.call(value);
}

function resolveVisibilityConfig(
  fieldExpr: string | null | undefined,
  sectionExpr: string | null | undefined,
  context: () => FieldValues,
): { hidden: boolean; visibleWhen?: () => boolean } {
  const hidden = isAlwaysHidden(fieldExpr) || isAlwaysHidden(sectionExpr);
  if (hidden || !(fieldExpr?.trim() || sectionExpr?.trim())) {
    return { hidden };
  }
  return {
    hidden: false,
    visibleWhen: () => evaluateVisibleWhen(sectionExpr, context()) && evaluateVisibleWhen(fieldExpr, context()),
  };
}

/** Sự kiện sau khi lưu thành công khi workspace được nhúng (`embedded`): host dùng để đồng bộ URL / khoá ô của mình. */
export interface DynamicDocumentSavedEvent {
  docHeaderId: number;
  /** `true` = lưu xong chuyển sang chế độ Xem; `false` = ở lại chế độ Sửa. */
  viewMode: boolean;
}

/** Khoá so ngữ cảnh nhãn theo hình thức giữa 2 lần render. */
function labelContextKey(c: { method?: string | null; direction?: string | null }): string {
  return `${c.method ?? ''}|${(c.direction ?? '').toUpperCase()}`;
}

@Component({
  selector: 'app-dynamic-document-workspace',
  standalone: true,
  imports: [
    CommonModule,
    FormsModule,
    StatusBadgeDirective,
    CmmDynamicFormModule,
    CmmEditorComponent,
    CmmButtonComponent,
    CmmCheckboxComponent,
    CmmSelectComponent,
    CmmMultiselectComponent,
    CmmTagComponent,
    CmmTreeSelectComponent,
    CmmBadgeComponent,
    CmmInputText,
    CmmInputnumberComponent,
    CmmDatepickerComponent,
    CmmSearchInputComponent,
    CDTNNTableModule,
    CdtnnFileUploadComponent,
    CmmAutoCompleteComponent,
    ProcessContextBarComponent,
    ProcessTreePanelComponent,
    SerialPickerComponent,
    StatusBadgeDirective,
  ],
  providers: [ProcessContextStore],
  template: `
    <div class="dynamic-document-layout h-full flex flex-col bg-[#f8fafc] text-gray-800">
      
      <!-- TOP HEADER (nhúng: host tự có tiêu đề) -->
      @if (!embedded) {
      <div class="bg-white border-b border-gray-200 px-6 py-3 flex items-center justify-between shadow-xs flex-shrink-0">
        <div class="breadcrumb flex items-center text-sm gap-3">
          <cmm-button
            type="button"
            icon="pi pi-angle-double-left"
            [text]="true"
            [rounded]="true"
            size="small"
            ariaLabel="Quay lại"
            (onClick)="goBack()"
          />

          <div class="flex items-center gap-2">
            <span class="text-[#CB2127] text-base font-bold">
              {{ headerTitle() }}
            </span>
          </div>
        </div>
      </div>
      }

      <!-- NGỮ CẢNH MENU ĐỘNG: Loại hàng × Hình thức (MENU_ITEM_PROCESS) — chỉ có khi mở từ lá menu động -->
      @if (ctx.menuItem()) {
        <app-process-context-bar
          class="flex-shrink-0"
          [title]="ctx.title()"
          [goodsOptions]="ctx.goodsOptions()"
          [methodOptions]="ctx.methodOptions()"
          [goods]="ctx.selectedGoods()"
          [method]="ctx.selectedMethod()"
          [warning]="ctx.warning()"
          [methodHints]="ctx.methodHints()"
          (goodsChange)="onContextGoodsChange($event)"
          (methodChange)="onContextMethodChange($event)"
        />
      } @else if (ctx.warning()) {
        <div class="mx-6 mt-3 text-xs px-3 py-2 rounded-md bg-amber-50 text-amber-800 border border-amber-200">
          {{ ctx.warning() }}
        </div>
      }

      <!-- MAIN SPLIT CONTENT -->
      <!-- KHÔNG đặt overflow ở .main-body/.content-area: shell (.app-shell, min-height:100vh) cuộn theo
           cửa sổ, và mọi tổ tiên có overflow ≠ visible sẽ chặn sticky của header form bên dưới. -->
      <div class="main-body flex flex-1">
        
        <!-- CỘT BÊN TRÁI: CÂY TIẾN TRÌNH (nhập và xuất); chiều xuất chưa dựng được cây thì kèm danh sách biểu mẫu -->
        @if (!hideTree() && !embedded) {
        <div class="tree-sidebar w-[370px] bg-white border-r border-gray-200 p-4 overflow-y-auto flex-shrink-0 flex flex-col gap-3">

          <cdtnn-process-tree-panel
            [direction]="currentDirection()"
            [docTypes]="docTypeList()"
            [processKey]="ctx.selectedProc()?.processKey ?? null"
            [decisionId]="treeDecisionId()"
            [restoreAddNode]="ctx.selectedProc() ? treeRestoreNode() : null"
            (openStep)="openTreeStep($event)"
            (changed)="onTreeChanged($event)"
            (unsupported)="treeUnsupported.set($event)"
          />

          <div class="flex flex-col gap-3" [class.hidden]="!showFlatDocList()">
          <div class="flex items-center justify-between pb-2 border-b border-gray-100">
            <div class="flex items-center gap-2">
              <i class="pi pi-sitemap text-[#CB2127] text-sm"></i>
              <span class="text-xs font-bold text-gray-800 uppercase tracking-wide">
                {{ ctx.stepDocs() ? 'Bước quy trình' : 'Biểu mẫu hệ thống' }}
              </span>
              <cmm-badge severity="secondary" [value]="filteredDocTypeList().length" />
            </div>
            <span *ngIf="loadingTree" class="text-xs text-gray-400 flex items-center gap-1">
              <i class="pi pi-spin pi-spinner text-[10px]"></i> Đang tải...
            </span>
          </div>

          <!-- TÌM KIẾM NHANH BIỂU MẪU -->
          <cmm-search-input
            [ngModel]="docSearchKeyword()"
            (ngModelChange)="docSearchKeyword.set($event)"
            [showClear]="true"
            placeholder="Tìm theo tên hoặc mã biểu mẫu..."
          />

          <!-- SKELETON KHI ĐANG TẢI CÂY -->
          <div *ngIf="loadingTree && docTypeList().length === 0" class="flex flex-col gap-2.5 py-1 animate-pulse">
            <div *ngFor="let s of [1, 2, 3, 4, 5]" class="flex items-center gap-2.5 p-2 rounded-lg bg-gray-50 border border-gray-100">
              <div class="w-5 h-5 rounded-full bg-gray-200 flex-shrink-0"></div>
              <div class="flex-1 space-y-1.5 min-w-0">
                <div class="h-3 bg-gray-200 rounded w-3/4"></div>
                <div class="h-2 bg-gray-200 rounded w-1/3"></div>
              </div>
            </div>
          </div>

          <!-- CÂY TIẾN TRÌNH BIỂU MẪU (CHUẨN GIAO DIỆN PROCESS-TREE) -->
          <div *ngIf="!loadingTree || docTypeList().length > 0" class="wf-tree-container">
            <ul class="wf-tree-list">
              <li
                *ngFor="let doc of filteredDocTypeList(); let idx = index; trackBy: trackByTreeDoc"
                class="wf-tree-item"
                [class.is-selected]="isTreeDocSelected(doc)"
                [class.is-inactive]="doc.status !== 1"
                [class.is-last]="idx === filteredDocTypeList().length - 1"
              >
                <div
                  class="wf-tree-row"
                  (click)="onTreeSelect(doc)"
                  [title]="doc.name + ' (' + doc.code + ')'"
                >
                  <!-- RAIL: VÒNG TRÒN SỐ VÀ ĐƯỜNG KẺ NỐI DỌC TIẾN TRÌNH -->
                  <div class="wf-tree-rail">
                    <span
                      class="wf-tree-circle"
                      [ngClass]="{
                        'wf-tree-circle--inactive': doc.status !== 1,
                        'wf-tree-circle--active': doc.status === 1 && isTreeDocSelected(doc),
                        'wf-tree-circle--completed': doc.status === 1 && !isTreeDocSelected(doc)
                      }"
                    >
                      {{ idx + 1 }}
                    </span>
                  </div>

                  <!-- BODY: TÊN CHỨNG TỪ, MÃ CODE, BADGE TRẠNG THÁI VÀ NÚT TẠO MỚI (+) CÙNG 1 DÒNG CHUẨN PROCESS-TREE -->
                  <div class="wf-tree-body">
                    <div class="wf-tree-label-line">
                      <span class="wf-tree-label-text">{{ doc.name }}</span>
                      <span class="wf-tree-code">({{ doc.code }})</span>
                      @if (doc.status === 1) {
                        <span class="inline-flex" (click)="$event.stopPropagation()">
                          <cmm-button
                            type="button"
                            icon="pi pi-plus"
                            [text]="true"
                            [rounded]="true"
                            size="small"
                            ariaLabel="Lập chứng từ mới theo mẫu này"
                            (onClick)="openBlankForm(doc)"
                          />
                        </span>
                      }
                    </div>
                  </div>
                </div>
              </li>
            </ul>

            <div *ngIf="!loadingTree && filteredDocTypeList().length === 0" class="text-center py-8 text-gray-400 text-xs">
              Không tìm thấy biểu mẫu hệ thống nào phù hợp.
            </div>
          </div>
          </div>

        </div>
        }

        <!-- CỘT BÊN PHẢI: FORM NHẬP LIỆU CỦA BIỂU MẪU ĐƯỢC CHỌN (DYNAMIC FORM) -->
        <div class="content-area flex-1 min-w-0 bg-gray-50 pb-6 flex flex-col gap-4">
          
          <!-- KHI ĐANG TẢI THUỘC TÍNH CỦA BIỂU MẪU -->
          <div *ngIf="loadingForm || (loadingTree && !selectedDoc)" class="bg-white border border-gray-200 p-12 text-center text-gray-500 flex flex-col items-center justify-center min-h-[350px]">
            <i class="pi pi-spin pi-spinner text-3xl mb-3 text-[#CB2127]"></i>
            <p class="text-sm font-medium">Đang tải cấu hình trường thuộc tính từ CSDL...</p>
            <p class="text-xs text-gray-400 mt-1">Vui lòng chờ trong giây lát.</p>
          </div>

          <!-- KHI ĐÃ TẢI XONG VÀ CÓ BIỂU MẪU ĐƯỢC CHỌN -->
          <div *ngIf="!loadingForm && !loadingTree && selectedDoc" class="bg-white border border-gray-200 p-6 flex flex-col gap-6">
            
            <!-- HEADER FORM BIỂU MẪU: DÍNH TRÊN CÙNG KHI CUỘN (cuộn theo cửa sổ, xem ghi chú ở .main-body); -mt-4/pt-4 giữ nguyên vị trí lúc chưa cuộn -->
            <div class="sticky top-0 z-10 bg-white -mt-4 pt-4 flex items-center justify-between pb-4 border-b border-gray-100"
              [class.vt-proto-header]="vtUi()">
              <div class="flex items-center gap-3" [class.min-w-0]="vtUi()">
                <h1 class="text-xl font-bold text-[#CB2127]">
                  {{ selectedDoc.name }}
                </h1>
                <!-- Nhãn trạng thái cạnh tiêu đề (MD: "chưa có nhãn trạng thái" khi Thêm mới) -->
                @if (recordId() && requireApproval() && statusLabel()) {
                  <span class="vt-badge" cmmStatusBadge [status]="statusBadge()" [statusText]="statusLabel()!"
                    [class.workspace-badge--draft]="approvalStatus() === approvalStatusCode.draft"></span>
                }

              </div>

              <div class="flex items-center gap-2" [class.flex-shrink-0]="vtUi()">
                <!-- Gửi duyệt bản Dự thảo đã lưu (đang Sửa thì dùng "Lưu và gửi duyệt") -->
                @if (recordId() && requireApproval() && formLocked() && canSubmitRecord()) {
                  <!-- md 08 / prototype: Gửi duyệt là nút viền, Chỉnh sửa mới là nút đặc -->
                  <cmm-button
                    type="button"
                    label="Gửi duyệt"
                    icon="pi pi-send"
                    [outlined]="vtUi()"
                    size="small"
                    [disabled]="saving() || !!serialBlockedReason('submit')"
                    [attr.title]="serialBlockedReason('submit')"
                    (onClick)="onSubmitRecord()"
                  />
                }

                <!-- Đang lập / sửa: Hủy (không lưu) · Làm mới (chỉ khi lập mới) đứng đầu — quy-uoc-ql-nk.md -->
                @if (!formLocked()) {
                  <!-- md 08: màn Thêm mới không có Hủy (Làm mới · Xem trước · Lưu và gửi duyệt · Lưu) -->
                  @if (!(vtUi() && !recordId())) {
                  <!-- Phiếu kiểm nghiệm (md 03, DTNN_2026_PM-776): nút này mang nhãn "Đóng" -->
                  <cmm-button
                    type="button"
                    [label]="isQualityLab() ? 'Đóng' : 'Hủy'"
                    icon="pi pi-times"
                    severity="secondary"
                    [outlined]="true"
                    size="small"
                    [disabled]="saving()"
                    (onClick)="onCancelEdit()"
                  />
                  }
                  @if (!recordId()) {
                    <cmm-button
                      type="button"
                      label="Làm mới"
                      icon="pi pi-refresh"
                      severity="secondary"
                      [outlined]="true"
                      size="small"
                      [disabled]="saving()"
                      (onClick)="onResetForm()"
                    />
                  }
                }

                <!-- Xem văn bản: Chờ duyệt / Đã duyệt thì đứng cuối nhóm nút xử lý (xem bên dưới) -->
                @if (!previewLast() && printable()) {
                <cmm-button
                  type="button"
                  [label]="previewLabel()"
                  icon="pi pi-eye"
                  [outlined]="true"
                  size="small"
                  (onClick)="onPreviewPrint()"
                />
                }

                <!-- Nhóm nút chế độ Xem — cả khi mở Sửa mà bản ghi không sửa được (form khoá như Xem) -->
                @if (formLocked() && recordId()) {
                  @if (canDeleteRecord()) {
                    <cmm-button
                      type="button"
                      label="Xóa"
                      icon="pi pi-trash"
                      severity="danger"
                      [outlined]="true"
                      size="small"
                      [disabled]="saving()"
                      (onClick)="onDelete()"
                    />
                  }
                  @if (canEditRecord()) {
                    <cmm-button
                      type="button"
                      label="Chỉnh sửa"
                      icon="pi pi-pencil"
                      size="small"
                      [disabled]="saving()"
                      (onClick)="onEnterEdit()"
                    />
                  }
                }
                @if (canCancelDocument()) {
                  <cmm-button
                    type="button"
                    label="Hủy văn bản"
                    icon="pi pi-ban"
                    severity="danger"
                    [outlined]="true"
                    size="small"
                    [disabled]="saving()"
                    (onClick)="onCancelDocument()"
                  />
                }
                @if (canDecide()) {
                  <cmm-button
                    type="button"
                    label="Từ chối"
                    icon="pi pi-times-circle"
                    severity="danger"
                    [outlined]="true"
                    size="small"
                    [disabled]="saving()"
                    (onClick)="onReject()"
                  />
                  <cmm-button
                    type="button"
                    label="Phê duyệt"
                    icon="pi pi-file-edit"
                    size="small"
                    [loading]="saving()"
                    [disabled]="saving()"
                    (onClick)="onApprove()"
                  />
                }
                @if (previewLast() && printable()) {
                <cmm-button
                  type="button"
                  [label]="previewLabel()"
                  icon="pi pi-eye"
                  [outlined]="true"
                  size="small"
                  (onClick)="onPreviewPrint()"
                />
                }
                <!-- md 08: Bước tiếp theo ở bản Đã duyệt / Từ chối (chưa ghép luồng cây — chỉ báo) -->
                @if (vtUi() && formLocked() && recordId() && (approvalStatus() === approvalStatusCode.approved || approvalStatus() === approvalStatusCode.rejected)) {
                  <cmm-button
                    type="button"
                    label="Bước tiếp theo"
                    icon="pi pi-plus"
                    size="small"
                    (onClick)="onVtNextStep()"
                  />
                }
                @if (!vtUi() && recordId() && formLocked() && approvalStatus() === approvalStatusCode.approved && isQualityForm() && !isQualityLab()) {
                  <cmm-button type="button" label="Bước tiếp theo" icon="pi pi-arrow-right" size="small"
                    [disabled]="saving() || !!approvalWarning()" (onClick)="onNextStep()" />
                }
                @if (!formLocked()) {
                  @if (requireApproval()) {
                    <cmm-button
                      type="button"
                      label="Lưu và gửi duyệt"
                      icon="pi pi-send"
                      size="small"
                      [loading]="saving()"
                      [disabled]="saving() || !!serialBlockedReason('submit')"
                      [attr.title]="serialBlockedReason('submit')"
                      (onClick)="onSaveAndSubmit()"
                    />
                  }
                  <!-- Lưu: giữ Dự thảo. Chứng từ không qua trình ký (REQUIRE_APPROVAL = 0) chỉ có nút này -->
                  <cmm-button
                    type="button"
                    label="Lưu"
                    icon="pi pi-save"
                    size="small"
                    [loading]="saving()"
                    [disabled]="saving() || !!serialBlockedReason('save')"
                    [attr.title]="serialBlockedReason('save')"
                    (onClick)="onSaveDraft()"
                  />
                  <!-- Toolbar Sửa có Xóa ở cuối: md 08 (Hủy · Xem trước · Lưu và gửi duyệt · Lưu · Xóa) và biểu mẫu QLCL (MD) -->
                  @if (recordId() && (vtUi() || isQualityForm()) && canDeleteRecord()) {
                    <cmm-button
                      type="button"
                      label="Xóa"
                      icon="pi pi-trash"
                      severity="danger"
                      [outlined]="true"
                      size="small"
                      [disabled]="saving()"
                      (onClick)="onDelete()"
                    />
                  }
                }
              </div>
            </div>

            <!-- RENDER CÁC TRƯỜNG THUỘC TÍNH VÀ LƯỚI CHI TIẾT ĐỘNG (DOC_TYPE_FIELD & DOC_TYPE_GRID) -->
            <div *ngIf="dynamicFormConfig().length > 0 || dynamicGrids().length > 0" class="flex flex-col gap-6">
              
              @if (formNotice()) {
                <div class="rounded-lg border border-red-300 bg-red-50 px-4 py-3 text-sm text-red-700" role="alert">⚠ {{ formNotice() }}</div>
              }
              @if (approvalWarning()) {
                <p class="text-sm text-amber-700" role="status">{{ approvalWarning() }}</p>
              }
              @if (qualityStandardEmptyHint()) {
                <p class="text-sm text-gray-500">{{ qualityStandardHint }}</p>
              }
              @if (isQualityLab() && qualityStandardNeedsLocation()) {
                <p class="text-sm text-gray-500">Chọn đủ Điểm kho, Kho, Ngăn, Lô để nạp bảng chỉ tiêu theo Tên hàng.</p>
              }
              <!-- CÁC KHỐI TRƯỜNG VÀ LƯỚI XEN KẼ THEO THỨ TỰ CẤU HÌNH "KHỐI TRÊN FORM" -->
              @for (seg of layoutSegments(); track seg.key) {
              @if (seg.kind === 'form') {
                <!-- ĐOẠN KHỐI TRƯỜNG (DOC_TYPE_FIELD) -->
                <div [class]="vtUi() ? 'bg-[#F7F8F9] rounded-xl px-5 py-4' : ''">
                  <cmm-dynamic-form #df [config]="seg.items" />
                </div>
              } @else if (seg.kind === 'title') {
                <!-- TIÊU ĐỀ KHỐI CÓ LƯỚI (khối trộn trường + lưới) — cùng kiểu tiêu đề nhóm của form -->
                @if (blockVisible(seg.gridKeys, seg.items)) {
                  @if (blockTitle(seg.title, seg.sectionCode); as title) {
                    <div class="cmm-dynamic-form"><h4>{{ title }}</h4></div>
                  }
                }
              } @else {
                <!-- LƯỚI CHI TIẾT TRONG FORM (DOC_TYPE_GRID) -->
                @let grid = seg.grid;
                <!-- Biên bản bàn giao hồ sơ (MD): khung THÀNH PHẦN THAM DỰ trên 3 bảng đại diện, khung CHỨNG TỪ KÈM THEO * -->
                @if (handoverFrameTitle(grid.gridKey); as frame) {
                  <h3 class="text-sm font-bold uppercase text-[#CB2127] mt-2">
                    {{ frame.title }}@if (frame.required) {<span class="text-red-500"> *</span>}
                  </h3>
                }
                @if (isGridVisible(grid.gridKey)) {
                <div class="bg-white border rounded-xl overflow-hidden shadow-2xs"
                  [class.border-gray-200]="!gridValidationError(grid)"
                  [class.border-red-500]="!!gridValidationError(grid)"
                  [attr.data-grid-key]="grid.gridKey">
                  @if (vtUi()) {
                  <!-- md 08: tiêu đề khối in hoa, không đếm dòng; nút "+" nằm cuối bảng -->
                  @if (gridTitleShown(seg.blockGridKeys)) {
                  <div class="px-5 py-3 border-b border-gray-200">
                    <h3 class="text-sm font-bold text-[#CB2127] uppercase m-0">{{ gridTitle(grid) }}</h3>
                  </div>
                  }
                  } @else {
                  <!-- TIÊU ĐỀ LƯỚI VÀ TOOLBAR -->
                  <div class="bg-gray-50/80 px-5 py-3 border-b border-gray-200 flex items-center justify-between">
                    <div class="flex items-center gap-2">
                      <!-- Khối 1 lưới hoặc khối ≥2 lưới: hiện tên lưới; lưới duy nhất trong khối trộn thì tiêu đề khối là đủ -->
                      @if (gridTitleShown(seg.blockGridKeys)) {
                      <i class="pi pi-table text-[#CB2127]"></i>
                      <h3 class="text-sm font-bold text-[#CB2127]">{{ gridTitle(grid) }}</h3>
                      }
                      <cmm-tag
                        severity="secondary"
                        [rounded]="true"
                        [dot]="false"
                        [value]="(gridRows()[grid.gridKey] || []).length + ' dòng'"
                      />
                    </div>

                    <div class="flex items-center gap-2">
                      @if (grid.allowImportXls === 1 && grid.allowAddRow !== 0 && !formLocked() && !isStockGrid(grid) && !gridRowsLocked(grid) && !isFixedRowGrid(grid)) {
                        <cmm-button
                          type="button"
                          label="Nhập Excel"
                          icon="pi pi-file-excel"
                          severity="secondary"
                          [outlined]="true"
                          size="small"
                          [loading]="importingGridKey() === grid.gridKey"
                          [disabled]="importingGridKey() !== null"
                          (onClick)="onGridImportClick(grid.gridKey)"
                        />
                      }
                      @if (grid.allowAddRow !== 0 && !formLocked() && !isStockGrid(grid) && qualityCanAddGrid(grid.gridKey) && !gridRowsLocked(grid) && !gridRowsFull(grid)) {
                        <cmm-button
                          type="button"
                          label="Thêm dòng"
                          icon="pi pi-plus"
                          size="small"
                          (onClick)="addGridRow(grid.gridKey)"
                        />
                      }
                    </div>
                  </div>
                  }
                  @if (gridValidationError(grid); as error) {
                    <p class="px-5 py-2 text-sm text-red-600" role="alert">⚠ {{ error }}</p>
                  }

                  @if (isStockGrid(grid)) {
                    <!-- LƯỚI CHỌN TỪ TỒN KHO (Xuất hàng theo serial): bộ chọn serial thay cho bảng nhập tay -->
                    <dtnn-serial-picker
                      [title]="serialTitle(grid)"
                      [serials]="serialItems()[grid.gridKey] || []"
                      [required]="serialContext().required"
                      [status]="serialStatus(grid)"
                      [selected]="serialSelected(grid)"
                      (selectedChange)="onSerialSelected(grid, $event)"
                      [importRows]="serialImportRows()[grid.gridKey] || []"
                      [importError]="serialImportError()[grid.gridKey] || null"
                      [importing]="serialImporting() === grid.gridKey"
                      (importFile)="onSerialImportFile(grid, $event)"
                      (importCleared)="onSerialImportCleared(grid)"
                      (templateDownload)="onSerialTemplate()"
                      (save)="onSaveDraft()"
                      (edit)="onEnterEdit()"
                      (cancelEdit)="onCancelEdit()"
                    />
                  } @else {
                  <!-- BẢNG DỮ LIỆU CÁC CỘT (COLS), DÙNG CORE cdtnn-table -->
                  @for (group of displayGridGroups(grid); track group.title) {
                  @if (group.title) {
                    <div class="bg-gray-100 px-4 py-2 text-sm font-semibold text-gray-800">{{ group.title }}</div>
                  }
                  <cdtnn-table
                    [columns]="gridColumns(grid)"
                    [dataSources]="group.rows"
                    [currentPage]="0"
                    [itemPerPage]="gridPageSize(grid.gridKey)"
                    [props]="{
                      isShowOrder: !vtUi(),
                      paginator: false,
                      emptyMessage: gridEmptyMessage(grid.gridKey)
                    }"
                  />
                  }
                  @if (vtUi() && grid.allowAddRow !== 0 && !formLocked() && !gridRowsLocked(grid) && !gridRowsFull(grid)) {
                    <!-- md 08: dòng gợi ý cuối bảng + nút "+" thêm dòng trống -->
                    <div class="flex items-center gap-3 px-4 py-2 border-t border-gray-100">
                      <cmm-button
                        type="button"
                        icon="pi pi-plus"
                        [rounded]="true"
                        [outlined]="true"
                        size="small"
                        ariaLabel="Thêm dòng"
                        (onClick)="addGridRow(grid.gridKey)"
                      />
                      @if ((gridRows()[grid.gridKey] || []).length) {
                        <span class="text-sm text-gray-500 italic">{{ vtGridHintAdd }}</span>
                      }
                    </div>
                  }
                  @if (grid.hasTotalRow === 1 && (gridRows()[grid.gridKey] || []).length > 0) {
                    <div class="flex items-center bg-gray-50 border-t border-gray-200 text-gray-700 font-bold text-xs px-3 py-2 gap-2">
                      <div class="w-12 text-center shrink-0">Tổng</div>
                      @for (col of totalRowCols(grid); track col.fieldKey) {
                        <div class="flex-1 px-1" [class.text-right]="isNumberCol(col)">
                          @if (isNumberCol(col) && shouldShowGridTotal(grid.gridKey, col.fieldKey)) {
                            {{ formatNumber(calculateGridTotal(grid.gridKey, col.fieldKey), 2) }}
                          }
                        </div>
                      }
                      @if (canDeleteGridRows(grid)) {
                        <div class="w-16 shrink-0"></div>
                      }
                    </div>
                  }
                  }
                </div>
                }
              }
              }

              <!-- FOOTER FORM VÀ CÁC NÚT ĐIỀU KHIỂN (md 08 không có — trạng thái đã ở nhãn cạnh tiêu đề) -->
              @if (!vtUi()) {
              <div class="flex justify-between items-center pt-6 border-t border-gray-100">
                <!-- Không hiện chú thích kỹ thuật (DocType Engine, id bản ghi); trạng thái duyệt nằm cạnh tiêu đề -->
                <div class="text-xs text-gray-400">
                  @if (executionStatusLabel()) {
                    <span class="font-semibold text-gray-700">Trạng thái thực hiện: {{ executionStatusLabel() }}</span>
                  }
                </div>
              </div>
              }
            </div>

            <!-- NẾU BIỂU MẪU CHƯA CÓ TRƯỜNG THUỘC TÍNH NÀO DƯỚI DB -->
            <div *ngIf="dynamicFormConfig().length === 0 && dynamicGrids().length === 0" class="p-8 text-center text-gray-500 flex flex-col items-center gap-3">
              <div class="w-12 h-12 rounded-full bg-amber-50 text-amber-500 flex items-center justify-center text-xl">
                <i class="pi pi-exclamation-circle"></i>
              </div>
              <p class="text-sm font-semibold text-gray-700">
                Biểu mẫu "{{ selectedDoc.name }}" ({{ selectedDoc.code }}) chưa có trường thuộc tính hoặc lưới chi tiết nào được cấu hình dưới CSDL.
              </p>
              <p class="text-xs text-gray-400 max-w-md">
                Bạn có thể cấu hình thêm các trường thuộc tính tại menu "Danh sách chứng từ" cho biểu mẫu này.
              </p>
            </div>

          </div>

          <!-- NẾU CHƯA CHỌN BIỂU MẪU NÀO -->
          <div *ngIf="!loadingForm && !selectedDoc && !loadingTree" class="bg-white border border-gray-200 p-12 text-center text-gray-400 text-sm">
            <i class="pi pi-file-edit text-3xl mb-3 text-gray-300"></i>
            <p>Vui lòng chọn một biểu mẫu ở danh sách bên trái để mở form nhập liệu.</p>
          </div>

        </div>

      </div>

      <!-- Ô chọn tệp dùng chung cho nút "Nhập Excel" của mọi lưới (mở bằng onGridImportClick) -->
      <input #gridImportInput type="file" class="hidden" accept=".xlsx,.xls" (change)="onGridImportFile($event)" />
      <!-- Ô chọn tệp của cột Đính kèm theo khuôn md 08 (mở bằng pickVtFile) -->
      <input #vtFileInput type="file" class="hidden" [accept]="vtFileAccept" (change)="onVtFileChosen($event)" />

      <!--
        2 template dùng chung cho MỌI lưới chi tiết (DOC_TYPE_GRID), đặt ở NGOÀI mọi *ngIf/@if
        của component — để @ViewChild({static: true}) lấy được TemplateRef NGAY từ lần dựng view
        đầu tiên. Đặt bên trong *ngIf sẽ khiến gridColumns() chạy lần đầu với gridCellTemplate =
        undefined (ViewChild động chỉ có sau ngAfterViewInit), cdtnn-table rơi về hiển thị giá trị
        thô thay vì render control (ô trống, không nhập được).
      -->
      <ng-template #gridCellTemplate let-value let-rowData="rowData" let-col="col">
        @if (isQualityLab() && rowData['CRITERIA_RESULT'] === '1' && (col.field === 'QUALITY_CRITERIA_ID' || col.field === 'CRITERIA_NAME')) {
          <span class="text-red-600" title="Giá trị không đạt yêu cầu quy định.">❗</span>
        }
        <!-- Form khoá, hoặc cột có READONLY_WHEN đang đúng cho dòng này ⇒ hiện chỉ đọc (giá trị vẫn lưu) -->
        @if (formLocked() || isGridCellReadonly(col, rowData)) {
          @if (col.widget === 'FILE' && vtUi()) {
            <!-- md 08: chế độ Xem — tên tệp là liên kết mở popup Xem mẫu phiếu -->
            @if (value) {
              <a href="#" class="text-sm text-[#1D4ED8] underline truncate" [title]="value" (click)="$event.preventDefault(); viewVtFile(rowData, col.field)">{{ value }}</a>
            } @else {
              <span class="text-gray-400 text-sm">—</span>
            }
          } @else if (vtUi() && col.widget === 'TOGGLE') {
            <!-- md 08 / prototype: Đánh giá ở chế độ Xem vẫn là cặp nút, khoá, tô nút đang chọn -->
            <div class="vt-toggle is-readonly" role="group" [attr.aria-label]="gridColLabel(col)">
              @for (opt of getColOptions(col, col.gridKey, rowData); track opt.value; let i = $index) {
                <button type="button" disabled [class.is-active]="isToggleOn(value, opt.value)" [attr.data-val]="i === 0 ? 'Dat' : 'KhongDat'">
                  {{ opt.label }}
                </button>
              }
            </div>
          } @else if (vtUi() && (col.widget === 'INPUT' || col.widget === 'TEXTAREA' || !col.widget)) {
            <!-- md 08 / prototype: ô chữ chỉ đọc vẫn là ô nhập bị khoá -->
            <input cmmInputText type="text" disabled [fluid]="true" [value]="value ?? ''" [placeholder]="col.placeholder || ''" />
          } @else if (col.widget === 'FILE') {
            @if (value) {
              <span class="flex items-center gap-1 text-sm">
                <span class="truncate text-gray-700" [title]="value"><i class="pi pi-paperclip text-xs"></i> {{ value }}</span>
                @if (gridFilePath(rowData, col.field)) {
                  <cmm-button type="button" size="small" [text]="true" icon="pi pi-eye" ariaLabel="Xem tệp"
                    (onClick)="onViewGridFile(rowData, col.field)" />
                }
              </span>
            } @else {
              <span class="text-gray-400 text-sm">—</span>
            }
          } @else if (col.widget === 'TOGGLE' || isQualitySensoryCell(col, rowData)) {
            <!-- Nút gạt (vd Đạt / Không đạt): chế độ Xem hiện nhãn, màu theo vị trí lựa chọn như lúc sửa -->
            @let toggleLabel = getColDisplay(col, col.gridKey, rowData);
            <span class="text-sm font-semibold" [class]="toggleTextClass(col, rowData)">{{ toggleLabel || '—' }}</span>
          } @else if (col.widget === 'SELECT' || col.widget === 'RADIO' || col.widget === 'MULTISELECT' || col.widget === 'LABEL' || col.widget === 'TREESELECT' || col.widget === 'MULTITREESELECT') {
            <!-- Màu chữ theo cột TONE của SQL nguồn (vd Kết luận: Đạt xanh / Không đạt đỏ); không khai ⇒ xám đậm như cũ -->
            <span class="text-sm block" [class]="cellToneClass(col, rowData) || 'text-gray-800'" [class.text-right]="isNumberCol(col)">
              {{ getColDisplay(col, col.gridKey, rowData) || '—' }}
            </span>
          } @else if (col.widget === 'CHECKBOX') {
            <cmm-checkbox [binary]="true" [value]="isCellChecked(value)" [disabled]="true" />
          } @else if (col.widget === 'DATE') {
            <span class="text-sm text-gray-800">{{ (toDate(value) | date: 'dd/MM/yyyy') || '—' }}</span>
          } @else if (isNumberCol(col)) {
            <!-- Số: cùng font với các ô khác (không dùng font-mono); tabular-nums giữ chữ số thẳng hàng giữa các dòng -->
            <span class="text-sm text-gray-800 block text-right tabular-nums">
              {{ formatColNumber(col, value) || '—' }}
            </span>
          } @else {
            <span class="text-sm text-gray-800">
              {{ value || '—' }}
            </span>
          }
        } @else {
          @if (isSingleOptionCell(col, rowData)) {
            <!-- Ô chọn bắt buộc chỉ còn 1 lựa chọn đã chọn sẵn (vd hợp đồng chỉ có 1 tên hàng) ⇒ khoá như cột tự động -->
            <span class="text-sm text-gray-800">{{ getColDisplay(col, col.gridKey, rowData) || '—' }}</span>
          } @else if (vtUi() && col.widget === 'TOGGLE') {
            <!-- md 08 / prototype: cặp nút Đạt | Không đạt; bấm lại nút đang chọn ⇒ bỏ chọn -->
            <div class="vt-toggle" role="group" [attr.aria-label]="gridColLabel(col)">
              @for (opt of getColOptions(col, col.gridKey, rowData); track opt.value; let i = $index) {
                <button
                  type="button"
                  [class.is-active]="isToggleOn(value, opt.value)"
                  [attr.data-val]="i === 0 ? 'Dat' : 'KhongDat'"
                  [attr.aria-pressed]="isToggleOn(value, opt.value)"
                  (click)="onToggleCell(col.gridKey, rowData, col.field, opt.value)"
                >
                  {{ opt.label }}
                </button>
              }
            </div>
          } @else if (col.widget === 'TOGGLE' || isQualitySensoryCell(col, rowData)) {
            <!-- Nút gạt 2 giá trị: bấm nút đang chọn ⇒ bỏ chọn; mặc định chưa chọn -->
            <div class="flex gap-1.5" role="group" [attr.aria-label]="gridColLabel(col)">
              @for (opt of getColOptions(col, col.gridKey, rowData); track opt.value; let i = $index) {
                <button
                  type="button"
                  [class]="toggleButtonClass(i, isToggleOn(value, opt.value))"
                  [attr.aria-pressed]="isToggleOn(value, opt.value)"
                  (click)="onToggleCell(col.gridKey, rowData, col.field, opt.value)"
                >
                  {{ opt.label }}
                </button>
              }
            </div>
          } @else if (col.widget === 'SELECT' || col.widget === 'RADIO') {
            <cmm-select
              [value]="cellSelectValue(value)"
              (valueChange)="onCellChange(col.gridKey, rowData, col.field, $event ?? '')"
              [props]="gridSelectProps(getColOptions(col, col.gridKey, rowData))"
            />
          } @else if (col.widget === 'MULTISELECT') {
            <cmm-multiselect
              [value]="cellMultiValue(value)"
              (valueChange)="onCellChange(col.gridKey, rowData, col.field, cellMultiToString($event))"
              [props]="gridMultiselectProps(getColOptions(col, col.gridKey, rowData))"
            />
          } @else if (col.widget === 'TREESELECT' || col.widget === 'MULTITREESELECT') {
            <cmm-treeselect
              [options]="toTreeNodes(getColOptions(col, col.gridKey, rowData))"
              [value]="getGridTreeValue(col, value, col.gridKey, rowData)"
              [selectionMode]="col.widget === 'MULTITREESELECT' ? 'checkbox' : 'single'"
              [display]="col.widget === 'MULTITREESELECT' ? 'chip' : 'comma'"
              [filter]="true"
              filterMode="lenient"
              [showClear]="!col.isRequired"
              [fluid]="true"
              appendTo="body"
              scrollHeight="280px"
              [placeholder]="gridColLabel(col) || 'Chọn...'"
              (valueChange)="onGridTreeChange(col.gridKey, rowData, col.field, $event, col.widget)"
            />
          } @else if (col.widget === 'FILE' && vtUi()) {
            <!-- md 08: ô chỉ đọc "Chưa chọn file" + nút kẹp giấy chọn tệp; có tệp thì thêm nút Xem -->
            <div class="flex items-center gap-1 min-w-[220px]">
              <input
                cmmInputText
                type="text"
                readonly
                class="cursor-pointer"
                [fluid]="true"
                placeholder="Chưa chọn file"
                [value]="value ?? ''"
                (click)="pickVtFile(col.gridKey, rowData, col.field)"
              />
              <cmm-button
                type="button"
                icon="pi pi-paperclip"
                [text]="true"
                size="small"
                ariaLabel="Đính kèm file"
                [loading]="isUploading(col.gridKey, rowData, col.field)"
                (onClick)="pickVtFile(col.gridKey, rowData, col.field)"
              />
              @if (value) {
                <cmm-button type="button" icon="pi pi-eye" [text]="true" size="small" ariaLabel="Xem" (onClick)="viewVtFile(rowData, col.field)" />
              }
            </div>
          } @else if (col.widget === 'FILE') {
            <!-- Cột tải tệp (core cdtnn-file-upload, chỉ làm vùng chọn 1 tệp): tải xong ghi tên tệp
                 vào cột này, đường dẫn/dung lượng vào 2 cột anh em -->
            <div class="flex flex-col gap-1 min-w-[220px]">
              @if (value) {
                <span class="flex items-center gap-1 min-w-0">
                  <span class="truncate text-gray-700" [title]="value">
                    <i class="pi pi-paperclip text-xs"></i> {{ value }}
                  </span>
                  <!-- Xem tệp đã đính kèm (MD) — cần đường dẫn đối tượng ở cột <tiền tố>_PATH -->
                  @if (gridFilePath(rowData, col.field)) {
                    <cmm-button type="button" size="small" [text]="true" icon="pi pi-eye" ariaLabel="Xem tệp"
                      (onClick)="onViewGridFile(rowData, col.field)"></cmm-button>
                  }
                </span>
              }
              <cdtnn-file-upload
                [accept]="gridFileAccept"
                [maxFiles]="1"
                [showList]="false"
                [disabled]="isUploading(col.gridKey, rowData, col.field)"
                (filesAdded)="onGridFileSelected(col.gridKey, rowData, col.field, $event)"
              ></cdtnn-file-upload>
            </div>
          } @else if (col.widget === 'LABEL') {
            <!-- Cột tự động (khoá): hiện NHÃN khi cột có danh sách chọn (vd ĐVT lưu mã, hiện tên) -->
            <input
              cmmInputText
              type="text"
              readonly
              [fluid]="true"
              [class]="cellToneClass(col, rowData)"
              [class.text-right]="isNumberCol(col)"
              [value]="getColDisplay(col, col.gridKey, rowData)"
            />
          } @else if (col.widget === 'CHECKBOX') {
            <!-- Ô tick (vd Người ký): lưu '1' / '0'; luật SUM(GRID.FIELD) <= 1 ⇒ chỉ một dòng được tick -->
            <cmm-checkbox
              [binary]="true"
              [value]="isCellChecked(value)"
              [disabled]="isCheckCellDisabled(col, rowData)"
              (valueChange)="onCheckCellChange(col.gridKey, rowData, col.field, $event)"
            />
          } @else if (isFormulaCol(col)) {
            <!-- Cột công thức theo dòng (DEFAULT_EXPR vd COST_QTY * COST_PRICE): chỉ hiển thị, BE tính lại khi lưu -->
            <span class="text-sm text-gray-800 block text-right tabular-nums">
              {{ formatNumber(toNumber(value), 4) || '—' }}
            </span>
          } @else if (isNumberCol(col)) {
            <cmm-inputnumber
              [value]="toNumber(value)"
              (valueChange)="onCellChange(col.gridKey, rowData, col.field, $event ?? '')"
              [fluid]="true"
              [useGrouping]="!isYearCol(col)"
              locale="vi-VN"
              [maxFractionDigits]="isYearCol(col) ? 0 : 4"
              [placeholder]="col.placeholder || ''"
            />
          } @else if (col.widget === 'DATE') {
            <cmm-datepicker
              [ngModel]="toDate(value)"
              (ngModelChange)="onCellChange(col.gridKey, rowData, col.field, fromDate($event))"
              [props]="gridDateProps"
            />
          } @else {
            <input
              cmmInputText
              [fluid]="true"
              [placeholder]="col.placeholder || ''"
              [attr.maxlength]="gridCellMaxLength(col)"
              [value]="value ?? ''"
              (input)="onCellChange(col.gridKey, rowData, col.field, $any($event.target).value)"
            />
          }
        }
      </ng-template>

      <!-- Ô "Thao tác" (xoá dòng) dùng chung cho mọi lưới -->
      <ng-template #gridDeleteTemplate let-rowData="rowData" let-col="col">
        @if (canDeleteGridRow(col.gridKey, rowData)) {
          <cmm-button
            type="button"
            icon="pi pi-trash"
            [text]="true"
            severity="danger"
            size="small"
            ariaLabel="Xóa dòng này"
            (onClick)="deleteGridRow(col.gridKey, rowData)"
          />
        }
      </ng-template>

      <!-- Ô "STT" tự đếm cho lưới khuôn md 08 (cột xóa đứng trước STT nên tắt isShowOrder của bảng) -->
      <ng-template #gridSttTemplate let-rowData="rowData" let-col="col">
        <span class="text-sm text-gray-800">{{ gridRowNo(col.gridKey, rowData) }}</span>
      </ng-template>

      <!-- md 08: ô Số hợp đồng / Số quyết định / Số lệnh nhập kho là ô gõ/tìm (kính lúp), gợi ý tối đa 8, mỗi gợi ý 2 dòng (Số · Ngày lập — Trích yếu).
           Giá trị chỉ ghi vào control khi chọn gợi ý / rời ô / xoá — gõ dở không nạp lại bảng và thẻ hợp đồng theo từng phím. -->
      <ng-template #contractSearchTemplate let-fieldItem let-control="control">
        @if (formLocked() || fieldItem.disabled || control?.disabled) {
          <div class="relative w-full">
            <input
              cmmInputText
              type="text"
              disabled
              class="pr-10"
              [fluid]="true"
              [value]="control?.value ?? ''"
              [attr.aria-label]="fieldItem.label"
            />
            <i class="pi pi-search absolute right-3 top-1/2 -translate-y-1/2 text-gray-400"></i>
          </div>
        } @else {
          <div class="w-full" [class.ng-invalid]="control?.invalid && control?.touched" [class.ng-touched]="control?.touched">
            <cmm-auto-complete
              [ngModel]="control?.value ?? ''"
              [suggestions]="vtContractSuggestions()"
              optionLabel="value"
              [dropdown]="true"
              dropdownIcon="pi pi-search"
              [completeOnFocus]="true"
              [showClear]="true"
              [maxlength]="50"
              [fluid]="true"
              [placeholder]="fieldItem.placeholder || ''"
              (onComplete)="searchVtContracts(fieldItem, $event.query)"
              (onSelect)="commitVtContract(control, $event.value?.value)"
              (onBlur)="onVtContractBlur(fieldItem, control, $event)"
              (onClear)="commitVtContract(control, '')"
            >
              <ng-template #item let-option>
                <div class="flex flex-col leading-snug">
                  <span class="font-medium">{{ option.value }}</span>
                  @if (vtContractDetail(option)) {
                    <span class="text-xs text-gray-500">{{ vtContractDetail(option) }}</span>
                  }
                </div>
              </ng-template>
            </cmm-auto-complete>
          </div>
          @if (control?.touched && control?.errors?.['docRule']?.message) {
            <small class="text-sm text-red-600">⚠ {{ control.errors['docRule'].message }}</small>
          }
        }
      </ng-template>

      <!-- THẺ THÔNG TIN PREVIEW DƯỚI Ô CHỌN (WIDGET = 'PREVIEW') -->
      <ng-template #previewCardTemplate let-item let-control="control">
        @let parentKey = item.props?.parentKey;
        @let parentVal = getRawFieldValue(parentKey);
        @if (!isFieldEmpty(parentVal) && isParentFieldVisible(parentKey)) {
          <div class="bg-[#F8F9FA] border border-[#E9ECEF] rounded-xl p-4 w-full flex flex-col gap-2.5 transition-all duration-150">
            <!-- Dòng đầu tiên: Tên ô cha + Giá trị của ô cha -->
            <div class="flex items-start text-sm leading-relaxed">
              <div class="text-[#6C757D] font-medium w-36 sm:w-44 shrink-0">
                {{ item.props?.parentLabel }}
              </div>
              <div class="text-[#212529] font-medium flex-1 break-words">
                {{ getParentDisplayLabel(parentKey, parentVal) }}
              </div>
            </div>

            <!-- Các dòng tiếp theo: Các trường PREVIEW con gom lại -->
            @for (pf of (item.props?.previewFields || []); track pf.fieldKey) {
              <div class="flex items-start text-sm leading-relaxed">
                <div class="text-[#6C757D] font-medium w-36 sm:w-44 shrink-0">
                  {{ pf.label || pf.fieldKey }}
                </div>
                <div class="text-[#212529] font-normal flex-1 break-words">
                  {{ getPreviewFieldDisplay(pf) }}
                </div>
              </div>
            }
          </div>
        }
      </ng-template>

      <!-- VÙNG SOẠN THẢO (WIDGET = 'RICHTEXT', khoá STORAGE=CONTENT → DOC_CONTENT). Giá trị là HTML. -->
      <ng-template #richTextTemplate let-item let-control="control">
        <div class="w-full">
          @if (formLocked() || item.disabled || item.readonly || control?.disabled) {
            <div class="richtext-view text-sm text-gray-800" [innerHTML]="control?.value || '—'"></div>
          } @else {
            <cmm-editor
              styleClass="richtext-editor"
              [value]="control?.value ?? ''"
              [placeholder]="item.placeholder || ''"
              [formats]="richTextFormats"
              [style]="{ height: '320px' }"
              (valueChange)="onRichTextChange(control, $event)"
            />
          }
        </div>
      </ng-template>

      <!-- Gợi ý hợp đồng có ngày / nhà cung cấp; giá trị đã chọn vẫn chỉ hiện số hợp đồng. -->
      <ng-template #describedSelectTemplate let-fieldItem let-control="control">
        @if (formLocked() || fieldItem.disabled || fieldItem.readonly || control?.disabled) {
          <span class="text-sm text-gray-800">{{ selectedHeaderLabel(fieldItem, control?.value) || '—' }}</span>
        } @else {
          <cmm-select [props]="fieldItem.props" [ngModel]="control?.value" [ngModelOptions]="{standalone: true}"
            (ngModelChange)="onHeaderSelectChange(control, $event)">
            <ng-template #item let-option>
              <div class="py-1 whitespace-normal">
                <div>{{ option.label }}</div>
                @if (option.description) { <div class="text-xs text-gray-500">{{ option.description }}</div> }
              </div>
            </ng-template>
          </cmm-select>
          @if (headerControlError(fieldItem, control); as error) {
            <p class="mt-1 text-sm text-red-600" role="alert">⚠ {{ error }}</p>
          }
        }
      </ng-template>

      <!-- TRƯỜNG DẠNG CÂY (WIDGET = 'TREESELECT' | 'MULTITREESELECT') -->
      <!-- Ô tự điền bắt buộc của PKTCL (md 02 — Validate): ô khoá như cũ + dòng lỗi dưới ô (thư viện không báo lỗi ô disabled) -->
      <ng-template #lockedFieldTemplate let-fieldItem let-control="control">
        <input cmmInputText type="text" disabled [fluid]="true" [id]="fieldItem.key"
          [class.workspace-field-invalid]="!!headerControlError(fieldItem, control)"
          [value]="headerDisplayText(fieldItem, control?.value)" [placeholder]="fieldItem.placeholder || ''" />
        @if (headerControlError(fieldItem, control); as error) {
          <p class="mt-1 text-sm text-red-600" role="alert">⚠ {{ error }}</p>
        }
      </ng-template>

      <!-- Ô số đại lượng đầu form (khối lượng, tiền…): dấu . ngăn nghìn khi nhập lẫn khi khoá; control vẫn giữ chuỗi số thô -->
      <ng-template #numberFieldTemplate let-fieldItem let-control="control">
        @if (formLocked() || fieldItem.disabled || fieldItem.readonly || control?.disabled) {
          <input cmmInputText type="text" disabled [fluid]="true" [id]="fieldItem.key"
            [value]="headerDisplayText(fieldItem, control?.value)" [placeholder]="fieldItem.placeholder || ''" />
        } @else {
          <cmm-inputnumber
            [class.workspace-field-invalid]="!!headerControlError(fieldItem, control)"
            [inputId]="fieldItem.key"
            [value]="toNumber(control?.value)"
            (valueChange)="onHeaderNumberChange(control, $event)"
            [fluid]="true"
            locale="vi-VN"
            [maxFractionDigits]="fieldItem.props?.maxFractionDigits ?? 4"
            [min]="fieldItem.props?.min"
            [placeholder]="fieldItem.placeholder || ''"
          />
          @if (headerControlError(fieldItem, control); as error) {
            <p class="mt-1 text-sm text-red-600" role="alert">⚠ {{ error }}</p>
          }
        }
      </ng-template>

      <ng-template #treeSelectTemplate let-item let-control="control">
        <div class="w-full">
          @let isMulti = item.props?.selectionMode === 'checkbox';
          @let isView = formLocked() || item.disabled || item.readonly;
          @if (isView && vtUi()) {
            <!-- md 08: màn Xem "mọi ô khóa" — giữ khung ô (khóa, nền trắng như prototype) như các ô khác, không in chữ trơn -->
            <input cmmInputText type="text" readonly [fluid]="true" [value]="getTreeSelectDisplay(item, control?.value) || ''"
              [attr.aria-label]="item.label" />
          } @else if (isView) {
            <span class="text-sm text-gray-800">
              {{ getTreeSelectDisplay(item, control?.value) || '—' }}
            </span>
          } @else if (isLocationTree(item) && !isMulti) {
            <!--
              Ô chọn vị trí kho (Điểm kho / Nhà kho / Ngăn / Lô): cây có icon theo cấp, ô tìm "Tìm điểm kho, nhà kho, ngăn/lô"
              và nút Bỏ chọn. Tách thành bản riêng (không đặt ng-template trong @if) vì content query của cmm-treeselect không
              thấy template nằm trong embedded view. Nút Bỏ chọn ở HEADER panel (không phải footer): cmm-treeselect chuyển
              footer qua pTemplate nên PrimeNG 21 không vẽ footer — cùng cách làm ở stock-inventory-list.component.html.
            -->
            <cmm-treeselect
              [class.workspace-field-invalid]="!!headerControlError(item, control)"
              [inputId]="item.key"
              [options]="getTreeOptions(item)"
              [value]="getTreeSelectModel(item, control?.value)"
              selectionMode="single"
              display="comma"
              [filter]="true"
              filterMode="lenient"
              [showClear]="!item.isRequired"
              [fluid]="true"
              appendTo="body"
              scrollHeight="360px"
              panelStyleClass="preservation-location-panel"
              [placeholder]="item.placeholder || (item.label ? 'Chọn ' + item.label : '')"
              [filterPlaceholder]="treeFilterPlaceholder(item)"
              emptyMessage="Không có dữ liệu"
              [propagateSelectionDown]="true"
              [propagateSelectionUp]="true"
              (valueChange)="onTreeSelectChange(item, control, $event)"
              (onClear)="onTreeSelectClear(item, control)"
            >
              <ng-template #header>
                <div class="flex justify-end px-2 py-1">
                  <cmm-button
                    type="button"
                    size="small"
                    severity="secondary"
                    [outlined]="true"
                    icon="pi pi-times"
                    [label]="clearSelectionLabel()"
                    (onClick)="onTreeSelectClear(item, control)"
                  ></cmm-button>
                </div>
              </ng-template>
              <!-- Ô hiển thị đường dẫn đã chọn (MD): Điểm kho › Nhà kho › Lô, không chỉ tên nút cuối -->
              <ng-template #value let-placeholder="placeholder">
                <span class="text-sm">{{ getLocationPath(item, control?.value) || placeholder }}</span>
              </ng-template>
            </cmm-treeselect>
          } @else if (isMulti && hasTreeSelectGroup(item)) {
            <!--
              Cây nhiều lựa chọn có nhóm (cột SELECT_GROUP của SQL nguồn, vd mỗi Điểm kho một nhóm): hiện
              "<tên nhóm> — <các mục đã chọn>" thay cho chip. Bản riêng vì ng-template #value phải là con trực tiếp của
              cmm-treeselect (content query không thấy template đặt trong @if).
            -->
            <cmm-treeselect
              [class.workspace-field-invalid]="!!headerControlError(item, control)"
              [inputId]="item.key"
              [options]="getTreeOptions(item)"
              [value]="getTreeSelectModel(item, control?.value)"
              [selectionMode]="item.props?.selectionMode || 'single'"
              display="comma"
              [filter]="true"
              filterMode="lenient"
              [showClear]="!item.isRequired"
              [fluid]="true"
              appendTo="body"
              scrollHeight="360px"
              [placeholder]="item.placeholder || (item.label ? 'Chọn ' + item.label : '')"
              emptyMessage="Không có dữ liệu"
              [propagateSelectionDown]="true"
              [propagateSelectionUp]="true"
              (valueChange)="onTreeSelectChange(item, control, $event)"
              (onClear)="onTreeSelectClear(item, control)"
            >
              <ng-template #value let-placeholder="placeholder">
                <span class="text-sm">{{ getTreeGroupDisplay(item, control?.value) || placeholder }}</span>
              </ng-template>
            </cmm-treeselect>
          } @else {
            <cmm-treeselect
              [class.workspace-field-invalid]="!!headerControlError(item, control)"
              [inputId]="item.key"
              [options]="getTreeOptions(item)"
              [value]="getTreeSelectModel(item, control?.value)"
              [selectionMode]="item.props?.selectionMode || 'single'"
              [display]="isMulti ? 'chip' : 'comma'"
              [filter]="true"
              filterMode="lenient"
              [showClear]="!item.isRequired"
              [fluid]="true"
              appendTo="body"
              scrollHeight="360px"
              [placeholder]="item.placeholder || (item.label ? 'Chọn ' + item.label : '')"
              emptyMessage="Không có dữ liệu"
              [propagateSelectionDown]="true"
              [propagateSelectionUp]="true"
              (valueChange)="onTreeSelectChange(item, control, $event)"
              (onClear)="onTreeSelectClear(item, control)"
            />
          }
          <!-- Câu lỗi dưới ô cho MỌI kiểu ô cây đang nhập (luật DOC_FIELD_RULE / vị trí kho QLCL); ô chỉ xem thì không -->
          @if (!isView && headerControlError(item, control); as error) {
            <p class="mt-1 text-sm text-red-600" role="alert">⚠ {{ error }}</p>
          }
        </div>
      </ng-template>
    </div>
  `,
  styles: [
    // Lưới 12 cột theo colCount của Section và colSpan của Field
    DOCUMENT_FORM_GRID_STYLES,
    `
      :host {
        display: block;
        height: 100%;
      }

      /* Khuôn md 08 (prototype QLCL Vật tư - thiết bị): nút toolbar và nhãn trạng thái không gãy chữ */
      .vt-proto-header ::ng-deep .p-button,
      .vt-proto-header ::ng-deep .p-button-label,
      .vt-proto-header .vt-badge {
        white-space: nowrap;
      }
      /* Cặp nút Đạt | Không đạt của prototype (.bbkt-toggle-result) */
      .vt-toggle {
        display: inline-flex;
        border: 1px solid #dcdee0;
        border-radius: 6px;
        overflow: hidden;
      }
      .vt-toggle button {
        appearance: none;
        border: none;
        background: #fff;
        padding: 6px 12px;
        font-size: 12px;
        font-weight: 500;
        color: #6f767e;
        cursor: pointer;
        white-space: nowrap;
      }
      .vt-toggle button + button {
        border-left: 1px solid #dcdee0;
      }
      .vt-toggle button.is-active[data-val='Dat'] {
        background: #eaf6e4;
        color: #389e0d;
        font-weight: 600;
      }
      .vt-toggle button.is-active[data-val='KhongDat'] {
        background: #fff1f0;
        color: #cf1322;
        font-weight: 600;
      }
      .vt-toggle.is-readonly button {
        cursor: default;
        opacity: 0.85;
      }
      /* Nhãn Dự thảo cạnh tiêu đề màu cam (core chỉ có 4 màu nên đè biến màu của kiểu "disabled"). */
      .workspace-badge--draft {
        --cdtnn-status-disabled-fg: var(--orange-500, #f97316);
        --cdtnn-status-disabled-bg: var(--orange-50, #fff7ed);
        --cdtnn-status-disabled-border: var(--orange-500, #f97316);
      }
      :host ::ng-deep .workspace-field-invalid .p-treeselect,
      :host ::ng-deep input.workspace-field-invalid {
        border-color: var(--red-500, #ef4444);
      }
      /* Dấu * của ô bắt buộc có điều kiện (APPLY_WHEN): class riêng vì cmmTypography gỡ class form-required của nó
         khi item.isRequired = false; giữ đúng kiểu dấu * của core (.cmm-typography-form-required::after). */
      :host ::ng-deep .workspace-required-label::after {
        content: '*';
        color: var(--p-red-500, #ef4444);
        margin-left: 4px;
        font-weight: 500;
      }

      /* Vùng soạn thảo (RICHTEXT) ở chế độ xem: HTML đã lọc phía backend, kẻ ô bảng như bản Word. */
      .richtext-view {
        max-height: 480px;
        overflow: auto;
        overflow-wrap: anywhere;
      }
      /* Lớp căn lề/thụt lề của Quill chỉ có CSS trong .ql-editor — chế độ xem không có editor nên tự khai. */
      .richtext-view ::ng-deep .ql-align-center {
        text-align: center;
      }
      .richtext-view ::ng-deep .ql-align-right {
        text-align: right;
      }
      .richtext-view ::ng-deep .ql-align-justify {
        text-align: justify;
      }
      .richtext-view ::ng-deep .ql-indent-1 {
        padding-left: 3em;
      }
      .richtext-view ::ng-deep .ql-indent-2 {
        padding-left: 6em;
      }
      .richtext-view ::ng-deep .ql-indent-3 {
        padding-left: 9em;
      }
      .richtext-view ::ng-deep .ql-indent-4 {
        padding-left: 12em;
      }
      /* Ẩn nút của định dạng không lưu được (xem richTextFormats). */
      ::ng-deep .richtext-editor .ql-image,
      ::ng-deep .richtext-editor .ql-color,
      ::ng-deep .richtext-editor .ql-background {
        display: none !important;
      }
      .richtext-view ::ng-deep table {
        border-collapse: collapse;
      }
      .richtext-view ::ng-deep td,
      .richtext-view ::ng-deep th {
        border: 1px solid var(--p-content-border-color, #d1d5db);
        padding: 4px 8px;
      }

      /* Bố cục: điều khiển căng đủ ô lưới. Nhãn, tiêu đề nhóm, bo góc giữ theo core — không đè ở đây. */
      :host ::ng-deep .cmm-dynamic-form input.p-inputtext,
      :host ::ng-deep .cmm-dynamic-form .p-select,
      :host ::ng-deep .cmm-dynamic-form .p-multiselect,
      :host ::ng-deep .cmm-dynamic-form cmm-multiselect,
      :host ::ng-deep .cmm-dynamic-form .p-datepicker,
      :host ::ng-deep .cmm-dynamic-form .cmm-select,
      :host ::ng-deep .cmm-dynamic-form .cmm-multiselect,
      :host ::ng-deep .cmm-dynamic-form .cmm-datepicker,
      :host ::ng-deep .cmm-dynamic-form textarea {
        width: 100% !important;
        box-sizing: border-box !important;
      }

      /* Ô tự động (LABEL): không mũi tên, nền như ô bị khoá — giống ô field-auto của prototype */
      :host ::ng-deep .cmm-dynamic-form .cdtnn-auto-field .p-select-dropdown,
      :host ::ng-deep .cmm-dynamic-form .cdtnn-auto-field .p-multiselect-dropdown,
      :host ::ng-deep .cmm-dynamic-form .cdtnn-auto-field .p-select-clear-icon {
        display: none !important;
      }
      :host ::ng-deep .cmm-dynamic-form .cdtnn-auto-field .p-select,
      :host ::ng-deep .cmm-dynamic-form .cdtnn-auto-field .p-multiselect {
        background: var(--p-form-field-disabled-background) !important;
        opacity: 1 !important;
      }

      /* Tiêu đề từng nhóm Section */
      :host ::ng-deep .cmm-dynamic-form h4 {
        font-size: 0.925rem !important;
        font-weight: 700 !important;
        color: #cb2127 !important;
        margin-top: 1.5rem !important;
        margin-bottom: 0.875rem !important;
        padding-bottom: 0.5rem !important;
        border-bottom: 1px solid #e2e8f0 !important;
        letter-spacing: -0.01em !important;
      }

      /* Wrapper từng ô form */
      :host ::ng-deep .cmm-dynamic-form .cmm-form-group {
        display: flex !important;
        flex-direction: column !important;
        width: 100% !important;
        min-width: 0 !important;
      }

      /* Nhãn cao theo chữ, cách ô 4px như dialog danh mục (ap-domain). Không ép min-height: giữ chỗ 2 dòng
         cho mọi nhãn làm hàng giãn 58px/hàng; đổi lại nhãn dài xuống 2 dòng thì ô đó thấp hơn ô bên cạnh ~15px. */
      :host ::ng-deep .cmm-dynamic-form .cmm-form-label,
      :host ::ng-deep .cmm-dynamic-form label.cmm-form-label {
        font-size: 0.75rem !important;
        font-weight: 600 !important;
        color: #334155 !important;
        display: flex !important;
        margin-bottom: 4px !important;
        line-height: 1.25 !important;
      }
      /* Ô chọn nhiều: thẻ bọc mặc định inline nên p-multiselect co theo nội dung, không giãn hết cột */
      :host ::ng-deep .cmm-dynamic-form cmm-multiselect {
        display: block !important;
      }

      /* Ô nhập textarea và các trường full width */
      :host ::ng-deep .cmm-dynamic-form textarea {
        min-height: 70px !important;
      }

      /* Tên cột bảng chi tiết cùng cỡ chữ với nhãn các trường đầu form (0.75rem) */
      :host ::ng-deep cdtnn-table .p-datatable-thead > tr > th,
      :host ::ng-deep cdtnn-table .p-datatable-thead > tr > th .p-datatable-column-title,
      :host ::ng-deep cdtnn-table .p-datatable-thead > tr > th span {
        font-size: 0.75rem !important;
        font-weight: 600 !important;
      }

      /* Ô chữ trong lưới (cột LABEL…) không rộng quá ô chứa: ô dữ liệu core có overflow:hidden nên input tràn bị cắt mất mép phải */
      :host ::ng-deep cdtnn-table td input.p-inputtext {
        width: 100% !important;
        min-width: 0 !important;
        max-width: 100% !important;
        box-sizing: border-box !important;
      }

      /* Icon X (xoá lựa chọn) ở dropdown / lịch / cây chọn: thu nhỏ cho cân với mũi tên */
      :host ::ng-deep .p-select-clear-icon,
      :host ::ng-deep .p-multiselect-clear-icon,
      :host ::ng-deep .p-treeselect-clear-icon,
      :host ::ng-deep .p-datepicker-clear-icon {
        width: 0.625rem !important;
        height: 0.625rem !important;
        font-size: 0.625rem !important;
        margin-top: -0.3125rem !important;
      }

      /* ===== CÂY TIẾN TRÌNH CHỨNG TỪ (CHUẨN 100% PROCESS-TREE) ===== */
      .wf-tree-container {
        position: relative;
        padding-bottom: 0.5rem;
      }

      .wf-tree-list {
        list-style: none;
        margin: 0;
        padding: 0;
        position: relative;
      }

      .wf-tree-item {
        position: relative;
        display: block;
        margin: 0;
        padding: 0;
      }

      /* Đường nối dọc màu đỏ kết nối liên tục giữa các vòng tròn số */
      .wf-tree-item:not(.is-last)::after {
        content: '';
        position: absolute;
        top: 31px;
        bottom: -7px;
        left: 17px;
        width: 2px;
        background: #cf1322;
        z-index: 0;
      }

      .wf-tree-row {
        position: relative;
        display: flex;
        align-items: flex-start;
        gap: 8px;
        padding: 6px 4px;
        border-radius: 4px;
        cursor: pointer;
        min-height: 32px;
        outline: none;
        transition: background 0.15s ease;

        &:hover {
          background: #fafafa;
        }
      }

      .wf-tree-item.is-selected > .wf-tree-row {
        background: #fff1f0;
      }

      .wf-tree-item.is-inactive > .wf-tree-row {
        cursor: default;

        &:hover {
          background: transparent;
        }
      }

      .wf-tree-rail {
        position: relative;
        flex-shrink: 0;
        width: 28px;
        display: flex;
        justify-content: center;
        align-items: flex-start;
        padding-top: 1px;
      }

      /* Vòng tròn số tiến trình */
      .wf-tree-circle {
        position: relative;
        z-index: 1;
        width: 24px;
        height: 24px;
        border-radius: 50%;
        border: 2px solid #c61f1b;
        background: #c61f1b;
        color: #fff;
        font-size: 11px;
        font-weight: 700;
        display: inline-flex;
        align-items: center;
        justify-content: center;
        flex-shrink: 0;
        box-sizing: border-box;
        user-select: none;
        transition: all 0.15s ease;
      }

      .wf-tree-circle--completed {
        background: #c61f1b;
        border-color: #c61f1b;
        color: #fff;
      }

      .wf-tree-circle--active {
        background: #fff;
        border-color: #c61f1b;
        color: #c61f1b;
      }

      .wf-tree-circle--inactive {
        background: #d9d9d9 !important;
        border-color: #d9d9d9 !important;
        color: #fff !important;
      }

      /* Nhãn và nội dung chữ */
      .wf-tree-body {
        flex: 1;
        min-width: 0;
        padding-top: 3px;
      }

      .wf-tree-label-line {
        display: flex;
        flex-wrap: wrap;
        align-items: center;
        gap: 6px;
        font-size: 13px;
        line-height: 1.4;
        color: #8c8c8c;
      }

      .wf-tree-item.is-selected:not(.is-inactive) > .wf-tree-row .wf-tree-label-line {
        color: #c61f1b;
        font-weight: 600;
      }

      .wf-tree-label-text {
        color: #262626;
        word-break: break-word;
      }

      .wf-tree-item.is-selected:not(.is-inactive) > .wf-tree-row .wf-tree-label-text {
        color: #c61f1b;
        font-weight: 600;
      }

      .wf-tree-item.is-inactive > .wf-tree-row .wf-tree-label-text {
        color: #8c8c8c;
      }

      .wf-tree-code {
        color: #c61f1b;
        font-weight: 600;
      }

    `,
  ],
})
export class DynamicDocumentWorkspaceComponent implements OnInit {
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly docTypeService = inject(DocTypeService);
  private readonly documentDynamicService = inject(DocumentDynamicService);
  private readonly apDomainService = inject(ApDomainService);
  private readonly cdr = inject(ChangeDetectorRef);
  private readonly configChange = inject(DocTypeConfigChangeService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly location = inject(Location);
  private readonly toastService = inject(ToastService);
  private readonly currentUser = inject(CurrentUserService);
  private readonly tokenService = inject(TokenService);
  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef);
  private readonly simSign = inject(SimSignLauncher);
  private readonly approvalFlow = inject(DocApprovalFlowService);
  private readonly translate = inject(TranslateService);
  private readonly dialogService = inject(CommonDialogService);
  private readonly signerPlanApi = inject(SignerPlanApiService);
  private readonly queryParams = toSignal(this.route.queryParamMap);
  /** Vừa tạo / nhân bản xong thì sửa tiếp được dù URL ban đầu là `?mode=view`. */
  private readonly forceEdit = signal(false);
  /** Mở bản ghi từ node cây tiến trình (chỉ thay URL, không điều hướng) ⇒ chế độ Xem dù query param cũ khác. */
  private readonly forceView = signal(false);

  /**
   * Quyết định gốc của cây tiến trình — đặt khi mở một Quyết định; giữ nguyên khi điều hướng trong cây
   * (mở chứng từ của nhánh, lập mới bằng "+"), bỏ khi điều hướng route sang bản ghi khác.
   */
  readonly treeDecisionId = signal<number | null>(null);
  /** Panel báo quy trình chưa dựng được cây (chưa map quy trình / chưa có BPMN / chưa khai nhánh theo lưới). */
  readonly treeUnsupported = signal(false);
  /**
   * Cột trái luôn có cây tiến trình (chưa mở Quyết định thì cây báo trống). Chiều xuất mà cây chưa dựng được
   * (quy trình xuất chưa cấu hình xong) thì giữ thêm danh sách biểu mẫu cũ để vẫn lập được chứng từ; chiều nhập không có.
   */
  readonly showFlatDocList = computed(() => this.currentDirection() === 'export' && this.treeUnsupported());
  @ViewChild(ProcessTreePanelComponent) treePanel?: ProcessTreePanelComponent;
  /** Node vừa bấm "+" trên cây — ghi vào URL lập mới (`treeNode`) để F5 mở lại đúng node. */
  private treeAddNodeId: string | null = null;
  /** Ô cây tiến trình điền sẵn và khoá khi lập mới (vd Loại kiểm tra của nhóm KTCL); bỏ khi mở bản ghi / form khác. */
  private treeLockedKeys: ReadonlySet<string> = new Set();
  /** F5 trên URL lập mới từ cây: node cần bấm "+" lại khi cây nạp xong; cây đã mở lại thì bỏ. */
  readonly treeRestoreNode = signal<string | null>(null);
  /** Số thứ tự lần gọi `/render` — chỉ áp response của lần mới nhất. */
  private formRenderSeq = 0;
  /** Nhân bản chỉ đọc bản gốc một lần; lần nạp lại cấu hình giữ dữ liệu người dùng đang sửa. */
  private cloneSourceLoaded = false;
  private cloneDraft = false;
  /** Ô chọn đầu form bắt buộc chỉ còn 1 lựa chọn (đã chọn sẵn) ⇒ khoá; danh sách đổi thành nhiều lựa chọn thì mở. */
  private readonly singleOptionLocked = new Set<string>();

  readonly approvalStatusCode = DOCUMENT_APPROVAL_STATUS;
  /** Trạng thái duyệt của bản ghi đang mở (từ `/render`); `null` = đang lập mới. */
  readonly approvalStatus = signal<string | null>(null);
  /** BE: người đang xem là người được giao bước đang chờ (task Flowable) ⇒ được Phê duyệt / Từ chối. */
  readonly canSign = signal(false);
  readonly approvalWarning = signal<string | null>(null);
  /** Hiện Phê duyệt · Từ chối: chứng từ đang chờ duyệt VÀ đúng người được giao — BE vẫn chặn nếu bấm sai người. */
  readonly canDecide = computed(
    () =>
      !this.readOnlyRecord() &&
      this.requireApproval() &&
      this.approvalStatus() === this.approvalStatusCode.pending &&
      this.canSign(),
  );
  /** Màu nhãn trạng thái cạnh tiêu đề: Dự thảo cam (đè biến màu), Chờ duyệt xanh, Đã duyệt xanh lá, Từ chối/Đã hủy đỏ. */
  readonly statusBadge = computed<'active' | 'disabled' | 'danger' | 'blue'>(() => {
    switch (this.approvalStatus()) {
      case this.approvalStatusCode.pending:
        return 'blue';
      case this.approvalStatusCode.approved:
        return 'active';
      case this.approvalStatusCode.draft:
        return 'disabled';
      default:
        return 'danger';
    }
  });
  readonly statusLabel = computed(
    () => DOCUMENT_APPROVAL_STATUS_OPTIONS.find((o) => o.value && o.value === this.approvalStatus())?.label ?? null,
  );
  /** Mở từ nút "Xem" của danh sách (`?mode=view`). */
  readonly viewMode = computed(
    () => !this.forceEdit() && (this.forceView() || this.queryParams()?.get('mode') === 'view'),
  );
  /** DOC_TYPE.REQUIRE_APPROVAL từ `/render`; false = không trình ký ⇒ ẩn Gửi duyệt / Phê duyệt / Từ chối / Hủy. */
  readonly requireApproval = signal(true);
  readonly readOnlyRecord = signal(false);
  readonly previewContentFields = signal<string[]>([]);
  /** `allowEditOnReject` từ `/render`; false = bản Từ chối chỉ xem (cùng luật BE `requireEditableIfRejected`). */
  readonly allowEditOnReject = signal(false);
  /** `allowCancelWhilePending` từ `/render`; false = chỉ Hủy bản Đã duyệt (nhóm Quản lý nhập kho). */
  readonly allowCancelWhilePending = signal(true);
  /**
   * Nhánh của chứng từ đã Kết thúc ⇒ ẩn Hủy văn bản (quy-uoc-ql-nk.md §4). `/render` không mang cờ này — đọc từ
   * `GET /business-minutes/{id}` ({@link loadCancelLock}); BE vẫn chặn (`businessMinutes.cancel.branchFinished`).
   */
  readonly cancelLocked = signal(false);
  /**
   * Loại chứng từ của bước BPMN không có chuỗi ký (bpm `noSignChain`, vd Nhập hàng vào kho) — mở từ cây thì coi như không
   * trình ký: không Gửi duyệt / Phê duyệt (md §4.3: node không vòng đời văn bản). DOC_TYPE NHVK cũng khai REQUIRE_APPROVAL=0.
   */
  private noSignChainDocTypes?: Set<string>;
  /** Ngữ cảnh (Hình thức|chiều) đã gửi ở lần `/render` form Thêm mới gần nhất; `null` = bản ghi đã lưu / chưa render. */
  private renderedLabelKey: string | null = null;
  /** Trạng thái thực hiện của Quyết định từ `/render`; `null` = lập mới hoặc loại chứng từ không theo dõi. */
  readonly executionStatus = signal<string | null>(null);
  readonly executionStatusLabel = computed(() => {
    const status = this.executionStatus();
    return status ? (DOCUMENT_EXECUTION_STATUS_LABELS[status] ?? status) : null;
  });
  /**
   * Sửa được: Dự thảo, hoặc Từ chối nếu loại chứng từ cho sửa (`allowEditOnReject`), và (nếu theo dõi) Trạng thái
   * thực hiện = Chưa thực hiện — cùng luật BE (`updateMinutes` + `DocExecutionStatusService.requireNotStarted`);
   * trạng thái duyệt rỗng coi như Dự thảo.
   */
  readonly canEditRecord = computed(() => {
    if (this.readOnlyRecord()) {
      return false;
    }
    const status = this.approvalStatus();
    const execution = this.executionStatus();
    if (execution && execution !== DOCUMENT_EXECUTION_STATUS.notStarted) {
      return false;
    }
    if (status === DOCUMENT_APPROVAL_STATUS.rejected) {
      return this.allowEditOnReject();
    }
    if (this.isImportDecision()) {
      return isImportDecisionApprovalOpen(status);
    }
    return !status || status === DOCUMENT_APPROVAL_STATUS.draft;
  });
  /** Quyết định chiều nhập (có Trạng thái thực hiện): Sửa/Xóa theo Trạng thái thực hiện — BE `requireApprovalStatusForChange`. */
  private readonly isImportDecision = computed(() => this.currentDirection() === 'import' && !!this.executionStatus());
  /** Chờ duyệt / Đã duyệt: nhóm nút xử lý (Hủy văn bản · Từ chối · Phê duyệt) đứng trước, Xem văn bản đứng cuối. */
  readonly previewLast = computed(() => {
    const status = this.approvalStatus();
    return (
      this.requireApproval() &&
      (status === DOCUMENT_APPROVAL_STATUS.pending || status === DOCUMENT_APPROVAL_STATUS.approved)
    );
  });
  /** Hủy văn bản: Đã duyệt, hoặc Chờ duyệt nếu loại chứng từ cho (cùng luật BE `cancel`); nhánh đã Kết thúc thì không. */
  readonly canCancelDocument = computed(() => {
    const status = this.approvalStatus();
    return (
      !this.readOnlyRecord() &&
      !this.cancelLocked() &&
      this.requireApproval() &&
      (status === DOCUMENT_APPROVAL_STATUS.approved ||
        (status === DOCUMENT_APPROVAL_STATUS.pending && this.allowCancelWhilePending()))
    );
  });
  /** Gửi duyệt được: bản Dự thảo đã lưu — cùng luật nút "Gửi duyệt" ở danh sách (trạng thái rỗng coi như Dự thảo). */
  readonly canSubmitRecord = computed(() => {
    const status = this.approvalStatus();
    return !this.readOnlyRecord() && (!status || status === DOCUMENT_APPROVAL_STATUS.draft);
  });
  /** Xoá được: chỉ Dự thảo, Quyết định chiều nhập theo luật riêng — cùng luật BE (`deleteMinutes`). */
  readonly canDeleteRecord = computed(() => {
    if (this.readOnlyRecord()) {
      return false;
    }
    const status = this.approvalStatus();
    if (this.isImportDecision()) {
      return isImportDecisionApprovalOpen(status);
    }
    return !status || status === DOCUMENT_APPROVAL_STATUS.draft;
  });
  /** Chỉ đọc: chế độ xem, hoặc bản ghi không còn sửa được. */
  readonly formLocked = computed(() => this.viewMode() || !this.canEditRecord());
  readonly saving = signal(false);

  /** Biểu mẫu đang dựng — nguồn DEPENDS_ON / VISIBLE_WHEN của các trường. */
  private renderedDoc: DocType | null = null;
  /** Theo dõi valueChanges của từng <cmm-dynamic-form>; config đổi là FormGroup dựng lại nên phải đăng ký lại. */
  private formSubs: Subscription[] = [];
  /** Giá trị mọi ô ở lần đổi gần nhất — để biết ô nào vừa đổi mà nạp lại ô con. */
  private lastFieldValues: FieldValues = {};
  /** DEFAULT_EXPR tổng hợp tự cập nhật cho tới khi người dùng tự sửa ô đích. */
  private readonly manualDefaultOverrides = new Set<string>();
  /** Dòng bảng Người ký (vd Đại diện Điểm kho) vừa được người dùng chọn Họ tên, đang đợi vai ký để tự tick — xem `isSignerGroupGrid`. */
  private readonly signerDefaultPending = new WeakSet<object>();
  /** Người dùng đã sửa lưới (thêm / xoá / sửa dòng, nhập Excel, chọn serial) từ lần nạp form gần nhất — để Hủy hỏi xác nhận. */
  private gridTouched = false;
  /** Số thứ tự lần xin danh sách của từng trường: ô cha đổi nhanh thì bỏ phản hồi cũ về muộn. */
  private readonly optionRequestSeq = new Map<string, number>();
  /** Lượt chạy quy trình truyền qua URL (`?processInstanceId=`) khi lập mới phiếu trong cây quy trình. */
  private readonly routeProcessInstanceId = signal<string | null>(null);
  /** Đã bấm Lưu ít nhất một lần trên form này ⇒ validator luật từng ô mới được báo lỗi (trước đó chỉ có dấu *). */
  private ruleErrorsRevealed = false;
  /** Hẹn giờ gọi "Lấy dữ liệu ngoài" theo trường kích hoạt — gõ liên tục chỉ gọi một lần sau khi dừng. */
  private readonly lookupTimers = new Map<string, ReturnType<typeof setTimeout>>();
  /** Số thứ tự lần gọi của từng trường kích hoạt: gõ tiếp thì bỏ phản hồi cũ về muộn. */
  private readonly lookupSeq = new Map<string, number>();
  /** Đang điền kết quả lấy dữ liệu ngoài vào form ⇒ ô vừa điền không kích hoạt thêm lượt lấy khác (tránh vòng lặp). */
  private applyingLookup = false;
  private lookupCleanupRegistered = false;

  /** Giá trị người dùng đang nhập, giữ lại qua lần nạp lại do cấu hình đổi (chưa lưu thì không mất). */
  private pendingFormValues: Record<string, unknown> | null = null;
  private pendingGridRows: Record<string, any[]> | null = null;
  /** Lượt sinh dòng mới nhất của từng lưới có nguồn: phản hồi của lượt cũ (đổi ô cha liên tiếp) bị bỏ. */
  private readonly gridSourceSeq = new Map<string, number>();
  /** Lượt chọn "Theo biên bản bàn giao hồ sơ số" mới nhất — phản hồi của lượt cũ bị bỏ. */
  private handoverDossierSeq = 0;

  /** Mỗi đoạn khối trường là một <cmm-dynamic-form> (lưới có thể nằm xen giữa) nên có thể có nhiều form. */
  @ViewChildren('df') dfs?: QueryList<{ form?: (() => FormGroup) | FormGroup }>;

  /**
   * 2 template dùng chung cho MỌI lưới chi tiết (DOC_TYPE_GRID) render qua cdtnn-table.
   * `static: true` BẮT BUỘC — 2 template đặt ngoài mọi *ngIf/@if nên có thể lấy ngay từ lần dựng
   * view đầu tiên; để mặc định (dynamic) thì `gridColumns()` chạy lần đầu với giá trị `undefined`.
   */
  @ViewChild('gridCellTemplate', { static: true }) gridCellTemplate!: TemplateRef<unknown>;
  @ViewChild('gridImportInput', { static: true }) gridImportInput!: ElementRef<HTMLInputElement>;
  /** Lưới đang đọc Excel (khoá nút Nhập Excel trong lúc chờ). */
  readonly importingGridKey = signal<string | null>(null);

  // ===== Lưới nguồn STOCK: chọn serial xuất hàng (xuat-hang-theo-serial.md) =================================
  /** Serial còn trong kho của phiếu, theo lưới. */
  readonly serialItems = signal<Record<string, SerialItem[]>>({});
  /** Bảng kết quả nhập file đã qua kiểm tra, theo lưới. */
  readonly serialImportRows = signal<Record<string, SerialImportRow[]>>({});
  readonly serialImportError = signal<Record<string, string | null>>({});
  readonly serialImporting = signal<string | null>(null);
  private readonly serialLoadedFor = new Map<string, string>();
  private importTargetGrid: string | null = null;
  @ViewChild('gridDeleteTemplate', { static: true }) gridDeleteTemplate!: TemplateRef<unknown>;
  @ViewChild('gridSttTemplate', { static: true }) gridSttTemplate!: TemplateRef<unknown>;
  @ViewChild('vtFileInput', { static: true }) vtFileInput!: ElementRef<HTMLInputElement>;
  @ViewChild('contractSearchTemplate', { static: true }) contractSearchTemplate!: TemplateRef<unknown>;

  /** Gợi ý đang hiện của ô tìm Số hợp đồng (md 08). */
  readonly vtContractSuggestions = signal<{ label: string; value: any }[]>([]);

  /** Ô Số hợp đồng / Số quyết định / Số lệnh nhập kho của khuôn md 08 dựng thành ô gõ/tìm thay cho ô chọn. */
  private isVtContractSearch(field: any): boolean {
    return (
      this.vtUi() &&
      QUALITY_VT_SEARCH_KEYS.includes(field?.fieldKey) &&
      String(field?.widget ?? '').toUpperCase() === 'SELECT'
    );
  }

  searchVtContracts(item: DynamicFormItem, query: string | null | undefined): void {
    const options = ((item.props?.['options'] ?? item.options ?? []) as { label: string; value: any }[]) || [];
    this.vtContractSuggestions.set(qualityVtContractSuggestions(options, query));
  }

  vtContractDetail(option: { label?: string | null; value: unknown }): string {
    return qualityVtContractDetail(option);
  }

  /** Ghi Số hợp đồng vào control (phát valueChanges ⇒ nạp Danh mục + thẻ hợp đồng như khi chọn ở ô chọn). */
  commitVtContract(control: AbstractControl | null | undefined, value: unknown): void {
    if (!control) {
      return;
    }
    const next = scalarText(value).trim();
    control.markAsTouched();
    if (String(control.value ?? '') === next) {
      return;
    }
    control.markAsDirty();
    control.setValue(next || null);
  }

  /**
   * Rời ô: số gõ trùng một hợp đồng trong danh sách (không phân biệt hoa thường) ⇒ nhận như chọn gợi ý. Số gõ dở / không có
   * trong danh sách KHÔNG được ghi vào ô — md 08 "Lấy từ phân hệ Quản lý hợp đồng" (G2 #7: chuỗi gõ dở được lưu làm Số HĐ,
   * Tên hàng rỗng, biên bản không vào cây). Ô giữ giá trị cũ; bắt buộc thì báo "Vui lòng chọn/nhập Số hợp đồng." khi lưu.
   */
  onVtContractBlur(item: DynamicFormItem, control: AbstractControl | null | undefined, event: Event | null | undefined): void {
    const input = event?.target as HTMLInputElement | null;
    const typed = String(input?.value ?? control?.value ?? '').trim();
    if (!typed) {
      this.commitVtContract(control, '');
      return;
    }
    const match = this.vtContractValue(item, typed);
    if (match === null) {
      control?.markAsTouched();
      if (input) {
        input.value = String(control?.value ?? '');
      }
      return;
    }
    this.commitVtContract(control, match);
  }

  /** Giá trị trong danh sách của ô khớp `typed` (bỏ khoảng trắng, không phân biệt hoa thường); không có ⇒ `null`. */
  private vtContractValue(item: DynamicFormItem, typed: string): string | null {
    const options = ((item.props?.['options'] ?? item.options ?? []) as { value: unknown }[]) || [];
    const wanted = typed.toLowerCase();
    const hit = options.find((o) => String(o.value ?? '').trim().toLowerCase() === wanted);
    return hit ? String(hit.value).trim() : null;
  }

  // ===== Khuôn prototype QLCL Vật tư - thiết bị (md 08 Biên bản đối chiếu các chỉ tiêu chất lượng) ===============
  // Chỉ bật với mã trong QUALITY_VT_PROTOTYPE_DOC_CODES; chứng từ khác giữ nguyên giao diện chung.

  /** Biểu mẫu đang mở dựng theo khuôn md 08. */
  vtUi(): boolean {
    return qualityVtPrototypeApplies(this.selectedDoc?.code);
  }

  readonly vtFileAccept = QUALITY_VT_FILE_ACCEPT;
  readonly vtGridHintAdd = QUALITY_VT_GRID_HINT_ADD;

  /** Nhãn nút xem văn bản: md 08 gọi là "Xem trước". */
  previewLabel(): string {
    return this.vtUi() ? 'Xem trước' : 'Xem văn bản';
  }

  onVtNextStep(): void {
    this.toastService.info(QUALITY_VT_NEXT_STEP_NOTICE);
  }

  /** Số thứ tự dòng của lưới khuôn md 08 (cdtnn-table không cấp rowIndex cho customTemplate). */
  gridRowNo(gridKey: string, row: Record<string, any>): number {
    return (this.gridRows()[gridKey] || []).indexOf(row) + 1;
  }

  /** Ô Đính kèm đang chọn tệp: popup chọn tệp dùng chung một ô input ẩn. */
  private vtFileTarget: { gridKey: string; row: Record<string, any>; fieldKey: string } | null = null;

  pickVtFile(gridKey: string, row: Record<string, any>, fieldKey: string): void {
    if (this.isUploading(gridKey, row, fieldKey)) {
      return;
    }
    this.vtFileTarget = { gridKey, row, fieldKey };
    const input = this.vtFileInput?.nativeElement;
    if (input) {
      input.value = '';
      input.click();
    }
  }

  /** md 08: .pdf .jpg .jpeg .png .doc .docx .xls .xlsx, mỗi dòng 1 tệp (chọn lại thì thay), quá 20MB thì báo và không gắn. */
  onVtFileChosen(event: Event): void {
    const input = event.target as HTMLInputElement;
    const file = input.files?.[0];
    const target = this.vtFileTarget;
    input.value = '';
    this.vtFileTarget = null;
    if (!(file && target)) {
      return;
    }
    if (!qualityVtFileAccepted(file.name)) {
      this.toastService.warn(`File "${file.name}" không đúng định dạng (${QUALITY_VT_FILE_ACCEPT}).`);
      return;
    }
    if (file.size > QUALITY_VT_FILE_MAX_BYTES) {
      this.toastService.warn(qualityVtFileTooLarge(file.name));
      return;
    }
    this.onGridFileSelected(target.gridKey, target.row, target.fieldKey, [file]);
  }

  /** Popup "Xem mẫu phiếu — <tên file>" của một ô Đính kèm (tệp đã tải lên kho). */
  viewVtFile(row: Record<string, any>, fieldKey: string): void {
    const name = String(row?.[fieldKey] ?? '');
    const key = String(row?.[`${fieldKey.replace(/_NAME$/, '')}_PATH`] ?? '');
    if (!(name && key)) {
      this.toastService.warn('Chưa có tệp đính kèm để xem.');
      return;
    }
    this.dialogService
      .openDialog(
        AttachmentViewDialogComponent,
        { fileName: name, source$: this.documentDynamicService.viewUploadedFile(key) },
        { width: '900px', dismissableMask: true },
      )
      .subscribe();
  }

  /** Popup "Thông báo" (md 08) — kết quả Phê duyệt / Từ chối / Hủy văn bản, chỉ có nút Đóng. */
  private openVtNotice(message: string): void {
    this.dialogService
      .openDialog(DialogConfirmComponent, {
        title: 'Thông báo',
        description: message,
        iconType: DIALOG_ICON_ENUM.INFO,
        btnConfirmLabel: 'Đóng',
        submitHandler: (ref: DynamicDialogRef) => ref.close(true),
        closeHandler: (ref: DynamicDialogRef) => ref.close(false),
      })
      .subscribe();
  }

  /** Popup "Xác nhận gửi duyệt" (md 08) trước khi gửi; phát `true` khi bấm Gửi duyệt. */
  private confirmVtSubmit(): Observable<boolean> {
    return this.dialogService
      .openDialog(DialogConfirmComponent, {
        title: 'Xác nhận gửi duyệt',
        description: 'Gửi duyệt quyết định này?',
        iconType: DIALOG_ICON_ENUM.INFO,
        btnCancelLabel: 'Hủy',
        btnConfirmLabel: 'Gửi duyệt',
        submitHandler: (ref: DynamicDialogRef) => ref.close(true),
        closeHandler: (ref: DynamicDialogRef) => ref.close(false),
      })
      .pipe(
        take(1),
        map((ok) => ok === true),
      );
  }

  /** Số biên bản của bản ghi đang mở (để ghi vào thông báo / popup ký). */
  private currentDocNo(): string {
    return String((this.renderedDoc as { docNo?: string } | null)?.docNo ?? '');
  }
  @ViewChild('previewCardTemplate', { static: true }) previewCardTemplate!: TemplateRef<unknown>;
  @ViewChild('treeSelectTemplate', { static: true }) treeSelectTemplate!: TemplateRef<unknown>;
  @ViewChild('richTextTemplate', { static: true }) richTextTemplate!: TemplateRef<unknown>;
  @ViewChild('describedSelectTemplate', { static: true }) describedSelectTemplate!: TemplateRef<unknown>;
  @ViewChild('lockedFieldTemplate', { static: true }) lockedFieldTemplate!: TemplateRef<unknown>;
  @ViewChild('numberFieldTemplate', { static: true }) numberFieldTemplate!: TemplateRef<unknown>;

  @Input() set directionInput(dir: DocumentDirection) {
    this.currentDirection.set(dir);
  }

  @Input() set idInput(id: string | number) {
    if (id !== null && id !== undefined && id !== '') {
      this.recordId.set(String(id));
      if (this.selectedDoc) {
        this.onSelectDocType(this.selectedDoc, true);
      }
    }
  }

  // ===== Nhúng vào trang khác (vd Quản lý văn bản): host cấp ngữ cảnh bằng input thay vì route =====
  /** Ẩn cây + tiêu đề riêng và không ghi đè URL của host. Mặc định `false` ⇒ giữ nguyên hành vi màn theo route. */
  @Input() embedded = false;
  /** Mã chứng từ cần mở, ưu tiên hơn `?docCode=`. Chỉ đọc lúc khởi tạo: đổi chứng từ thì host dựng lại component. */
  @Input() docCodeInput: string | null = null;
  /** Mã mục menu, ưu tiên hơn param `menuCode` của route — cùng Loại hàng + Hình thức để server tra quy trình lúc tạo. */
  @Input() menuCodeInput: string | null = null;
  /** Mã NHÓM loại hàng (AP_DOMAIN `{MENU_CODE}_CATEGORY_CODE`.CODE) — vào `categoryCode` của payload tạo mới và ngữ cảnh luật. */
  @Input() set goodsInput(value: string | null) {
    const next = value || null;
    const changed = this.ctx.selectedGoods() !== next;
    this.ctx.selectedGoods.set(next);
    if (changed) {
      this.refreshContextDependents(['CATEGORY_CODE', 'CATEGORY_CODES', 'GOODS_GROUP']);
    }
  }
  /** Hình thức (mã `AP_DOMAIN`) — vào `method` của payload tạo mới và ngữ cảnh luật của form. */
  @Input() set methodInput(value: string | null) {
    const next = value || null;
    const changed = this.ctx.selectedMethod() !== next;
    this.ctx.selectedMethod.set(next);
    if (changed) {
      this.refreshContextDependents(['METHOD']);
    }
  }
  /** `view` = mở ở chế độ Xem (thay cho `?mode=view` của route). */
  @Input() set modeInput(mode: 'view' | 'edit' | null) {
    if (mode === 'view') {
      this.forceView.set(true);
    }
  }
  @Input() set returnUrlInput(url: string | null) {
    this.returnUrl.set(url || null);
  }
  /** Host kiểm điều kiện riêng trước khi lưu (vd chưa chọn Loại hàng/Hình thức): trả thông báo lỗi, `null` = cho lưu. */
  @Input() saveGuard: (() => string | null) | null = null;
  @Output() readonly saved = new EventEmitter<DynamicDocumentSavedEvent>();

  // Direction signal: 'import' | 'export'
  readonly currentDirection = signal<DocumentDirection>('export');

  // Record ID / Key signal (if viewing or editing existing document)
  readonly recordId = signal<string | null>(null);

  // Cờ ẩn thanh cây tiến trình bên trái (dành cho QLCL hoặc màn độc lập)
  readonly hideTree = signal<boolean>(false);
  // Đường dẫn quay lại khi bấm Đóng / Quay lại
  readonly returnUrl = signal<string | null>(null);

  readonly directionLabel = computed(() => {
    return this.currentDirection() === 'import' ? 'Nhập' : 'Xuất';
  });

  /** Ngữ cảnh lá menu động (route `menu/:menuCode/...`) — dùng chung khuôn với màn danh sách. */
  readonly ctx = inject(ProcessContextStore);

  constructor() {
    // Chiều theo MODULE_CODE của mục menu, không theo URL.
    effect(() => {
      const dir = this.ctx.direction();
      if (dir) {
        this.currentDirection.set(dir);
      }
    });
    // Cấu hình chứng từ vừa được lưu (tab này hoặc tab khác) ⇒ nạp lại form đang mở nếu đúng mã.
    this.configChange.changes$
      .pipe(debounceTime(300), takeUntilDestroyed())
      .subscribe((code) => this.onDocTypeConfigChanged(code));
    this.destroyRef.onDestroy(() => this.unwatchForms());
    // Lưới chọn serial: ngữ cảnh phiếu (vị trí kho, mặt hàng, số lượng) đổi ⇒ nạp lại danh sách serial còn trong kho.
    effect(() => {
      this.dynamicGrids();
      this.serialContext();
      untracked(() => this.refreshSerialItems());
    });
    // Hình thức / chiều của mục menu nạp xong hoặc đổi ⇒ form Thêm mới có luật LABEL nạp lại để nhãn theo hình thức
    effect(() => {
      this.ctx.selectedMethod();
      this.ctx.direction();
      untracked(() => this.reloadLabelsForMethod());
    });
    // Cây bước đổi ⇒ biểu mẫu đang mở không còn trong cây thì mở bước đầu tiên.
    effect(() => {
      this.ctx.stepDocs();
      const visible = this.filteredDocTypeList();
      untracked(() => {
        // Nhúng: chứng từ do host quyết định, không tự chuyển sang bước đầu của cây
        if (this.embedded) {
          return;
        }
        if (visible.length && !visible.some((d) => d.code === this.selectedDoc?.code)) {
          this.onSelectDocType(visible[0]);
        }
      });
    });
  }

  readonly docSearchKeyword = signal<string>('');

  loadingTree = false;
  loadingForm = false;

  readonly docTypeList = signal<DocType[]>([]);
  selectedDoc: DocType | null = null;

  /** Tiêu đề khung chứng từ: nhãn menu; ẩn cây thì tên loại chứng từ; còn lại là biểu mẫu theo chiều. */
  headerTitle(): string {
    const menuLabel = this.ctx.menuItem()?.label;
    if (menuLabel) {
      return menuLabel;
    }
    if (this.hideTree()) {
      return this.selectedDoc?.name || 'Chi tiết chứng từ';
    }
    return this.currentDirection() === 'import' ? 'Biểu mẫu chứng từ nhập hàng' : 'Biểu mẫu chứng từ xuất hàng';
  }
  dynamicFormConfig = signal<DynamicFormItem[]>([]);
  dynamicGrids = signal<any[]>([]);
  /** Các khối trên form (kèm sortOrder) của biểu mẫu đang mở — nguồn thứ tự hiển thị. */
  private readonly formSections = signal<DocType['sections']>([]);
  /** Khối trường và lưới xen kẽ theo SORT_ORDER đã cấu hình. */
  readonly layoutSegments = computed(() =>
    buildLayoutSegments(this.dynamicFormConfig(), this.dynamicGrids(), this.formSections()),
  );
  gridRows = signal<Record<string, any[]>>({});
  gridColOptions = signal<Record<string, { label: string; value: any }[]>>({});
  /** Lượt gọi `grid-rows` mới nhất theo GRID_KEY — phản hồi của lượt cũ về sau bị bỏ. */
  private readonly sourceGridSeq = new Map<string, number>();

  /** Tăng mỗi khi giá trị form đổi — form không phải signal nên VISIBLE_WHEN của lưới/cột bám vào nhịp này. */
  private readonly formValueTick = signal(0);
  private uniqueColsCache: { doc: DocType | null; grids: any[]; byGrid: Map<string, Set<string>> } | null = null;
  private readonly savedOptionCache = new Map<
    string,
    { source: { label: string; value: any }[]; result: { label: string; value: any }[] }
  >();
  private readonly uniqueOptionCache = new Map<
    string,
    { source: { label: string; value: any }[]; signature: string; result: { label: string; value: any }[] }
  >();
  /** Lưới đang hiện theo VISIBLE_WHEN của khối GRID (vd mỗi Loại quyết định một lưới). */
  private readonly visibleGridKeys = computed(() => {
    this.formValueTick();
    const ctx = this.currentValues();
    return new Set(
      this.dynamicGrids()
        .filter((g) => evaluateVisibleWhen(g.visibleWhen, ctx))
        .map((g) => g.gridKey as string),
    );
  });
  /** Cột lưới đang hiện theo VISIBLE_WHEN của cột (vd Chi cục chỉ hiện ở Cấp Cục). */
  private readonly visibleGridCols = computed(() => {
    this.formValueTick();
    const ctx = this.currentValues();
    const result: Record<string, any[]> = {};
    for (const g of this.dynamicGrids()) {
      result[g.gridKey] = (g.cols || []).filter((c: any) => evaluateVisibleWhen(c.visibleWhen, ctx));
    }
    return result;
  });

  /**
   * Nguồn cây trái: có bước quy trình thì là các bước (đúng thứ tự luồng, nhãn = tên bước), không thì
   * mọi biểu mẫu. Bước trỏ mã `DOC_TYPE` chưa tồn tại vẫn hiện — đánh dấu Hết hiệu lực — để người
   * khai quy trình thấy ngay mã gõ sai, thay vì bước biến mất không dấu vết.
   */
  private readonly treeSource = computed<TreeDocType[]>(() => {
    const steps = this.ctx.stepDocs();
    if (!steps) {
      return this.docTypeList();
    }
    const byCode = new Map(this.docTypeList().map((d) => [d.code, d]));
    return steps.map((s) => {
      const doc = byCode.get(s.docType);
      return doc
        ? { ...doc, name: s.label, stepKey: s.stepKey }
        : { code: s.docType, name: `${s.label} (chưa có biểu mẫu)`, status: 0, stepKey: s.stepKey };
    });
  });

  readonly filteredDocTypeList = computed(() => {
    let list = this.treeSource();
    const kw = this.docSearchKeyword().trim().toLowerCase();
    if (kw) {
      list = list.filter((doc) => doc.name?.toLowerCase().includes(kw) || doc.code?.toLowerCase().includes(kw));
    }
    return list;
  });

  ngOnInit(): void {
    // Đợi params được set xong rồi mới load DocTypes
    this.route.paramMap.pipe(take(1)).subscribe((params) => {
      const dir = params.get('direction') as DocumentDirection;
      if (dir === 'import' || dir === 'export') {
        this.currentDirection.set(dir);
      }
      const id = params.get('id');
      if (id) {
        this.recordId.set(id);
      }
      const menuCode = params.get('menuCode');
      if (menuCode) {
        const q = this.route.snapshot.queryParamMap;
        this.ctx.init(menuCode, { goods: q.get('goods'), method: q.get('method') });
      }

      // Sau khi set params xong, subscribe để theo dõi thay đổi
      this.subscribeToRouteChanges();

      // Bắt đầu load DocTypes với recordId đã có
      this.loadDocTypes();
    });
  }

  private subscribeToRouteChanges(): void {
    this.route.data.pipe(takeUntilDestroyed(this.destroyRef)).subscribe((data) => {
      if (data['hideTree'] !== undefined) {
        this.hideTree.set(!!data['hideTree']);
      }
    });

    // Theo dõi thay đổi params (navigate lần sau)
    this.route.paramMap.pipe(skip(1), takeUntilDestroyed(this.destroyRef)).subscribe((params) => {
      // Điều hướng sang bản ghi khác ⇒ chế độ theo `?mode=` của URL mới, bỏ cờ "đang sửa" và cây của bản ghi trước
      this.forceEdit.set(false);
      this.forceView.set(false);
      this.treeDecisionId.set(null);
      this.treeLockedKeys = new Set();
      const dir = params.get('direction') as DocumentDirection;
      if (dir === 'import' || dir === 'export') {
        this.currentDirection.set(dir);
      }
      const id = params.get('id');
      if (id) {
        this.recordId.set(id);
      }
      const menuCode = params.get('menuCode');
      if (menuCode) {
        const q = this.route.snapshot.queryParamMap;
        this.ctx.init(menuCode, { goods: q.get('goods'), method: q.get('method') });
      }
      if (this.selectedDoc) {
        this.onSelectDocType(this.selectedDoc, true);
      }
      this.cdr.detectChanges();
    });

    // Theo dõi query params
    this.route.queryParamMap.pipe(takeUntilDestroyed(this.destroyRef)).subscribe((queryParams) => {
      const qDir = queryParams.get('direction') as DocumentDirection;
      if (qDir === 'import' || qDir === 'export') {
        this.currentDirection.set(qDir);
      }
      if (queryParams.has('hideTree')) {
        this.hideTree.set(queryParams.get('hideTree') === 'true');
      }
      if (queryParams.has('returnUrl')) {
        this.returnUrl.set(queryParams.get('returnUrl'));
      }
      this.routeProcessInstanceId.set(queryParams.get('processInstanceId'));
      const qId = queryParams.get('id') || queryParams.get('key');
      if (qId) {
        this.forceEdit.set(false);
        this.forceView.set(false);
        // Điều hướng router sang bản ghi khác ⇒ dựng lại cây theo bản ghi mới (replaceState trong cây không vào đây)
        this.treeDecisionId.set(null);
        this.treeLockedKeys = new Set();
        this.recordId.set(qId);
        if (this.selectedDoc) {
          this.onSelectDocType(this.selectedDoc, true);
        }
      }
      // F5 giữa thao tác trên cây: URL mang gốc cây (treeRoot) và node vừa bấm "+" (treeNode) ⇒ dựng lại đúng chỗ
      const treeRoot = Number(queryParams.get('treeRoot'));
      if (treeRoot > 0 && this.treeDecisionId() === null) {
        this.treeDecisionId.set(treeRoot);
        this.treeRestoreNode.set(queryParams.get('treeNode'));
      }
      this.cdr.detectChanges();
    });
  }

  /**
   * Lập mới từ tab danh sách thuộc nhóm KTCL trước / sau (`?inspectionKind=`): điền sẵn và khoá Loại kiểm tra như
   * nút "+" của cây tiến trình — không có thì BB lấy mẫu / BB bàn giao mẫu "sau nhập kho" mở thành "trước".
   */
  private applyRoutePhase(): void {
    const kind = this.routePhase();
    if (!kind) {
      return;
    }
    const query = this.route.snapshot.queryParamMap;
    // Màn Kiểm tra chất lượng (Lương thực, Muối) còn mang Quý (Định kỳ) / Ngày kiểm tra (Đột xuất) của thanh lọc đầu màn:
    // điền sẵn và khóa như Loại kiểm tra (MD Tổng quan §1.1; BE lọc danh sách theo đúng giá trị lưu ở các ô này).
    const timePrefill = inspectionTimePrefill(kind, query.get('inspectionPeriodNo'), query.get('inspectionDate'));
    this.pendingFormValues = {
      ...this.pendingFormValues,
      [IMPORT_DECISION_FIELD.inspectionKind]: kind,
      ...timePrefill,
    };
    this.treeLockedKeys = new Set([
      ...this.treeLockedKeys,
      IMPORT_DECISION_FIELD.inspectionKind,
      ...Object.keys(timePrefill),
    ]);
  }

  /**
   * Sửa / xem bản ghi mở từ màn QLCL Lương thực, Muối: khóa Loại kiểm tra và Quý (Định kỳ) / Thời gian kiểm tra (Đột xuất) như lúc
   * lập mới. Chỉ khóa ô đã có giá trị lưu; luồng khác (menu Nhập / Xuất hàng, cây tiến trình) không đổi.
   */
  private lockInspectionOfQualityRecord(doc: DocType): void {
    const query = this.route.snapshot.queryParamMap;
    if (!this.recordId() || !isInspectionFilterEntry(query.get('entrySource'), query.get('goodsGroup'))) {
      return;
    }
    const stored = new Map(
      (doc.fields ?? [])
        .filter((f) => !isEmptyValue(f.value))
        .map((f) => [f.fieldKey, String(f.value).trim()] as const),
    );
    const kind = stored.get(IMPORT_DECISION_FIELD.inspectionKind);
    if (!kind) {
      return;
    }
    const keys = [IMPORT_DECISION_FIELD.inspectionKind, ...inspectionTimeKeys(kind)].filter((key) => stored.has(key));
    this.treeLockedKeys = new Set([...this.treeLockedKeys, ...keys]);
  }

  /**
   * Chứng từ thuộc một nhánh mở ở BẤT KỲ đâu (danh sách, tra cứu — không qua cây): khoá ô Số QĐ như khi mở từ cây (BA chốt
   * vòng 8 Q3). BE trả `branchLockedFields` (trường liên kết vai DECISION có giá trị, chứng từ nhập đã có mã nhánh, luật
   * `BRANCH_KEY_LOCK` bật) — FE không khai tên trường nào. Nhân bản là bản mới ⇒ không khoá theo bản gốc.
   */
  private lockBranchFieldsOfRecord(doc: DocType, cloned: boolean): void {
    const keys = (doc as { branchLockedFields?: string[] | null }).branchLockedFields ?? [];
    if (!cloned && keys.length > 0) {
      this.treeLockedKeys = new Set([...this.treeLockedKeys, ...keys]);
    }
  }

  /**
   * Nhóm hàng (`LT` / `MUOI`) của phiếu đang lập mới, biết TRƯỚC khi chọn hợp đồng: `?goodsGroup=` của nút Lương thực / Muối
   * ở màn QLCL, không có thì theo loại hàng của menu. Xem / sửa / nhân bản thì theo dữ liệu đã lưu.
   *
   * Chỉ điền khi ô GOODS_GROUP của biểu mẫu là ô chỉ MANG giá trị (không DEPENDS_ON). Ô tự điền theo hợp đồng bị BE kiểm lại lúc
   * lưu (DocAutoFieldVerifier): điền sẵn vào đó sẽ chặn lưu với hợp đồng không ra nhóm hoặc ra nhóm khác.
   */
  private routeGoodsGroup(doc: DocType): string | null {
    if (this.recordId() || this.cloneDraft) {
      return null;
    }
    const field = (doc.fields ?? []).find((f) => f.fieldKey === GOODS_GROUP_FIELD_KEY);
    if (!field || field.dependsOn?.trim()) {
      return null;
    }
    const fromRoute = this.route.snapshot.queryParamMap.get('goodsGroup')?.trim().toUpperCase();
    return fromRoute || this.ctx.selectedGoods();
  }

  /** `?inspectionKind=` của tab danh sách khi đang lập mới; xem / sửa bản ghi thì theo dữ liệu đã lưu. */
  private routePhase(): string | null {
    return this.recordId() ? null : this.route.snapshot.queryParamMap.get('inspectionKind');
  }

  /** Bấm bước trên cây: đang mở bản ghi mà chọn bước KHÁC ⇒ form trắng (id cũ không thuộc bước mới). */
  onTreeSelect(doc: TreeDocType): void {
    if (this.recordId() && !this.isTreeDocSelected(doc)) {
      this.openBlankForm(doc);
      return;
    }
    if (this.selectedDoc?.code === doc.code) {
      // Cùng biểu mẫu, khác bước (BBLM trước / sau nhập kho): chỉ đổi bước đang chọn, form giữ nguyên
      this.selectedDoc = doc;
    }
    this.onSelectDocType(doc);
  }

  /** Bước đang chọn trên cây phẳng — so theo `stepKey`; mục không có `stepKey` (danh sách mọi biểu mẫu) so theo mã. */
  isTreeDocSelected(doc: TreeDocType): boolean {
    const selected = this.selectedDoc as TreeDocType | null;
    if (selected?.code !== doc.code) {
      return false;
    }
    return !(selected.stepKey && doc.stepKey) || selected.stepKey === doc.stepKey;
  }

  /**
   * Form trắng để lập mới theo `doc`: bỏ bản ghi đang mở và `?mode=view`, URL về route `create`.
   * Chỉ thay URL (không điều hướng) nên `forceEdit` giữ form mở khoá dù query param cũ vẫn là `mode=view`.
   * `lockedKeys`: ô cây tiến trình điền sẵn và không cho đổi (vd Loại kiểm tra của nhóm KTCL).
   */
  openBlankForm(doc: DocType, treeNodeId: string | null = null, lockedKeys: readonly string[] = []): void {
    this.cloneSourceLoaded = true;
    this.cloneDraft = false;
    this.recordId.set(null);
    this.forceView.set(false);
    this.forceEdit.set(true);
    this.treeAddNodeId = treeNodeId;
    this.treeLockedKeys = new Set(lockedKeys);
    this.syncUrl(this.createUrl(doc.code));
    this.onSelectDocType(doc, true);
  }

  /** Chọn loại chứng từ theo `docTypeCode` của bản ghi `id` (link thiếu `?docCode=`). */
  private selectDocTypeOfRecord(id: number, items: DocType[]): void {
    this.documentDynamicService.getMinutesById(id).subscribe({
      next: (header) => {
        const code = header?.docTypeCode;
        if (code) {
          this.applyRoutePhase();
          this.onSelectDocType(items.find((it) => it.code === code) ?? ({ code, name: code, status: 1 } as DocType));
        }
        this.loadingTree = false;
        this.cdr.detectChanges();
      },
      error: () => {
        this.loadingTree = false;
        this.cdr.detectChanges();
      },
    });
  }

  loadDocTypes(): void {
    this.loadingTree = true;
    this.docTypeService.getTreeDocTypes().subscribe({
      next: (items: DocType[]) => {
        this.docTypeList.set(items);
        // Chọn trong cây ĐANG HIỆN (đã lọc theo bước quy trình nếu có), hoặc theo docCode trên URL
        const qCode = this.docCodeInput || this.route.snapshot.queryParamMap.get('docCode');
        const visible = this.filteredDocTypeList();
        let target = qCode ? visible.find((it) => it.code === qCode) : undefined;
        if (!target && qCode) {
          target = items.find((it) => it.code === qCode);
        }
        if (!target && qCode) {
          target = { code: qCode, name: qCode, status: 1 } as DocType;
        }
        const recordId = Number(this.recordId());
        if (!target && Number.isFinite(recordId) && recordId > 0) {
          // Mở bản ghi theo id mà link không mang ?docCode= (link cũ, thông báo): tra loại chứng từ từ chính bản ghi,
          // KHÔNG lấy loại đầu cây — loại đầu cây là form khác, mở ra sai dữ liệu.
          this.selectDocTypeOfRecord(recordId, items);
          return;
        }
        if (!target && visible.length > 0) {
          target = visible[0];
        }
        if (target) {
          this.applyRoutePhase();
          this.onSelectDocType(target);
        }
        this.loadingTree = false;
        this.cdr.detectChanges();
      },
      error: () => {
        this.loadingTree = false;
        this.cdr.detectChanges();
      },
    });
  }

  onSelectDocType(doc: DocType, forceReload?: boolean): void {
    const isForce = !!forceReload;
    if (!isForce && this.selectedDoc?.code === doc.code && this.dynamicFormConfig().length > 0) {
      return;
    }

    this.selectedDoc = doc;
    this.gridTouched = false;
    this.loadingForm = true;
    this.cdr.detectChanges();

    // Gọi API gen form động từ config-engine-service (truyền kèm recordId nếu có)
    // `recordId` là id (route /:id) hoặc số chứng từ (`?key=`): số chứng từ gửi theo `key`, gửi nhầm vào `id` thì BE
    // không tìm được bản ghi ⇒ form trắng ⇒ Lưu thành tạo mới
    const current = this.recordId();
    const isNumericId = !!current && /^\d+$/.test(current);
    const currentId = isNumericId ? current : null;
    const currentKey = current && !isNumericId ? current : null;
    const query = this.route.snapshot.queryParamMap;
    const cloneFrom =
      !current && !this.cloneSourceLoaded && query.get('docCode') === doc.code ? query.get('cloneFrom') : null;
    const cloneId = cloneFrom && /^[1-9]\d*$/.test(cloneFrom) ? cloneFrom : null;
    // Nạp chồng (vd F5 rồi cây mở lại node "+") ⇒ chỉ áp response mới nhất, kẻo bản cũ dựng lại form đè giá trị
    const seq = ++this.formRenderSeq;

    // Thêm mới: gửi Hình thức + chiều của luồng ⇒ BE trả nhãn ô theo hình thức (luật LABEL); bản ghi có id BE tự lấy.
    // Chỉ gửi giá trị ngữ cảnh menu ĐÃ nạp (chưa nạp thì null) — nạp xong mà khác thì `reloadLabelsForMethod` nạp lại.
    const renderContext = cloneId || currentId || currentKey ? null : this.labelContext();
    this.renderedLabelKey = renderContext ? labelContextKey(renderContext) : null;
    this.documentDynamicService.getFormRender(doc.code, cloneId ?? currentId, currentKey, renderContext).subscribe({
      next: (renderedDoc: DocType) => {
        if (seq !== this.formRenderSeq || this.selectedDoc?.code !== doc.code) {
          return;
        }
        let fullDoc = renderedDoc;
        if (cloneId) {
          // Nhánh fallback cấu hình không có dữ liệu bản gốc: không âm thầm mở một bản sao rỗng.
          if (String((fullDoc as { docHeaderId?: number }).docHeaderId) !== cloneId) {
            this.dynamicFormConfig.set([]);
            this.loadingForm = false;
            this.toastService.error('Không thể nạp dữ liệu chứng từ gốc để nhân bản.');
            this.cdr.detectChanges();
            return;
          }
          this.cloneSourceLoaded = true;
          this.cloneDraft = true;
          fullDoc = this.prepareCloneForm(fullDoc);
          this.pendingFormValues = Object.fromEntries((fullDoc.fields ?? []).map((f) => [f.fieldKey, f.value ?? '']));
        }
        // Gán TRƯỚC khi dựng form: trạng thái quyết định ô nào khoá
        this.approvalStatus.set((fullDoc as { approvalStatus?: string | null }).approvalStatus ?? null);
        this.canSign.set((fullDoc as { canSign?: boolean | null }).canSign === true);
        this.approvalWarning.set((fullDoc as { approvalWarning?: string | null }).approvalWarning ?? null);
        // `/render` cũ hoặc nhánh dự phòng category-service có thể thiếu cờ ⇒ rơi về cờ của biểu mẫu trong cây
        const requireApproval = (fullDoc as { requireApproval?: number | null }).requireApproval ?? doc.requireApproval;
        this.requireApproval.set(requireApproval !== 0 && !this.noSignChainDocTypes?.has(doc.code));
        this.readOnlyRecord.set((fullDoc as { readOnlyRecord?: boolean }).readOnlyRecord === true);
        this.previewContentFields.set((fullDoc as { previewFields?: string[] }).previewFields ?? []);
        this.allowEditOnReject.set((fullDoc as { allowEditOnReject?: number | null }).allowEditOnReject === 1);
        this.allowCancelWhilePending.set(
          (fullDoc as { allowCancelWhilePending?: number | null }).allowCancelWhilePending !== 0,
        );
        // Mở theo số chứng từ ⇒ chuẩn hoá về id thật: Chỉnh sửa / Lưu / Xoá sau đó đều theo id, không theo số
        const renderedId = (fullDoc as { docHeaderId?: number | null }).docHeaderId;
        if (renderedId && this.recordId() !== String(renderedId)) {
          this.recordId.set(String(renderedId));
        }
        this.executionStatus.set((fullDoc as { executionStatus?: string | null }).executionStatus ?? null);
        this.loadCancelLock(seq, doc.code, cloneId ? null : (renderedId ?? null));
        this.warnIfExecutionLocked();
        this.syncTreeDecision();
        this.lockInspectionOfQualityRecord(fullDoc);
        this.lockBranchFieldsOfRecord(fullDoc, !!cloneId);
        this.buildDynamicForm(fullDoc);
        this.loadingForm = false;
        this.cdr.detectChanges();
        // Ngữ cảnh menu nạp xong / đổi trong lúc chờ render ⇒ nhãn theo hình thức có thể đã cũ
        this.reloadLabelsForMethod();
      },
      error: () => {
        if (seq !== this.formRenderSeq || this.selectedDoc?.code !== doc.code) {
          return;
        }
        this.dynamicFormConfig.set([]);
        // Không giữ quyền ký của bản ghi trước khi tải bản này lỗi (Phê duyệt sẽ trỏ nhầm bản ghi)
        this.canSign.set(false);
        this.cancelLocked.set(false);
        this.loadingForm = false;
        this.cdr.detectChanges();
      },
    });
  }

  /**
   * Cờ `cancelLocked` của bản ghi vừa nạp — chỉ hỏi BE khi nút Hủy văn bản có thể hiện (đã lưu, có trình ký, Đã duyệt /
   * Chờ duyệt). Lỗi thì để mở: BE vẫn chặn và trả thông báo khi bấm Hủy.
   */
  private loadCancelLock(seq: number, code: string, id: number | null): void {
    this.cancelLocked.set(false);
    const status = this.approvalStatus();
    const cancellable =
      status === DOCUMENT_APPROVAL_STATUS.approved || status === DOCUMENT_APPROVAL_STATUS.pending;
    if (!id || !this.requireApproval() || this.readOnlyRecord() || !cancellable) {
      return;
    }
    this.documentDynamicService
      .getMinutesById(id)
      .pipe(catchError(() => of(null)))
      .subscribe((detail) => {
        if (seq === this.formRenderSeq && this.selectedDoc?.code === code && this.currentDocHeaderId() === id) {
          // Nhánh đã Kết thúc, hoặc bản Đã duyệt chiều nhập chỉ người duyệt cuối / người cập nhật duyệt ngoài được Hủy
          this.cancelLocked.set(
            detail?.cancelLocked === true ||
              cancelReservedForOther(detail?.cancelUser, accessTokenUsername(this.tokenService?.getAccessToken())),
          );
          this.cdr.detectChanges();
        }
      });
  }

  /** Kế thừa dữ liệu nghiệp vụ, bỏ định danh/số hiệu và trạng thái của bản gốc; chưa ghi DB. */
  private prepareCloneForm(doc: DocType): DocType {
    const resetKeys = new Set([
      'DOC_HEADER_ID',
      'DOC_NO',
      'APPROVAL_STATUS',
      'APPROVED_DATE',
      'SIGN_SUBMIT_MODE',
      'EXT_APPROVAL_NO',
      'EXT_APPROVAL_DATE',
      'EXT_SEND_REF',
      'EXT_SENT_AT',
      'EXECUTION_STATUS',
      'EXEC_FINISHED_AT',
      'PROCESS_KEY',
      'PROCESS_INSTANCE_ID',
      'CREATED_BY',
      'CREATED_AT',
      'UPDATED_BY',
      'UPDATED_AT',
    ]);
    const copy = {
      ...doc,
      docHeaderId: undefined,
      docNo: undefined,
      approvalStatus: null,
      executionStatus: null,
      canSign: false,
      approvalWarning: null,
      fields: doc.fields?.map((field) =>
        resetKeys.has(field.fieldKey.toUpperCase()) ? { ...field, value: '', defaultValue: '' } : { ...field },
      ),
    };
    return copy;
  }

  /** Cấu hình của `code` vừa đổi: nếu đang mở đúng biểu mẫu đó thì nạp lại, giữ phần đã nhập. */
  private onDocTypeConfigChanged(code: string): void {
    const current = this.selectedDoc;
    if (!current || (current.code ?? '').trim().toUpperCase() !== code.trim().toUpperCase() || this.loadingForm) {
      return;
    }
    this.docTypeService.clearDocTypeCache(current.code);
    this.pendingFormValues = this.getFormValues();
    this.pendingGridRows = this.gridRows();
    this.onSelectDocType(current, true);
  }

  trackByTreeDoc(_index: number, doc: TreeDocType): string {
    return doc.stepKey ?? doc.code;
  }

  /** Field render bằng cmm-select (đơn/đa lựa chọn, kể cả ô tự động khoá hiện NHÃN theo mã). */
  private isSelectWidget(widgetUpper: string, fieldType: DynamicFormItem['type'] | undefined, field: any): boolean {
    return (
      widgetUpper === 'SELECT' ||
      widgetUpper === 'MULTISELECT' ||
      fieldType === DynamicFieldTypes.SELECT ||
      fieldType === DynamicFieldTypes.MULTISELECT ||
      isRemoteOptionSource(field.sourceKind) ||
      field.sourceKind === 'STATIC'
    );
  }

  private resolveFieldProps(
    field: any,
    widgetUpper: string,
    isNumber: boolean,
    fieldType?: DynamicFormItem['type'],
  ): Record<string, any> {
    const props: Record<string, any> = {
      fieldKey: field.fieldKey,
      dataType: field.dataType,
      isLocked: field.isLocked,
    };

    if (isNumber) {
      props['mode'] = 'decimal';
      props['useGrouping'] = !isYearFieldKey(field.fieldKey); // năm: 2026, không phải 2.026
      props['locale'] = 'vi-VN'; // 1.234.567,89 — không phụ thuộc ngôn ngữ trình duyệt
    }
    if (widgetUpper === 'TEXTAREA') {
      props['rows'] = 4;
      props['autoResize'] = true;
    }
    if (widgetUpper === 'DATE') {
      props['dateFormat'] = 'dd/mm/yy';
      props['showTime'] = false;
    }
    if (this.usesDateTimePicker(widgetUpper)) {
      // Ngày giờ dd/mm/yyyy hh:mm (bien-ban-giao-nhan.md:77); lưu ISO yyyy-MM-ddTHH:mm
      props['dateFormat'] = 'dd/mm/yy';
      props['showTime'] = true;
      props['hourFormat'] = '24';
    }
    const isSelect = this.isSelectWidget(widgetUpper, fieldType, field);
    if (isSelect) {
      props['filter'] = true;
      props['showClear'] = true;
      if (widgetUpper === 'MULTISELECT' || fieldType === DynamicFieldTypes.MULTISELECT) {
        props['display'] = 'chip';
      }
    }
    if (widgetUpper === 'FILE') {
      props['multiple'] = true;
    }

    return props;
  }

  /**
   * Section theo mã của field; doc chỉ có 1 khối chứa trường thì mọi field thuộc khối đó. Khối CHỈ chứa lưới (29/10 render
   * trả cả khối này để vẽ tiêu đề) không tính, nếu không field mồ côi mất tiêu đề và số cột ngay khi chứng từ có lưới.
   */
  private findFieldSection(field: any, doc: DocType): NonNullable<DocType['sections']>[number] | undefined {
    const code = (s: any): string => (s.sectionCode ?? s.section_code ?? '').trim().toUpperCase();
    const fieldSecCode = code(field);
    const own = doc.sections?.find((s) => code(s) && code(s) === fieldSecCode);
    if (own) {
      return own;
    }
    const gridOnly = new Set(
      ((doc as any).grids ?? []).map((g: any) => code(g)).filter((c: string) => c && !(doc.fields ?? []).some((f: any) => code(f) === c)),
    );
    const fieldSections = (doc.sections ?? []).filter((s) => !gridOnly.has(code(s)));
    return fieldSections.length === 1 ? fieldSections[0] : undefined;
  }

  /**
   * Luật REQUIRED của ô; luật có APPLY_WHEN chỉ tính khi điều kiện đúng với giá trị lúc dựng form (bản ghi đang mở +
   * giá trị cây điền sẵn). Dấu * chưa tính lại khi người dùng đổi ô điều kiện — việc chặn lưu theo điều kiện do BE làm.
   */
  private hasRequiredRule(field: any, doc: DocType): boolean {
    const rules = this.requiredRulesOf(field, doc);
    if (rules.length === 0) {
      return false;
    }
    const ctx = this.ruleContext(doc);
    return rules.some((r) => evaluateApplyWhen(r.applyWhen, ctx));
  }

  /** Luật REQUIRED đang bật của ô đầu form. */
  private requiredRulesOf(field: any, doc: DocType): DocFieldRule[] {
    // API render không gửi `status` (đã lọc luật đang bật) nên phải coi thiếu `status` là bật — trước đây điều kiện
    // `status === null || status === 1` luôn sai với `undefined` và hàm này không bao giờ trả true.
    return (doc.rules || []).filter(
      (r) => isActiveRule(r) && r.ruleKind?.toUpperCase() === 'REQUIRED' && r.fieldKey === field.fieldKey,
    );
  }

  /**
   * Ô chỉ bắt buộc khi điều kiện đúng (REQUIRED có APPLY_WHEN, vd `DECISION_KIND = 'X'`) và không có luật REQUIRED
   * vô điều kiện nào khác: dấu * của ô này phải đổi theo giá trị form đang nhập chứ không chốt lúc dựng form.
   */
  private isConditionallyRequired(field: any, doc: DocType): boolean {
    const rules = this.requiredRulesOf(field, doc);
    return rules.length > 0 && rules.every((r) => !!r.applyWhen?.trim());
  }

  /** Dấu * hiện ngay lúc này theo giá trị các ô đang nhập (xét APPLY_WHEN với `currentValues`). */
  private isRequiredNow(field: any, doc: DocType): boolean {
    const ctx = this.currentValues();
    return this.requiredRulesOf(field, doc).some((r) => evaluateApplyWhen(r.applyWhen, ctx));
  }

  /**
   * Giá trị dùng để xét APPLY_WHEN khi dựng form: chiều chứng từ (luật `DIRECTION = 'EXPORT'` của BCKQ dùng chung
   * nhập/xuất), giá trị đã lưu của ô, đè bởi giá trị chờ điền (cây, nhập dở).
   */
  private ruleContext(doc: DocType): FieldValues {
    const ctx: FieldValues = { DIRECTION: this.currentDirection().toUpperCase() };
    for (const f of doc.fields ?? []) {
      if (!isEmptyValue(f.value)) {
        ctx[f.fieldKey] = f.value;
      }
    }
    return { ...ctx, ...this.pendingFormValues };
  }

  // ───────────── Luật kiểm tra DOC_FIELD_RULE ─────────────
  // Mọi cột của luật (RULE_KIND, RULE_PARAM, COMPARE_FIELD/OP, APPLY_WHEN, MSG_KEY, SEVERITY, GRID_KEY) đều được dùng:
  // validator + giới hạn nhập từng ô đầu form, kiểm toàn bộ (cả lưới, EXPR) lúc lưu — xem `doc-field-rule.util.ts`.

  /** Giới hạn ký tự của ô lưới theo MAX_LEN; tính một lần cho mỗi lần dựng form. */
  private readonly maxLenByField = new Map<string, number | null>();

  /**
   * Ô `DATETIME` dựng thành lịch có giờ dd/mm/yyyy hh:mm ở cả hai chiều — md ghi "Ngày giờ": Biên bản giao nhận xuất
   * (bien-ban-giao-nhan.md:77), Phiếu nhập kho (phieu-nhap-kho.md:93), BB xác nhận KLCV hoàn thành (bien-ban-xac-nhan-klcvht.md:108).
   * Trước 29/10 chiều nhập là ô chữ ⇒ gõ 29/10/2026 lưu nguyên chuỗi, BE so sánh ngày lỗi 500 (G2 #9). Giá trị cũ dạng
   * dd/MM/yyyy[ HH:mm] vẫn đọc được (parseDateTimeValue); chuỗi không phải ngày thì ô để trống.
   */
  private usesDateTimePicker(widget: string | null | undefined): boolean {
    return isDateTimeWidget(widget);
  }

  /** Luật đang bật của loại chứng từ đang mở. */
  private activeRules(doc: DocType | null = this.renderedDoc): DocFieldRule[] {
    const rules = (doc?.rules ?? []).filter(isActiveRule);
    if (qualityKind(doc) === 'HANDOVER' && this.recordId()) {
      const original = doc?.fields?.find((field) => field.fieldKey === 'DOC_DATE')?.value;
      const current = this.getRawValues()['DOC_DATE'];
      if (!isEmptyValue(original) && this.toAttrValue(original) === this.toAttrValue(current)) {
        return rules.filter((rule) => !(rule.fieldKey === 'DOC_DATE' && rule.ruleKind === 'MIN'));
      }
    }
    return rules;
  }

  /** Ô đầu form đang ẩn theo VISIBLE_WHEN: không gửi giá trị và không kiểm luật (như BE). */
  private hiddenHeaderKeys(): Set<string> {
    const ctx = this.currentValues();
    return new Set(
      (this.renderedDoc?.fields ?? [])
        .filter((f) => f.visibleWhen && !isAlwaysHidden(f.visibleWhen) && !evaluateVisibleWhen(f.visibleWhen, ctx))
        .map((f) => f.fieldKey),
    );
  }

  /** `attrs` đúng như gửi BE: mọi ô đầu form quy về chuỗi, ô đang ẩn là `''`. */
  private headerAttrs(values: Record<string, unknown>): Record<string, string> {
    const hidden = this.hiddenHeaderKeys();
    const dateTimeKeys = new Set(
      (this.renderedDoc?.fields ?? []).filter((f) => this.usesDateTimePicker(f.widget)).map((f) => f.fieldKey),
    );
    const attrs: Record<string, string> = {};
    for (const [key, value] of Object.entries(values)) {
      if (key.startsWith('__')) {
        continue;
      }
      if (hidden.has(key)) {
        attrs[key] = '';
      } else if (dateTimeKeys.has(key) && value instanceof Date) {
        // Ô ngày giờ: giữ cả giờ phút (toAttrValue chỉ lấy ngày)
        attrs[key] = toIsoDateTimeMinute(value);
      } else {
        attrs[key] = this.toAttrValue(value);
      }
    }
    return attrs;
  }

  private docRuleContext(
    attrs: Record<string, string>,
    gridAttrs: Record<string, Array<Record<string, string>>>,
    step: RuleStep = RULE_STEP.SAVE,
  ): DocRuleContext {
    const fields = this.renderedDoc?.fields ?? [];
    const grids: any[] = this.dynamicGrids();
    const dataTypes = new Map<string, string>();
    const labels = new Map<string, string>();
    const gridNames = new Map<string, string>();
    for (const f of fields) {
      labels.set(f.fieldKey, f.label || f.fieldKey);
      if (f.dataType) {
        dataTypes.set(f.fieldKey, f.dataType);
      }
    }
    for (const grid of grids) {
      gridNames.set(grid.gridKey, this.gridTitle(grid));
      for (const col of grid.cols ?? []) {
        if (!labels.has(col.fieldKey)) {
          labels.set(col.fieldKey, this.gridColLabel(col));
        }
        if (col.dataType && !dataTypes.has(col.fieldKey)) {
          dataTypes.set(col.fieldKey, col.dataType);
        }
      }
    }
    return {
      attrs,
      gridAttrs,
      headerKeys: new Set(fields.map((f) => f.fieldKey)),
      gridFieldKeys: new Set(grids.flatMap((g) => (g.cols ?? []).map((c: any) => c.fieldKey as string))),
      hiddenHeaderKeys: this.hiddenHeaderKeys(),
      dataTypeOf: (key) => dataTypes.get(key),
      labelOf: (key) => labels.get(key) ?? key,
      gridNameOf: (key) => gridNames.get(key) ?? key,
      applyWhenValues: this.currentValues(),
      step,
      translateMessage: (msgKey, label, args) => this.translateRuleMessage(msgKey, label, args),
    };
  }

  /** MSG_KEY của luật: có bản dịch thì dùng, không thì trả `null` để báo theo tên trường. */
  private translateRuleMessage(msgKey: string, fieldLabel: string, args: readonly string[] = []): string | null {
    // MSG_KEY có khoảng trắng ⇒ là câu thông báo nguyên văn (không phải khoá dịch), "{0}" = tên trường, "{1}"… = args
    const literal = msgKey.trim();
    if (/\s/.test(literal)) {
      return args.reduce((text, arg, i) => text.split(`{${i + 1}}`).join(arg), literal.split('{0}').join(fieldLabel));
    }
    const params = Object.fromEntries(args.map((arg, i) => [String(i + 1), arg]));
    const text = this.translate.instant(msgKey, { 0: fieldLabel, field: fieldLabel, fieldName: fieldLabel, ...params });
    return typeof text === 'string' && text.trim() !== '' && text !== msgKey ? text : null;
  }

  /**
   * Validator + thông báo cho một ô đầu form theo luật của nó (REQUIRED/MIN_LEN/MAX_LEN/REGEX/MIN/MAX/COMPARE, có
   * APPLY_WHEN). `null` khi ô không có luật. Lỗi CHỈ hiện từ lần bấm Lưu đầu tiên (`ruleErrorsRevealed`), trước đó chỉ
   * có dấu *; mức WARN không tạo lỗi ở đây.
   */
  private headerRuleBinding(
    fieldKey: string,
    doc: DocType,
  ): { validators: ValidatorFn[]; customMessages: Record<string, string> } | null {
    if (!this.activeRules(doc).some((r) => r.fieldKey === fieldKey)) {
      return null;
    }
    const validator: ValidatorFn = (): ValidationErrors | null => {
      // Chưa bấm Lưu ⇒ không báo lỗi luật (dấu * vẫn hiện); từ lần Lưu đầu tiên lỗi mới hiện và cập nhật theo lúc sửa
      if (!this.ruleErrorsRevealed) {
        return null;
      }
      const message = this.headerFieldRuleError(fieldKey);
      return message ? { docRule: { message } } : null;
    };
    return { validators: [validator], customMessages: { docRule: '{{message}}' } };
  }

  private headerFieldRuleError(fieldKey: string): string | null {
    const doc = this.renderedDoc;
    if (!doc) {
      return null;
    }
    return firstHeaderFieldError(
      fieldKey,
      this.activeRules(doc),
      this.docRuleContext(this.headerAttrs(this.getRawValues()), {}),
    );
  }

  /** Ô khác đổi ⇒ kiểm lại các ô có luật phụ thuộc vào nó (ô so sánh COMPARE, ô trong APPLY_WHEN). */
  private revalidateRuleDependents(changedKeys: string[]): void {
    const doc = this.renderedDoc;
    if (!doc) {
      return;
    }
    const headerKeys = new Set((doc.fields ?? []).map((f) => f.fieldKey));
    const toCheck = new Set<string>();
    for (const rule of this.activeRules(doc)) {
      if (headerKeys.has(rule.fieldKey) && ruleDependencyKeys(rule, headerKeys).some((k) => changedKeys.includes(k))) {
        toCheck.add(rule.fieldKey);
      }
    }
    for (const key of toCheck) {
      for (const form of this.getForms()) {
        form.get(key)?.updateValueAndValidity({ emitEvent: false });
      }
    }
  }

  /** Giới hạn ký tự nhập của cột lưới theo luật MAX_LEN (mức ERROR, không điều kiện). */
  gridCellMaxLength(col: { fieldKey?: string }): number | null {
    const key = col.fieldKey ?? '';
    if (!this.maxLenByField.has(key)) {
      this.maxLenByField.set(key, maxLengthOf(key, this.activeRules()));
    }
    return this.maxLenByField.get(key) ?? null;
  }

  /**
   * Kiểm mọi luật trên đúng dữ liệu sắp gửi (cả lưới, EXPR, UNIQUE trong lưới) — cùng luật BE nhưng báo sớm.
   * ERROR chặn lưu; WARN chỉ cảnh báo (`showWarnings`). So trùng với chứng từ khác vẫn do BE kiểm.
   * @param step `SAVE` (Lưu / Lưu nháp) hoặc `SUBMIT` (Lưu và gửi duyệt, Gửi duyệt): biến `STEP` của APPLY_WHEN — luật
   *             khai `STEP = 'SUBMIT'` chỉ chặn ở bước gửi duyệt, không chặn Lưu nháp.
   * @param onlyStepRules chỉ kiểm luật có APPLY_WHEN nhắc `STEP` (nút Gửi duyệt riêng: luật khác vẫn do BE kiểm như trước)
   * @returns `false` khi bị chặn.
   */
  private checkDocRules(showWarnings: boolean, step: RuleStep = RULE_STEP.SAVE, onlyStepRules = false): boolean {
    const values = this.getFormValues();
    const rules = this.activeRules().filter((rule) => !onlyStepRules || ruleMentionsStep(rule));
    if (!(values && rules.length > 0)) {
      return true;
    }
    const { attrs, gridAttrs } = this.buildSaveData(values);
    const violations = validateDocRules(rules, this.docRuleContext(attrs ?? {}, gridAttrs ?? {}, step));
    const inlineErrors = this.inlineHeaderErrors();
    const locationBlock = inlineErrors && !onlyStepRules ? this.locationBlockViolation() : null;
    const errors = locationBlock
      ? [locationBlock]
      : [
          ...violations.filter((v) => v.severity === 'ERROR'),
          ...(onlyStepRules ? [] : this.signerGroupViolations(gridAttrs ?? {})),
        ];
    this.ruleErrorsRevealed = true; // từ đây validator từng ô được phép báo lỗi (revealRuleErrors bên dưới kích hoạt)
    if (errors.length > 0) {
      this.revealRuleErrors(errors);
      // md 08 / md 02 (PKTCL): lỗi ô đầu form chỉ hiện dưới ô + đưa con trỏ tới ô lỗi đầu tiên; lỗi trong lưới vẫn báo
      // bằng toast. Màn Xem (form khoá) không có ô nào để trỏ tới ⇒ luôn báo bằng toast (md 08: Gửi duyệt từ màn Xem bị
      // chặn phải nhắc)
      const focused = (this.vtUi() || inlineErrors) && !this.formLocked() && this.focusFirstHeaderError(errors);
      if (!focused) {
        this.toastService.error(errors[0].message + (errors.length > 1 ? ` (và ${errors.length - 1} lỗi khác)` : ''));
      }
      return false;
    }
    if (showWarnings) {
      for (const warning of violations.filter((v) => v.severity === 'WARN').slice(0, 3)) {
        this.toastService.warn(warning.message);
      }
    }
    return true;
  }

  /** Bảng Người ký có cột vai ký: chức vụ có người mà chưa tick ai ⇒ lỗi theo md (chỉ bảng bật `isSignerGroupGrid`). */
  private signerGroupViolations(gridAttrs: Record<string, Array<Record<string, string>>>): RuleViolation[] {
    const out: RuleViolation[] = [];
    for (const grid of this.dynamicGrids()) {
      if (!isSignerGroupGrid(grid.cols) || !this.isGridVisible(grid.gridKey)) {
        continue;
      }
      for (const position of groupsMissingSigner(gridAttrs[grid.gridKey] ?? [])) {
        out.push({
          severity: 'ERROR',
          fieldKey: SIGNER_TICK_KEY,
          message: missingSignerMessage(position, this.gridTitle(grid)),
        });
      }
    }
    return out;
  }

  /** Đánh dấu "đã chạm" các ô đầu form vi phạm để lỗi hiện ngay dưới ô (lỗi ở lưới nằm trong thông báo). */
  /**
   * Đưa con trỏ tới ô đầu form đầu tiên đang báo lỗi (theo thứ tự trên form, sau khi lỗi được vẽ). `false` khi không lỗi
   * nào thuộc ô đầu form (vd lỗi trong lưới) — caller báo bằng toast.
   */
  /** Phiếu kiểm tra chất lượng (md 02 — Validate): lỗi đầu form hiện dưới ô, kể cả ô cây và ô tự điền. */
  private inlineHeaderErrors(): boolean {
    return qualityInlineErrorsApply(this.renderedDoc?.code);
  }

  /** md 02: ô Địa điểm bảo quản đang hiện mà chưa đủ 4 cấp ⇒ chỉ báo lỗi ô này, chặn lưu trước mọi kiểm tra khác. */
  private locationBlockViolation(): RuleViolation | null {
    const hasLocationField = this.dynamicFormConfig().some(
      (item) => item.key === QUALITY_LOCATION_FIELD && !item.hidden,
    );
    if (!hasLocationField || qualityLocationFullyChosen(this.getRawValues())) {
      return null;
    }
    return { severity: 'ERROR', fieldKey: QUALITY_LOCATION_FIELD, message: QUALITY_LOCATION_FULL_MESSAGE };
  }

  private focusFirstHeaderError(errors: RuleViolation[]): boolean {
    const keys = new Set(errors.map((e) => e.fieldKey));
    const hasHeaderError = this.getForms().some((form) => [...keys].some((key) => !!form.get(key)));
    if (!hasHeaderError) {
      return false;
    }
    // Ô cây / ô tự điền (PKTCL) không mang .ng-invalid ⇒ dòng lỗi role="alert" dưới ô cũng là đích; lấy cái đứng trước
    const selector = this.inlineHeaderErrors()
      ? 'cmm-dynamic-form .ng-invalid.ng-touched, cmm-dynamic-form [role="alert"]'
      : 'cmm-dynamic-form .ng-invalid.ng-touched';
    setTimeout(() => {
      const host = this.host.nativeElement;
      const invalid = host.querySelector<HTMLElement>(selector);
      const target =
        invalid?.querySelector<HTMLElement>('input:not([type=hidden]), textarea, [tabindex]:not([tabindex="-1"])') ??
        invalid;
      target?.focus();
      target?.scrollIntoView({ block: 'center', behavior: 'smooth' });
    });
    return true;
  }

  private revealRuleErrors(errors: RuleViolation[]): void {
    for (const error of errors) {
      for (const form of this.getForms()) {
        const control = form.get(error.fieldKey);
        if (control) {
          control.markAsTouched();
          control.updateValueAndValidity({ emitEvent: false });
        }
      }
    }
    this.cdr.markForCheck();
  }

  private mapPreviewFieldToFormItem(field: any, section: any, widgetUpper: string): DynamicFormItem {
    const rawInitial = this.initialValue(field);
    return {
      key: field.fieldKey,
      type: DynamicFieldTypes.TEXT,
      label: '',
      placeholder: '',
      value: this.toControlValue(widgetUpper, rawInitial),
      readonly: true,
      disabled: true,
      hidden: true,
      isRequired: false,
      order: field.sortOrder || 0,
      group: section?.sectionCode || 'default',
      groupLabel: this.formatSectionTitle(section?.name || section?.sectionName || field.sectionCode, field.sectionCode),
      props: {},
      options: [],
      classes: {
        wrapper: 'hidden',
        label: 'hidden',
        control: 'hidden',
      },
    };
  }

  private mapTreeSelectFieldToFormItem(
    field: any,
    section: any,
    widgetUpper: 'TREESELECT' | 'MULTITREESELECT',
    doc: DocType,
  ): DynamicFormItem {
    const isMulti = widgetUpper === 'MULTITREESELECT';
    const colCount = this.resolveSectionColCount(section, doc);
    const colSpan = field.colSpan ?? field.col_span;
    const colSpanClass = resolveColSpanClass(colSpan, field.widget, colCount);
    const permanentlyReadonly = field.isLocked === 1;
    const initiallyReadonly = permanentlyReadonly || field.readonlyWhen?.trim().toUpperCase() === 'ALWAYS';
    const visibility = resolveVisibilityConfig(field.visibleWhen, section?.visibleWhen, () => this.visibilityContext());
    const isRequiredField = !!field.isRequired || this.hasRequiredRule(field, doc);
    const isView = this.formLocked();

    let initialOptions: { label: string; value: any }[] = [];
    if (field.sourceKind === 'STATIC' && field.sourceRef) {
      initialOptions = this.parseStaticOptions(field.sourceRef);
    }

    const rawInitial = this.initialValue(field);
    let initial: unknown;
    if (!isMulti) {
      initial = rawInitial ?? null;
    } else if (Array.isArray(rawInitial)) {
      initial = rawInitial;
    } else if (rawInitial) {
      initial = stringifyValue(rawInitial)
        .split(',')
        .map((s) => s.trim())
        .filter((s) => s.length > 0);
    } else {
      initial = [];
    }

    return {
      key: field.fieldKey,
      type: DynamicFieldTypes.CUSTOM,
      label: field.label || field.fieldKey,
      placeholder: isView ? '' : field.placeholder || '',
      value: initial,
      readonly: initiallyReadonly || isView,
      disabled: initiallyReadonly || isView,
      ...visibility,
      isRequired: isRequiredField,
      // Luật DOC_FIELD_RULE của ô cây như ô thường ⇒ control invalid ⇒ template hiện câu lỗi dưới ô (headerControlError)
      ...this.headerRuleBinding(field.fieldKey, doc),
      order: field.sortOrder || 0,
      group: section?.sectionCode || 'default',
      groupLabel: this.formatSectionTitle(section?.name || section?.sectionName || field.sectionCode, field.sectionCode),
      formControlTemplate: this.treeSelectTemplate,
      props: {
        fieldKey: field.fieldKey,
        widget: widgetUpper,
        selectionMode: isMulti ? 'checkbox' : 'single',
        display: isMulti ? 'chip' : 'comma',
        sourceKind: field.sourceKind,
        sourceRef: field.sourceRef,
        dependsOn: field.dependsOn,
        options: initialOptions,
      },
      options: initialOptions,
      classes: {
        wrapper: `cmm-form-item ${colSpanClass}`,
        label: 'cmm-form-label',
        control: 'w-full',
      },
    };
  }

  /** Vùng soạn thảo HTML (vd Nội dung Báo cáo kết quả) — mặc định chiếm trọn hàng, backend lọc HTML khi lưu. */
  private mapRichTextFieldToFormItem(field: any, section: any, doc: DocType): DynamicFormItem {
    const colSpanClass = resolveColSpanClass(
      field.colSpan ?? field.col_span,
      field.widget,
      this.resolveSectionColCount(section, doc),
    );
    const initiallyReadonly = field.isLocked === 1 || field.readonlyWhen?.trim().toUpperCase() === 'ALWAYS';
    const isView = this.formLocked();
    return {
      key: field.fieldKey,
      type: DynamicFieldTypes.CUSTOM,
      label: field.label || field.fieldKey,
      placeholder: isView ? '' : field.placeholder || '',
      value: this.initialValue(field) ?? null,
      readonly: initiallyReadonly || isView,
      disabled: initiallyReadonly || isView,
      ...resolveVisibilityConfig(field.visibleWhen, section?.visibleWhen, () => this.visibilityContext()),
      isRequired: !!field.isRequired || this.hasRequiredRule(field, doc),
      order: field.sortOrder || 0,
      group: section?.sectionCode || 'default',
      groupLabel: this.formatSectionTitle(section?.name || section?.sectionName || field.sectionCode, field.sectionCode),
      formControlTemplate: this.richTextTemplate,
      props: { fieldKey: field.fieldKey, widget: 'RICHTEXT' },
      classes: {
        wrapper: `cmm-form-item ${colSpanClass}`,
        label: 'cmm-form-label',
        control: 'w-full',
      },
    };
  }

  /**
   * Định dạng Quill được phép — khớp bộ lọc HTML phía backend (`DocContentServiceImpl`): KHÔNG có `image` (ảnh
   * base64 bị lọc mất khi lưu) và `color`/`background` (style inline bị bỏ). Nút tương ứng ẩn bằng CSS `.richtext-editor`.
   */
  readonly richTextFormats = [
    'header',
    'font',
    'bold',
    'italic',
    'underline',
    'strike',
    'list',
    'indent',
    'align',
    'link',
    'code-block',
    'blockquote',
  ];

  onRichTextChange(control: any, html: string | null): void {
    // Quill 2 trả `<p></p>` khi xoá hết — coi là rỗng để luật bắt buộc nhập bắt được.
    const text = (html || '').replaceAll(/<[^<>]*>/g, '').replaceAll(/&nbsp;|\s/g, '');
    control?.setValue(text ? html : null);
    control?.markAsDirty();
  }

  private resolveSectionColCount(section: any, doc: DocType): number | undefined {
    return section?.colCount ?? (section as any)?.col_count ?? (doc as any)?.colCount ?? (doc as any)?.col_count;
  }

  private isItemRequired(field: any, isLabel: boolean, doc: DocType): boolean {
    const filledOnSave = isLabel && !isRemoteOptionSource(field.sourceKind);
    return !filledOnSave && (!!field.isRequired || this.hasRequiredRule(field, doc));
  }

  private resolveItemInitialValue(field: any, widgetUpper: string, fieldType: any): any {
    const isSelect = this.isSelectWidget(widgetUpper, fieldType, field);
    const rawInitial = this.initialValue(field);
    return isSelect ? this.cellSelectValue(rawInitial) : rawInitial;
  }

  /** Không đóng băng điều kiện động vào item.disabled: props của một số widget được tạo một lần và sẽ không mở lại. */
  private isInitiallyReadonly(field: any, isLabel: boolean): boolean {
    const permanentlyReadonly = isLabel || field.isLocked === 1;
    return (
      permanentlyReadonly ||
      field.readonlyWhen?.trim().toUpperCase() === 'ALWAYS' ||
      this.treeLockedKeys.has(field.fieldKey)
    );
  }

  /** Nguồn STATIC: nạp options vào props (<cmm-select> trong cmm-dynamic-form chỉ đọc props.options, không đọc item.options). */
  private applyStaticOptions(field: any, props: Record<string, any>): { label: string; value: any }[] {
    if (!(field.sourceKind === 'STATIC' && field.sourceRef)) {
      return [];
    }
    const options = this.parseStaticOptions(field.sourceRef);
    props['options'] = options;
    return options;
  }

  /** Luật kiểm tra (DOC_FIELD_RULE): MAX_LEN giới hạn ký tự gõ được; các luật còn lại thành validator của ô. */
  private applyMaxLengthProp(
    field: any,
    doc: DocType,
    props: Record<string, any>,
    isNumber: boolean,
    fieldType: any,
  ): void {
    const maxLength = maxLengthOf(field.fieldKey, this.activeRules(doc));
    const isTextType = fieldType === DynamicFieldTypes.TEXT || fieldType === DynamicFieldTypes.TEXTAREA;
    if (maxLength !== null && !isNumber && isTextType) {
      props['maxLength'] = maxLength;
    }
  }

  private resolveItemPlaceholder(field: any, isLabel: boolean, isView: boolean): string {
    if (isView) {
      return '';
    }
    // Phiếu kiểm nghiệm: ô tự động khoá vẫn hiện placeholder khai sẵn (vd Kết luận "Tự động theo kết quả chỉ tiêu", md 03).
    if (isLabel && isRemoteOptionSource(field.sourceKind) && !this.isQualityLab()) {
      return '';
    }
    return field.placeholder || '';
  }

  private mapFieldToFormItem(field: any, doc: DocType): DynamicFormItem {
    const section = this.findFieldSection(field, doc);
    const widgetUpper = (field.widget || '').toUpperCase();
    if (widgetUpper === 'PREVIEW') {
      return this.mapPreviewFieldToFormItem(field, section, widgetUpper);
    }
    if (widgetUpper === 'TREESELECT' || widgetUpper === 'MULTITREESELECT') {
      return this.mapTreeSelectFieldToFormItem(field, section, widgetUpper as 'TREESELECT' | 'MULTITREESELECT', doc);
    }
    if (widgetUpper === 'RICHTEXT') {
      return this.mapRichTextFieldToFormItem(field, section, doc);
    }
    const isLabel = widgetUpper === 'LABEL';
    // Ô tự động (khoá) có nguồn SQL/API lưu MÃ (vd WAREHOUSE_ID) ⇒ vẽ thành ô chọn bị khoá để hiện NHÃN
    const fieldType =
      isLabel && isRemoteOptionSource(field.sourceKind)
        ? DynamicFieldTypes.SELECT
        : this.resolveFieldType(field.widget);
    const colCount = this.resolveSectionColCount(section, doc);
    const colSpan = field.colSpan ?? field.col_span;
    const colSpanClass = resolveColSpanClass(colSpan, field.widget, colCount);
    const isNumber = !isDigitsTextField(field, widgetUpper) && (widgetUpper === 'NUMBER' || field.dataType === 'NUMBER');
    const initiallyReadonly = this.isInitiallyReadonly(field, isLabel);
    const visibility = resolveVisibilityConfig(field.visibleWhen, section?.visibleWhen, () => this.visibilityContext());

    const props = this.resolveFieldProps(field, widgetUpper, isNumber, fieldType);
    applyDigitsTextProps(field, widgetUpper, props);
    const describedSelect = this.isDescribedSelect(field, widgetUpper, doc);
    if (describedSelect) {
      Object.assign(props, { inputId: field.fieldKey, placeholder: field.placeholder || '', virtualScroll: false });
    }
    const initialOptions = this.applyStaticOptions(field, props);
    this.applyMaxLengthProp(field, doc, props, isNumber, fieldType);
    const ruleBinding = isLabel ? null : this.headerRuleBinding(field.fieldKey, doc);

    // Bắt buộc có điều kiện: thư viện chép item bằng spread nên `isRequired` chỉ đọc được MỘT lần; còn nhãn đọc
    // `item.classes.label` mỗi lượt change detection ⇒ gắn dấu * (class của typography `form-required`) qua getter.
    const requiredByCondition = !(isLabel || field.isRequired) && this.isConditionallyRequired(field, doc);
    const isRequiredField = requiredByCondition ? false : this.isItemRequired(field, isLabel, doc);
    const isView = this.formLocked();
    const initial = this.resolveItemInitialValue(field, widgetUpper, fieldType);
    const classes = this.buildItemClasses(field, doc, colSpanClass, isLabel, requiredByCondition);
    const customTemplate = this.customControlTemplate(field, describedSelect, isLabel, doc);
    return {
      key: field.fieldKey,
      type: customTemplate ? DynamicFieldTypes.CUSTOM : fieldType,
      ...(customTemplate ? { formControlTemplate: customTemplate } : {}),
      label: field.label || field.fieldKey,
      // Ô khoá không có nguồn (vd Số chứng từ tự sinh) vẫn hiện placeholder khai sẵn, vd "Tự sinh khi lưu"
      placeholder: this.resolveItemPlaceholder(field, isLabel, isView),
      value: this.itemControlValue(field, widgetUpper, initial), // Bind giá trị khi có ID/Key từ backend
      readonly: initiallyReadonly || isView,
      disabled: initiallyReadonly || isView,
      // FALSE = khoá kỹ thuật luôn ẩn; control vẫn được dựng nên vẫn giữ giá trị
      ...visibility,
      isRequired: isRequiredField,
      ...ruleBinding,
      order: field.sortOrder || 0,
      group: section?.sectionCode || 'default',
      groupLabel: this.formatSectionTitle(section?.name || section?.sectionName || field.sectionCode, field.sectionCode),
      props,
      options: initialOptions,
      classes,
    };
  }

  /**
   * Ô vẽ bằng template riêng: md 08 Số hợp đồng là ô gõ/tìm (danh sách hợp đồng vẫn nạp vào props.options như ô chọn);
   * Biên bản bàn giao là ô chọn kèm mô tả. `null` = control mặc định theo widget.
   */
  private customControlTemplate(
    field: any,
    describedSelect: boolean,
    isLabel: boolean,
    doc: DocType,
  ): TemplateRef<unknown> | null {
    if (this.isVtContractSearch(field)) {
      return this.contractSearchTemplate;
    }
    if (describedSelect) {
      return this.describedSelectTemplate;
    }
    // PKTCL (md 02 — Validate): ô tự điền bắt buộc (Đơn vị cung cấp, Khối lượng khai báo, Địa chỉ) phải báo lỗi dưới ô
    const lockedRequired = isLabel && qualityInlineErrorsApply(doc.code) && this.requiredRulesOf(field, doc).length > 0;
    if (lockedRequired) {
      return this.lockedFieldTemplate;
    }
    return this.isGroupedNumberField(field) ? this.numberFieldTemplate : null;
  }

  /**
   * Ô số đại lượng đầu form (widget NUMBER, hoặc LABEL tự điền kiểu NUMBER) ⇒ vẽ bằng `numberFieldTemplate` để có dấu
   * ngăn nghìn — thư viện form động không có kiểu ô số. Năm, mã/ID và ô có danh sách chọn tĩnh giữ control mặc định.
   */
  private isGroupedNumberField(field: any): boolean {
    const widget = String(field.widget ?? '').toUpperCase();
    const isNumber = widget === 'NUMBER' || (widget === 'LABEL' && String(field.dataType ?? '').toUpperCase() === 'NUMBER');
    return isNumber && isGroupedNumberKey(field.fieldKey) && String(field.sourceKind ?? '').toUpperCase() !== 'STATIC';
  }

  /** Giá trị ban đầu của control; ô gõ/tìm Số hợp đồng (md 08) giữ nguyên chuỗi đã lưu. */
  private itemControlValue(field: any, widgetUpper: string, initial: unknown): unknown {
    return this.isVtContractSearch(field) ? (initial ?? null) : this.toControlValue(widgetUpper, initial);
  }

  /** Ô Số hợp đồng của Biên bản bàn giao vẽ bằng template riêng (ô chọn kèm mô tả). */
  private isDescribedSelect(field: any, widgetUpper: string, doc: DocType): boolean {
    if (widgetUpper !== 'SELECT') {
      return false;
    }
    // Phiếu kiểm tra chất lượng: gợi ý biên bản bàn giao hồ sơ hiện ngày lập · tên hàng · số chứng từ (md 02)
    return (
      (field.fieldKey === 'CONTRACT_NO' && qualityKind(doc) === 'HANDOVER') ||
      (field.fieldKey === QUALITY_HANDOVER_REF_FIELD && qualityHandoverRefApplies(doc.code))
    );
  }

  private buildItemClasses(
    field: any,
    doc: DocType,
    colSpanClass: string,
    isLabel: boolean,
    requiredByCondition: boolean,
  ): DynamicFormItem['classes'] {
    const labelClass = 'cmm-form-label';
    const classes = {
      // Ô tự động (LABEL) vẽ như ô xám chỉ đọc của prototype (field-auto) dù bên dưới là ô chọn bị khoá
      wrapper: `cmm-form-item ${colSpanClass}${isLabel ? ' cdtnn-auto-field' : ''}`,
      label: labelClass,
      control: 'w-full',
    };
    if (requiredByCondition) {
      Object.defineProperty(classes, 'label', {
        enumerable: true,
        get: () => (this.isRequiredNow(field, doc) ? `${labelClass} ${CONDITIONAL_REQUIRED_LABEL_CLASS}` : labelClass),
      });
    }
    return classes;
  }

  /**
   * Nhãn ô theo Loại kiểm tra (vd "Số quyết định xuất" ở Trước khi xuất kho — `kind-field-label.util.ts`, bật riêng theo mã chứng từ).
   * Giữ nhãn gốc ở `baseLabel` để dựng lại form cùng biểu mẫu với Loại kiểm tra khác thì nhãn trở về như cấu hình.
   */
  private applyKindLabels(doc: DocType): void {
    const kindField: any = (doc.fields ?? []).find((f) => f.fieldKey === IMPORT_DECISION_FIELD.inspectionKind);
    const kind = String(this.routePhase() ?? kindField?.value ?? kindField?.defaultValue ?? '').trim();
    for (const field of (doc.fields ?? []) as any[]) {
      field.baseLabel ??= field.label;
      field.label = kindFieldLabel(doc.code, field.fieldKey, kind, field.baseLabel);
    }
  }

  private buildDynamicForm(doc: DocType): void {
    if (!this.pendingFormValues) {
      this.manualDefaultOverrides.clear();
    }
    this.renderedDoc = doc;
    this.applyKindLabels(doc);
    // Chứng từ cũ mở qua link không mang mã menu (thông báo, Việc của tôi): lấy nhóm hàng đã lưu để VISIBLE_WHEN /
    // APPLY_WHEN theo CATEGORY_CODE vẫn đúng; đã có nhóm từ menu / màn chứa thì giữ.
    if (!this.ctx.selectedGoods() && doc.categoryCode) {
      this.ctx.selectedGoods.set(doc.categoryCode);
    }
    this.ruleErrorsRevealed = false; // form mới ⇒ chưa báo lỗi luật cho tới lần Lưu đầu tiên
    this.formNotice.set(null);
    this.clearLookupTimers(); // dựng lại form ⇒ lượt lấy dữ liệu ngoài của form cũ không còn hợp lệ
    this.maxLenByField.clear();
    this.lastFieldValues = {};
    this.gridSourceSeq.clear(); // dựng lại form ⇒ phản hồi sinh dòng của lượt trước không còn hợp lệ
    // 1. Xử lý các lưới chi tiết (DOC_TYPE_GRID)
    const rawGrids = (doc as any).grids || [];
    this.dynamicGrids.set(rawGrids);

    this.gridRows.set(this.buildGridRows(doc, rawGrids));
    this.seedSourceGrids(doc);

    this.formSections.set(doc.sections ?? []);

    // 2. Xử lý các trường thông tin chung (DOC_TYPE_FIELD)
    if (!doc.fields || doc.fields.length === 0) {
      this.dynamicFormConfig.set([]);
      this.pendingFormValues = null;
      return;
    }

    // Gom nhóm các trường WIDGET = 'PREVIEW' theo ô cha (DEPENDS_ON)
    const previewFieldsByParent = this.groupPreviewFieldsByParent(doc);

    const mappedItems: DynamicFormItem[] = (doc.fields ?? []).map((field) => this.mapFieldToFormItem(field, doc));
    this.applyQualityNumberLimits(doc, mappedItems);

    // Thêm các thẻ PREVIEW CARD ngay sau từng ô cha có trường PREVIEW phụ thuộc
    for (const [parentKey, pFields] of previewFieldsByParent.entries()) {
      const parentField = (doc.fields ?? []).find((df) => df.fieldKey === parentKey);
      const parentSection = this.findFieldSection(parentField ?? {}, doc);
      pFields.sort((a, b) => (a.sortOrder || 0) - (b.sortOrder || 0));

      const cardItem: DynamicFormItem = {
        key: `__PREVIEW_CARD_${parentKey}`,
        type: DynamicFieldTypes.CUSTOM,
        label: '',
        order: (parentField?.sortOrder || 0) + 0.01,
        group: parentSection?.sectionCode || 'default',
        groupLabel: this.formatSectionTitle(
          parentSection?.name || parentSection?.sectionName || parentField?.sectionCode,
          parentField?.sectionCode,
        ),
        formControlTemplate: this.previewCardTemplate,
        props: {
          parentKey,
          // md 02: thẻ của "Theo biên bản bàn giao hồ sơ số" ghi dòng đầu là "Số biên bản"
          parentLabel:
            parentKey === QUALITY_HANDOVER_REF_FIELD && qualityHandoverRefApplies(doc.code)
              ? 'Số biên bản'
              : parentField?.label || parentKey,
          previewFields: pFields,
        },
        classes: {
          wrapper: 'cmm-form-item col-span-12 !mb-0 !mt-[-6px]',
          label: 'hidden',
          control: 'w-full',
        },
      };
      mappedItems.push(cardItem);
    }

    // Thứ tự khối theo cấu hình "Khối trên form" (SORT_ORDER), không theo bảng chữ cái của sectionCode
    const items: DynamicFormItem[] = sortItemsBySectionOrder(mappedItems, doc.sections);

    this.dynamicFormConfig.set(items);

    // Tự động load options cho các trường chọn từ AP_DOMAIN
    this.loadDomainFieldOptions(doc);

    setTimeout(() => {
      // Nguồn SQL / API xin SAU khi form có giá trị: tham số lấy từ các ô cha (DEPENDS_ON)
      this.syncFormData(doc, PREFILL_RETRY_LIMIT, () => {
        this.applyDefaultExpressions(doc);
        this.applyReadonlyRules(doc);
        this.watchForms();
        this.loadRemoteFieldOptions(doc);
        this.loadGridRemoteOptions(doc);
        this.applyLookupsOnOpen(doc);
        // Ô cha của lưới có nguồn vừa nhận giá trị điền sẵn (cây tiến trình) ⇒ nạp dòng lưới — lượt lúc dựng form chạy khi ô còn trống
        this.seedSourceGrids(doc);
      });
    }, 0);
  }

  private applyQualityNumberLimits(doc: DocType, items: DynamicFormItem[]): void {
    if (qualityKind(doc) !== 'HANDOVER') {
      return;
    }
    const numericKeys = new Set(
      (doc.fields ?? []).filter((field) => field.widget === 'NUMBER').map((field) => field.fieldKey),
    );
    for (const item of items) {
      if (item.key.startsWith('BBBGHS_') && numericKeys.has(item.key)) {
        item.props = { ...item.props, min: 0, maxFractionDigits: item.key === 'BBBGHS_SAMPLE_WEIGHT' ? 2 : 0 };
      }
    }
  }

  /** Dòng dữ liệu của từng lưới; đồng thời kích hoạt nạp danh sách chọn cho các cột lưới. */
  private buildGridRows(doc: DocType, rawGrids: any[]): Record<string, any[]> {
    const rowsMap: Record<string, any[]> = {};
    for (const g of rawGrids) {
      rowsMap[g.gridKey] = Array.isArray(g.rows) ? g.rows.map((r: any) => ({ ...r })) : [];
      if (qualityBlankGrid(qualityKind(doc), g.gridKey, doc.code) && !this.formLocked() && !rowsMap[g.gridKey].length) {
        rowsMap[g.gridKey] = [this.blankQualityRow(g)];
      }
      // Thêm mới chứng từ xuất hàng: dựng sẵn dòng theo md (BBHD 7 dòng Thành phần, BCKQ 3 dòng đính kèm); bản đã lưu giữ nguyên
      if (!this.recordId() && !rowsMap[g.gridKey].length) {
        rowsMap[g.gridKey] = prefilledGridRows(this.currentDirection(), doc.code, g.gridKey);
      }
      // Lưới đúng 1 dòng cố định (MIN_ROWS = MAX_ROWS = 1, nhập tay — vd PNK 1 mặt hàng): Thêm mới dựng sẵn dòng trống
      if (!this.recordId() && !rowsMap[g.gridKey].length) {
        rowsMap[g.gridKey] = fixedSingleRow(g);
      }
      this.loadGridColumnOptions(doc, g);
    }
    // Nạp lại do cấu hình đổi: giữ các dòng lưới người dùng đã nhập (lưới còn tồn tại)
    if (this.pendingGridRows) {
      for (const gridKey of Object.keys(rowsMap)) {
        const kept = this.pendingGridRows[gridKey];
        if (kept?.length) {
          rowsMap[gridKey] = kept;
        }
      }
      this.pendingGridRows = null;
    }
    return rowsMap;
  }

  /** Danh sách chọn AP_DOMAIN của các cột lưới (tải trước theo loại danh mục). SQL/API: xem loadGridRemoteOptions. */
  private loadGridColumnOptions(_doc: DocType, g: any): void {
    for (const col of g.cols || []) {
      if (col.sourceKind === 'AP_DOMAIN' && col.sourceRef) {
        const domainType = col.sourceRef.trim();
        if (!this.gridColOptions()[domainType]) {
          this.apDomainService.getByTypeActive(domainType).subscribe({
            next: (domains) => {
              const opts = (domains || []).map((d) => ({ label: d.name || d.code, value: d.code }));
              this.gridColOptions.update((prev) => ({ ...prev, [domainType]: opts }));
              this.cdr.detectChanges();
            },
          });
        }
      }
    }
  }

  /** Nạp danh sách chọn từ AP_DOMAIN cho trường vùng đầu form (SELECT/MULTISELECT/RADIO). */
  private loadDomainFieldOptions(doc: DocType): void {
    const domainFields = (doc.fields ?? []).filter(
      (f) =>
        f.sourceKind === 'AP_DOMAIN' &&
        f.sourceRef &&
        ['SELECT', 'MULTISELECT', 'RADIO', 'TREESELECT', 'MULTITREESELECT'].includes((f.widget || '').toUpperCase()),
    );
    const uniqueDomainTypes = Array.from(new Set(domainFields.map((f) => (f.sourceRef ?? '').trim())));
    for (const domainType of uniqueDomainTypes) {
      this.apDomainService.getByTypeActive(domainType).subscribe({
        next: (domains) => {
          const opts = (domains || []).map((d) => ({ label: d.name || d.code, value: d.code }));
          const keys = new Set(
            domainFields.filter((df) => (df.sourceRef ?? '').trim() === domainType).map((df) => df.fieldKey),
          );
          this.applyFieldOptions((key) => keys.has(key), opts);
        },
        error: (err) => {
          console.warn('Không tải được danh mục AP_DOMAIN:', domainType, err);
        },
      });
    }
  }

  /**
   * Gán danh sách chọn cho các item form có khoá thoả `matches`, rồi làm mới form.
   * (<cmm-dynamic-form> chỉ dựng FormGroup ở lần đầu; gán lại config chỉ đổi items — giá trị và control giữ nguyên.)
   */
  private applyFieldOptions(matches: (key: string) => boolean, opts: { label: string; value: any }[]): void {
    const currentItems = this.dynamicFormConfig();
    let changed = false;
    for (const item of currentItems) {
      if (matches(item.key)) {
        if (opts.length === 0 && !item.options?.length) {
          continue;
        }
        // Nhãn là ngày ISO (ô tự động nguồn SQL/API) ⇒ hiện dd/MM/yyyy; value giữ nguyên để lưu
        // `searchText` = nhãn + dòng phụ (cột SQL DESCRIPTION, vd ngày HĐ · nhà cung cấp) ⇒ ô tìm khớp cả dòng phụ;
        // bỏ dấu do bộ lọc tiếng Việt toàn cục của PrimeNG (provideVietnameseFilter).
        const shown = opts.map((o) => {
          const raw = String(o.label ?? '');
          const label = ISO_DATE_LABEL_RE.test(raw) ? formatDate(raw.slice(0, 10)) || raw : raw;
          const description = (o as { description?: string | null }).description ?? '';
          return { ...o, label, searchText: description ? `${label} ${description}` : label };
        });
        item.options = shown;
        item.props = {
          filter: true,
          filterBy: 'searchText',
          showClear: true,
          ...item.props,
          options: shown,
          _lastOptionsRef: shown,
          treeNodes: this.toTreeNodes(shown, this.isLocationTree(item)),
          _lastRawVal: undefined,
          _cachedModel: undefined,
        };
        changed = true;
      }
    }
    if (changed) {
      this.dynamicFormConfig.set([...currentItems]);
      this.cdr.detectChanges();
    }
  }

  /** Trường vùng đầu form có nguồn SQL/API — kể cả LABEL/PREVIEW (tự động, khoá): cần danh sách để hiện nhãn và tự điền. */
  private isRemoteHeaderField(f: DocTypeField): boolean {
    return (
      isRemoteOptionSource(f.sourceKind) &&
      (isSourceDefaultExpr(f.defaultExpr) ||
        ['SELECT', 'MULTISELECT', 'RADIO', 'LABEL', 'PREVIEW', 'TREESELECT', 'MULTITREESELECT'].includes(
          (f.widget || '').toUpperCase(),
        ))
    );
  }

  /** Nạp danh sách chọn nguồn SQL / API cho mọi trường vùng đầu form. */
  private loadRemoteFieldOptions(doc: DocType): void {
    for (const f of doc.fields ?? []) {
      if (this.isRemoteHeaderField(f)) {
        this.loadFieldOptions(doc, f);
      }
    }
  }

  /**
   * Xin danh sách của một trường, kèm giá trị các ô cha (DEPENDS_ON). Thiếu cha bắt buộc ⇒ danh sách rỗng, không gọi:
   * nguồn lọc chặt theo ô cha. Ô tự động (khoá) mà nguồn trả ĐÚNG 1 dòng ⇒ tự điền (vd Số QĐ theo lượt chạy).
   */
  private loadFieldOptions(doc: DocType, f: DocTypeField): void {
    const seq = (this.optionRequestSeq.get(f.fieldKey) ?? 0) + 1;
    this.optionRequestSeq.set(f.fieldKey, seq);
    const params = buildDependencyParams(
      parseFieldKeys(f.dependsOn),
      this.currentValues(),
      optionalFieldKeys(f.dependsOn),
    );
    if (params === null) {
      this.applyFieldOptions((key) => key === f.fieldKey, this.keepCurrentValue(f.fieldKey, []));
      return;
    }
    this.documentDynamicService
      .getRemoteFieldOptions(doc.code, f.fieldKey, null, this.withAmbientParams(params))
      .subscribe((opts) => {
        if (this.selectedDoc?.code !== doc.code || this.optionRequestSeq.get(f.fieldKey) !== seq) {
          return;
        }
        this.applyFieldOptions((key) => key === f.fieldKey, this.keepCurrentValue(f.fieldKey, opts));
        const widget = (f.widget || '').toUpperCase();
        // Ô chọn bắt buộc lọc theo ô cha mà chỉ còn 1 lựa chọn (vd user chỉ có 1 điểm kho trên QĐ) ⇒ chọn sẵn
        const autoSelect =
          widget === 'SELECT' && !!(f as { isRequired?: boolean }).isRequired && parseFieldKeys(f.dependsOn).length > 0;
        const isAuto = widget === 'LABEL' || widget === 'PREVIEW' || f.isLocked === 1 || autoSelect;
        const current = this.getRawValues()[f.fieldKey];
        const sourceDefault = isSourceDefaultExpr(f.defaultExpr);
        const canFill = sourceDefault ? !this.recordId() : isAuto;
        const sourceLocked =
          sourceDefault && !this.cloneDraft && evaluateReadonlyWhen(f.readonlyWhen, this.currentValues());
        const sole = soleChoice(f, opts);
        if (canFill && sole && (isEmptyValue(current) || sourceLocked)) {
          this.autoFill(doc, f.fieldKey, this.toControlValue(widget, sole.value));
        }
        this.fillVtGoodsDefault(doc, f, widget, opts, current);
        if (autoSelect) {
          // Chỉ 1 lựa chọn và đang chọn đúng nó ⇒ khoá (không cho bấm X); danh sách đổi thành nhiều lựa chọn ⇒ mở
          const single = opts.length === 1 && (isEmptyValue(current) || String(current) === String(opts[0].value));
          const had = this.singleOptionLocked.has(f.fieldKey);
          if (single !== had) {
            if (single) {
              this.singleOptionLocked.add(f.fieldKey);
            } else {
              this.singleOptionLocked.delete(f.fieldKey);
            }
            this.applyReadonlyRules(doc);
          }
        }
      });
  }

  /**
   * md 08 (dòng 60): Tên hàng mặc định mặt hàng đầu của hợp đồng — ô không bắt buộc nên engine không tự chọn. Tự điền không phát
   * sự kiện ⇒ nạp lại bảng chỉ tiêu theo mặt hàng vừa chọn. Bản ghi đã có Tên hàng (Sửa) giữ nguyên.
   */
  private fillVtGoodsDefault(doc: DocType, f: { fieldKey: string }, widget: string, opts: { value: unknown }[], current: unknown): void {
    if (
      this.vtUi() &&
      f.fieldKey === QUALITY_VT_GOODS_KEY &&
      widget === 'SELECT' &&
      !this.formLocked() &&
      opts.length > 0 &&
      isEmptyValue(current)
    ) {
      this.autoFill(doc, f.fieldKey, this.toControlValue(widget, opts[0].value));
      this.reloadSourceGrids(doc, f.fieldKey);
    }
  }

  /**
   * Hệ thống tự điền một ô (không phải người dùng gõ): KHÔNG xoá ô con đang có giá trị — mở bản ghi cũ mà xoá
   * thì lần lưu sau ghi đè mất dữ liệu đã lưu. Chỉ nạp lại danh sách của ô con theo giá trị mới.
   */
  private autoFill(doc: DocType, fieldKey: string, value: unknown): void {
    for (const form of this.getForms()) {
      const control = form.get(fieldKey);
      if (control) {
        control.setValue(value, { emitEvent: false });
        this.lastFieldValues = { ...this.lastFieldValues, [fieldKey]: value };
        this.formValueTick.update((n) => n + 1);
        this.reloadDependents(doc, fieldKey, this.getRawValues(), false);
        // lastFieldValues đã nhận giá trị mới ⇒ onFormValuesChanged không thấy ô ẩn đổi: chép sang ô đích ngay tại đây (PM-778)
        this.copySamplingMinutesValues(doc, [fieldKey], this.getRawValues());
        // setValue không phát sự kiện ⇒ DEFAULT_EXPR trỏ tới ô vừa tự điền (vd Căn cứ pháp lý ← LEGAL_BASIS_AUTO) phải tính ngay
        this.applyDefaultExpressions(doc);
        this.cdr.detectChanges();
        return;
      }
    }
  }

  /**
   * Cây tiến trình điền Số QĐ của nhánh theo khoá DECISION_NO; biểu mẫu khai ô liên kết vai DECISION bằng khoá khác
   * (vd "Số QĐ giao NV nhập hàng" của Lệnh nhập kho) ⇒ chuyển giá trị sang ô đó.
   */
  private remapDecisionPrefill(doc: DocType, pending: Record<string, unknown> | null): Record<string, unknown> | null {
    const value = pending?.[TREE_DECISION_PREFILL_KEY];
    const fields = doc.fields ?? [];
    if (!pending || isEmptyValue(value) || fields.some((f) => f.fieldKey === TREE_DECISION_PREFILL_KEY)) {
      return pending;
    }
    const link = fields.find((f) => (f.linkType ?? '').toUpperCase() === DECISION_LINK_TYPE);
    if (!link) {
      return pending;
    }
    const { [TREE_DECISION_PREFILL_KEY]: _moved, ...rest } = pending;
    return { ...rest, [link.fieldKey]: value };
  }

  /**
   * Giá trị đang có mà không còn trong danh sách (bản ghi cũ, hoặc chưa có ô cha để lọc) vẫn phải hiện —
   * ô chọn chỉ vẽ được giá trị có trong options, thiếu là ô trống dù form vẫn giữ giá trị.
   */
  private keepCurrentValue(fieldKey: string, opts: { label: string; value: any }[]): { label: string; value: any }[] {
    const current = this.getRawValues()[fieldKey];
    if (isEmptyValue(current) || Array.isArray(current) || opts.some((o) => String(o.value) === String(current))) {
      return opts;
    }
    return [...opts, { value: current, label: String(current) }];
  }

  /** Đăng ký lại valueChanges cho mọi FormGroup hiện có (gọi sau mỗi lần form dựng lại). */
  private watchForms(): void {
    this.unwatchForms();
    this.formSubs = this.getForms().map((form) => form.valueChanges.subscribe(() => this.onFormValuesChanged()));
    this.lastFieldValues = this.getRawValues();
    this.formValueTick.update((n) => n + 1);
  }

  private unwatchForms(): void {
    for (const sub of this.formSubs) {
      sub.unsubscribe();
    }
    this.formSubs = [];
  }

  /** Biên bản bàn giao hồ sơ (MD): ô số chỉ nhận chữ số; Khối lượng mỗi mẫu tối đa 2 chữ số thập phân. */
  private cleanHandoverNumbers(doc: DocType, now: Record<string, unknown>): void {
    if (qualityKind(doc) !== 'HANDOVER') {
      return;
    }
    for (const field of doc.fields ?? []) {
      const key = field.fieldKey;
      if (String(field.widget ?? '').toUpperCase() !== 'NUMBER' || isEmptyValue(now[key]) || !this.isFieldDirty(key)) {
        continue;
      }
      const cleaned = cleanNumberInput(now[key], HANDOVER_DECIMAL_FIELDS.has(key) ? 2 : 0);
      if (cleaned !== String(now[key])) {
        now[key] = cleaned;
        this.setFieldValue(key, cleaned, false);
      }
    }
  }

  /**
   * Biên bản bàn giao hồ sơ (MD): đổi Điểm kho ⇒ bỏ cán bộ của điểm kho cũ ở bảng Đại diện Điểm kho, danh sách chọn tự
   * nạp lại theo Điểm kho mới. Lần nạp bản ghi (giá trị trước còn trống) không xoá.
   */
  private resetWarehouseRepsOnSiteChange(doc: DocType, changed: string[], previous: Record<string, unknown>): void {
    if (
      qualityKind(doc) === 'HANDOVER' &&
      changed.includes('WAREHOUSE_ID') &&
      !isEmptyValue(previous['WAREHOUSE_ID']) &&
      (this.gridRows()['WAREHOUSE_REPS'] ?? []).some((row) => !isEmptyValue(row['MEMBER_NAME']))
    ) {
      this.gridRows.update((rows) => ({ ...rows, WAREHOUSE_REPS: [{}] }));
    }
  }

  /** Gom các trường WIDGET = 'PREVIEW' theo ô cha (DEPENDS_ON). */
  private groupPreviewFieldsByParent(doc: DocType): Map<string, DocTypeField[]> {
    const byParent = new Map<string, DocTypeField[]>();
    for (const f of doc.fields ?? []) {
      if ((f.widget || '').toUpperCase() === 'PREVIEW') {
        const parentKey = parseFieldKeys(f.dependsOn)[0];
        if (parentKey) {
          const list = byParent.get(parentKey) ?? [];
          list.push(f);
          byParent.set(parentKey, list);
        }
      }
    }
    return byParent;
  }

  private reloadHandoverDossierIfChanged(doc: DocType, changed: string[], now: Record<string, any>): void {
    if (
      qualityHandoverRefApplies(doc.code) &&
      changed.includes(QUALITY_HANDOVER_REF_FIELD) &&
      this.isFieldDirty(QUALITY_HANDOVER_REF_FIELD)
    ) {
      this.loadHandoverDossier(doc, String(now[QUALITY_HANDOVER_REF_FIELD] ?? '').trim());
    }
  }

  /**
   * Phiếu kiểm tra chất lượng (md 02): chọn "Theo biên bản bàn giao hồ sơ số" ⇒ bảng HỒ SƠ KÈM THEO được thay bằng toàn bộ
   * chứng từ của biên bản đó. Bấm × (số trống) chỉ xoá số biên bản, giữ nguyên các dòng đã điền. Phản hồi của lượt chọn
   * cũ về muộn bị bỏ.
   */
  private loadHandoverDossier(doc: DocType, docNo: string): void {
    const seq = ++this.handoverDossierSeq;
    if (!docNo || this.formLocked()) {
      return;
    }
    this.documentDynamicService.getHandoverDossierRows(docNo).subscribe({
      next: (result) => {
        const g = this.dynamicGrids().find((grid: any) => grid.gridKey === QUALITY_HANDOVER_REF_GRID);
        if (!g || this.selectedDoc?.code !== doc.code || this.handoverDossierSeq !== seq) {
          return;
        }
        this.gridRows.update((prev) => ({ ...prev, [g.gridKey]: toGridRows(g.cols, result) }));
        this.loadGridRemoteOptions(doc, (col) => (g.cols || []).includes(col));
        this.applyDefaultExpressions(doc, true);
        this.cdr.detectChanges();
      },
      // Lỗi đã được AppInterceptor hiện toast — giữ nguyên bảng đang có
      error: () => undefined,
    });
  }

  /**
   * Phiếu kiểm nghiệm (md 03, DTNN_2026_PM-778): chọn "Theo Biên bản lấy mẫu số" ⇒ ô ẩn tự điền lấy vị trí lấy mẫu / số QĐ
   * của biên bản; chép sang ô người dùng chọn (ô cây Địa điểm bảo quản, Số quyết định) để dây chuyền phụ thuộc chạy như
   * khi tự chọn. Ô đích khoá bằng READONLY_WHEN của cấu hình. Bỏ biên bản (ô ẩn trống) thì giữ giá trị đã điền.
   */
  private copySamplingMinutesValues(doc: DocType, changed: readonly string[], now: Record<string, unknown>): void {
    if (qualityKind(doc) !== 'LAB') {
      return;
    }
    for (const [source, target] of Object.entries(LAB_SAMPLING_MINUTES_COPY)) {
      const value = now[source];
      if (!changed.includes(source) || isEmptyValue(value) || fieldValueKey(value) === fieldValueKey(now[target])) {
        continue;
      }
      if (!this.formLocked()) {
        this.setFieldValue(target, value);
      }
    }
  }

  /** Một ô đổi ⇒ xử lý phụ thuộc, mặc định, READONLY_WHEN và VISIBLE_WHEN. */
  private onFormValuesChanged(): void {
    const doc = this.renderedDoc;
    if (!doc) {
      return;
    }
    const now = this.getRawValues();
    const labStyleDoc = qualityKind(doc) === 'LAB' || qualityLabStyleDocApplies(doc.code);
    if (labStyleDoc && this.isFieldDirty('INSPECTION_TIMES')) {
      const { value: cleaned, stripped } = cleanInspectionTimes(now['INSPECTION_TIMES']);
      if (stripped) {
        now['INSPECTION_TIMES'] = cleaned;
        this.setFieldValue('INSPECTION_TIMES', cleaned, false);
        if (qualityKind(doc) === 'LAB') {
          this.toastService.warn(QUALITY_INSPECTION_TIMES_NOTICE);
        } else {
          // Phiếu kiểm tra chất lượng (md): ô viền đỏ + dải thông báo đầu form, tự mất khi nhập lại đúng
          this.formNotice.set(QUALITY_INSPECTION_TIMES_NOTICE);
          this.flagInvalidField('INSPECTION_TIMES');
        }
      } else if (this.formNotice() === QUALITY_INSPECTION_TIMES_NOTICE) {
        this.formNotice.set(null);
      }
    }
    this.cleanHandoverNumbers(doc, now);
    const changed = Object.keys(now).filter((k) => fieldValueKey(now[k]) !== fieldValueKey(this.lastFieldValues[k]));
    this.copySamplingMinutesValues(doc, changed, now);
    const previous = this.lastFieldValues;
    if (
      labStyleDoc &&
      changed.includes('CRITERIA_BASIS') &&
      this.isFieldDirty('CRITERIA_BASIS') &&
      previous['CRITERIA_BASIS'] &&
      previous['CRITERIA_BASIS'] !== now['CRITERIA_BASIS'] &&
      ['CRITERIA', 'CRITERIA_SENSORY', 'CRITERIA_TECH'].some((key) =>
        (this.gridRows()[key] ?? []).some((row) => enteredQualityCriterion(row) || row['CRITERIA_VALUE']),
      )
    ) {
      const next = now['CRITERIA_BASIS'];
      this.setFieldValue('CRITERIA_BASIS', previous['CRITERIA_BASIS'], false);
      this.dialogService
        .openDialog(DialogConfirmComponent, {
          title: 'Đổi nguồn chỉ số chất lượng',
          description: 'Đổi nguồn chỉ số chất lượng sẽ xóa các chỉ tiêu/kết quả đã nhập. Tiếp tục?',
          iconType: DIALOG_ICON_ENUM.WARNING,
          btnCancelLabel: 'Hủy',
          btnConfirmLabel: 'Tiếp tục',
          submitHandler: (ref: DynamicDialogRef) => {
            ref.close(true);
            this.gridRows.update((rows) => ({ ...rows, CRITERIA: [], CRITERIA_SENSORY: [{}], CRITERIA_TECH: [{}] }));
            this.setFieldValue('CONCLUSION_MANUAL', '', false);
            this.setFieldValue('CRITERIA_BASIS', next);
          },
          closeHandler: (ref: DynamicDialogRef) => ref.close(false),
        })
        .subscribe();
      return;
    }
    if (qualityKind(doc) === 'LAB' && changed.includes('CONCLUSION') && this.isFieldDirty('CONCLUSION')) {
      this.setFieldValue('CONCLUSION_MANUAL', '1', false);
    }
    if (
      qualityKind(doc) &&
      changed.some((key) =>
        ['QUALITY_LOCATION_ID', 'WAREHOUSE_ID', 'STOREHOUSE_ID', 'COMPARTMENT_ID', 'LOT_ID'].includes(key),
      )
    ) {
      this.gridRows.update((rows) => ({ ...rows, ...(qualityKind(doc) === 'LAB' ? { DOSSIER_DOC: [] } : {}) }));
    }
    this.resetWarehouseRepsOnSiteChange(doc, changed, previous);
    this.reloadHandoverDossierIfChanged(doc, changed, now);
    this.lastFieldValues = now;
    for (const key of changed) {
      if ((doc.fields ?? []).some((field) => field.fieldKey === key && field.defaultExpr) && this.isFieldDirty(key)) {
        this.manualDefaultOverrides.add(key);
      }
      this.reloadDependents(doc, key, now, true);
    }
    if (changed.length > 0) {
      this.scheduleLookups(doc, changed);
      this.revalidateRuleDependents(changed);
      this.applyDefaultExpressions(doc);
      this.applyReadonlyRules(doc);
      this.formValueTick.update((n) => n + 1);
      this.cdr.detectChanges();
    }
  }

  /**
   * Người dùng nhập/đổi trường kích hoạt của một cấu hình "Lấy dữ liệu ngoài" (DOC_TYPE_LOOKUP) ⇒ hẹn gọi API.
   * Chỉ tính ô `dirty` (do người dùng gõ): nạp bản ghi, giá trị mặc định hay ô được lookup khác điền không bật dirty,
   * nên mở lại chứng từ KEEP_SNAPSHOT không gọi lại API và các lookup không dây chuyền nhau.
   */
  private scheduleLookups(doc: DocType, changedKeys: string[]): void {
    if (this.applyingLookup || this.formLocked()) {
      return;
    }
    for (const key of changedKeys) {
      const lookup = findLookupFor(doc.lookups, key);
      if (!lookup || !this.isFieldDirty(key) || !isLookupApplicable(lookup, this.currentValues())) {
        continue;
      }
      this.registerLookupCleanup();
      clearTimeout(this.lookupTimers.get(key));
      this.lookupTimers.set(
        key,
        setTimeout(() => {
          this.lookupTimers.delete(key);
          this.runLookup(doc, lookup);
        }, LOOKUP_DEBOUNCE_MS),
      );
    }
  }

  private registerLookupCleanup(): void {
    if (!this.lookupCleanupRegistered) {
      this.lookupCleanupRegistered = true;
      this.destroyRef.onDestroy(() => this.clearLookupTimers());
    }
  }

  private clearLookupTimers(): void {
    for (const timer of this.lookupTimers.values()) {
      clearTimeout(timer);
    }
    this.lookupTimers.clear();
    // Tăng số thứ tự để phản hồi đang bay của form cũ bị bỏ
    for (const key of this.lookupSeq.keys()) {
      this.lookupSeq.set(key, (this.lookupSeq.get(key) ?? 0) + 1);
    }
  }

  /** Gọi BE lấy dữ liệu ngoài theo giá trị hiện tại của trường kích hoạt rồi điền form. Lỗi: AppInterceptor đã báo. */
  private runLookup(doc: DocType, lookup: DocLookupConfig): void {
    const key = lookup.triggerField;
    const raw = this.getRawValues()[key];
    const value = this.lookupValueText(raw);
    if (isEmptyValue(raw) || !value) {
      return;
    }
    const seq = (this.lookupSeq.get(key) ?? 0) + 1;
    this.lookupSeq.set(key, seq);
    const values: Record<string, string> = {};
    for (const [k, v] of Object.entries(this.getRawValues())) {
      const text = this.lookupValueText(v);
      if (text) {
        values[k] = text;
      }
    }
    this.documentDynamicService.lookupExternalData(doc.code, key, value, values).subscribe({
      next: (result) => {
        if (seq === this.lookupSeq.get(key) && this.renderedDoc === doc) {
          this.applyLookupResult(doc, lookup, result);
        }
      },
      error: () => undefined,
    });
  }

  private lookupValueText(raw: unknown): string {
    if (raw instanceof Date) {
      return this.fromDate(raw);
    }
    if (Array.isArray(raw)) {
      return raw.join(',');
    }
    return scalarText(raw).trim();
  }

  /** Điền kết quả theo FILL_MODE vào các ô có trên form; ô không đổi được kiểu (vd số sai dạng) thì bỏ qua. */
  private applyLookupResult(doc: DocType, lookup: DocLookupConfig, result: DocLookupResult): void {
    const fieldByKey = new Map((doc.fields ?? []).map((f) => [f.fieldKey, f]));
    const plan = planLookupFill(
      result?.fillMode ?? lookup.fillMode,
      result?.values ?? {},
      this.getRawValues(),
      (key) =>
        key !== lookup.triggerField &&
        fieldByKey.has(key) &&
        !(
          isSourceDefaultExpr(fieldByKey.get(key)?.defaultExpr) &&
          (this.recordId() || evaluateReadonlyWhen(fieldByKey.get(key)?.readonlyWhen, this.currentValues()))
        ),
    );
    let filled = 0;
    this.applyingLookup = true;
    try {
      for (const [key, value] of Object.entries(plan)) {
        const field = fieldByKey.get(key);
        const control = toLookupControlValue(
          (field?.widget ?? '').toUpperCase(),
          (field as { dataType?: string } | undefined)?.dataType,
          value,
          (iso) => this.toDate(iso),
        );
        if (control !== null && control !== undefined) {
          this.setFieldValue(key, control);
          this.ensureOptionForCurrentValue(key);
          filled++;
        }
      }
    } finally {
      this.applyingLookup = false;
    }
    if (filled > 0) {
      this.toastService.success(`Đã lấy dữ liệu ngoài, điền ${filled} ô.`);
    } else if (Object.keys(result?.values ?? {}).length === 0) {
      this.toastService.warn('Không tìm thấy dữ liệu ngoài cho giá trị đã nhập.');
    }
  }

  /**
   * Ô tự động (LABEL nguồn SQL/API) vẽ bằng ô chọn bị khoá — chỉ hiện chữ khi giá trị nằm trong danh sách. Lookup điền
   * giá trị mới (vd Tên hàng theo Lô) mà danh sách không có thì ô trống dù form đã giữ giá trị ⇒ thêm giá trị vào danh sách.
   */
  private ensureOptionForCurrentValue(key: string): void {
    const item = this.dynamicFormConfig().find((it) => it.key === key);
    if (!item || (item.type !== DynamicFieldTypes.SELECT && item.formControlTemplate !== this.describedSelectTemplate)) {
      return;
    }
    const current = (item.options ?? []) as { label: string; value: any }[];
    const kept = this.keepCurrentValue(key, current);
    if (kept !== current) {
      this.applyFieldOptions((k) => k === key, kept);
    }
  }

  /**
   * Mở SỬA chứng từ đã lập (DOC_TYPE_LOOKUP.ON_EDIT_MODE): KEEP_SNAPSHOT (mặc định) giữ số liệu đã lưu — không gọi API;
   * REFETCH gọi lại API mỗi lần mở; ASK hỏi người dùng trước. Chỉ khi form sửa được.
   */
  private applyLookupsOnOpen(doc: DocType): void {
    if (!this.recordId() || this.formLocked()) {
      return;
    }
    const values = this.getRawValues();
    for (const lookup of doc.lookups ?? []) {
      if (
        findLookupFor(doc.lookups, lookup.triggerField) !== lookup ||
        isEmptyValue(values[lookup.triggerField]) ||
        !isLookupApplicable(lookup, this.currentValues())
      ) {
        continue;
      }
      const mode = lookupEditMode(lookup);
      if (mode === LOOKUP_ON_EDIT.refetch) {
        this.runLookup(doc, lookup);
      } else if (mode === LOOKUP_ON_EDIT.ask) {
        this.dialogService
          .openDialog(DialogConfirmComponent, {
            title: 'Cập nhật dữ liệu ngoài',
            description: `Lấy lại dữ liệu từ hệ thống ngoài theo "${lookup.triggerField}"? Số liệu đã lập có thể bị thay đổi.`,
            iconType: DIALOG_ICON_ENUM.WARNING,
            btnCancelLabel: 'Giữ số liệu đã lưu',
            btnConfirmLabel: 'Lấy lại',
            submitHandler: (dialogRef: DynamicDialogRef) => {
              dialogRef.close(true);
              this.runLookup(doc, lookup);
            },
            closeHandler: (dialogRef: DynamicDialogRef) => dialogRef.close(false),
          })
          .subscribe();
      }
    }
  }

  /**
   * Ô `key` vừa đổi ⇒ nạp lại các ô con; `clear` (người dùng đổi) thì xoá giá trị con trước. Ô cây tiến trình điền sẵn
   * và khoá (vd Số QĐ cấp trên khi lập QĐ đầu nhánh) giữ nguyên: người dùng không chọn lại được nên xoá là lưu rỗng.
   */
  private reloadDependents(doc: DocType, key: string, values: FieldValues, clear: boolean): void {
    for (const f of doc.fields ?? []) {
      if (!parseFieldKeys(f.dependsOn).includes(key)) {
        continue;
      }
      const keepSnapshot = !!this.recordId() && isSourceDefaultExpr(f.defaultExpr);
      const treeLocked = this.treeLockedKeys.has(f.fieldKey);
      if (clear && !keepSnapshot && !treeLocked && f.clearOnParentChange !== 0 && !isEmptyValue(values[f.fieldKey])) {
        this.setFieldValue(f.fieldKey, null); // phát valueChanges ⇒ dây chuyền xuống cháu
      }
      if (this.isRemoteHeaderField(f)) {
        this.loadFieldOptions(doc, f);
      }
    }
    this.onHeaderChangedForGrids(doc, key, clear);
  }

  private setFieldValue(fieldKey: string, value: unknown, emitEvent = true): void {
    for (const form of this.getForms()) {
      const control = form.get(fieldKey);
      if (control) {
        control.setValue(value, { emitEvent });
        return;
      }
    }
  }

  private isFieldDirty(fieldKey: string): boolean {
    return this.getForms().some((form) => !!form.get(fieldKey)?.dirty);
  }

  /**
   * Áp dụng DEFAULT_EXPR cho chứng từ tạo mới; biểu thức tổng hợp (ROW_COUNT/SUM/COUNT_IF/TEXT…) được tính lại mỗi khi form
   * hoặc lưới đổi, kể cả khi sửa bản ghi đã có (vd Ấn định số thứ hàng theo số dòng hàng hoá, thanh tổng hợp chỉ tiêu).
   */
  private applyDefaultExpressions(doc: DocType, aggregateOnly = false): void {
    this.syncQualityLabels();
    this.syncQualitySummary();
    // Bản ghi đã có, lượt gọi do đổi ô/mở form: chỉ tính lại ô tổng hợp người dùng không tự sửa được (như BE khi lưu), ô sửa được
    // giữ số đã lưu — lưới đổi (aggregateOnly) thì tính lại như cũ
    const lockedOnly = !aggregateOnly && !!this.recordId();
    const onlyAggregates = aggregateOnly || lockedOnly;
    const visibleGrid = (gridKey: string) => this.visibleGridKeys().has(gridKey);
    const values = this.currentValues();
    const changed: string[] = [];
    for (const field of doc.fields ?? []) {
      const expr = field.defaultExpr;
      if (!expr || this.manualDefaultOverrides.has(field.fieldKey)) {
        continue;
      }
      const aggregate = isAggregateDefaultExpr(expr);
      if ((onlyAggregates && !aggregate) || !(aggregate || isEmptyValue(values[field.fieldKey]))) {
        continue;
      }
      if (lockedOnly && (field.widget ?? '').toUpperCase() !== 'LABEL' && !isAlwaysHidden(field.visibleWhen)) {
        continue;
      }
      const raw = evaluateDefaultExpr(expr, values, this.gridRows(), visibleGrid);
      // Ô chọn có mã dạng chuỗi (vd Năm '2026'): CURRENT_YEAR trả số nên phải đổi sang chuỗi mới khớp lựa chọn.
      const value = typeof raw === 'number' && field.widget === 'SELECT' ? String(raw) : raw;
      if (value !== undefined && fieldValueKey(value) !== fieldValueKey(values[field.fieldKey])) {
        this.setFieldValue(field.fieldKey, value, false);
        values[field.fieldKey] = value;
        this.lastFieldValues = { ...this.lastFieldValues, [field.fieldKey]: value };
        changed.push(field.fieldKey);
      }
    }
    for (const key of changed) {
      this.refreshAutoDependents(doc, key);
    }
  }

  /**
   * Ô vừa được TÍNH (DEFAULT_EXPR, vd Tổng SL = SUM lưới) đổi giá trị mà không phát valueChanges ⇒ ô nguồn phụ thuộc nó
   * phải tính lại: ô tự động (LABEL) xoá giá trị cũ rồi nạp lại để nhận kết quả mới (vd BBDC Thành tiền = Tổng SL × Đơn giá —
   * G2 #8 / G1-1: lưới nạp từ PNK sau khi Thành tiền đã tính với Tổng SL = 0, lưu bị BE chặn "không khớp nguồn").
   * Ô người dùng chọn chỉ nạp lại danh sách, không xoá. Bản đã lưu giữ ảnh chụp SOURCE_VALUE().
   */
  private refreshAutoDependents(doc: DocType, key: string): void {
    for (const f of doc.fields ?? []) {
      const dependent = parseFieldKeys(f.dependsOn).includes(key) && this.isRemoteHeaderField(f);
      if (!dependent) {
        continue;
      }
      const keepSnapshot = !!this.recordId() && isSourceDefaultExpr(f.defaultExpr);
      if ((f.widget || '').toUpperCase() === 'LABEL' && !keepSnapshot) {
        this.setFieldValue(f.fieldKey, null, false);
      }
      this.loadFieldOptions(doc, f);
    }
  }

  /** READONLY_WHEN là trạng thái động; phải disable FormControl thật để mọi widget cùng tuân theo. */
  private applyReadonlyRules(doc: DocType): void {
    const values = this.currentValues();
    for (const field of doc.fields ?? []) {
      const widget = (field.widget ?? '').toUpperCase();
      const readonly =
        this.formLocked() ||
        widget === 'LABEL' ||
        field.isLocked === 1 ||
        this.singleOptionLocked.has(field.fieldKey) ||
        this.treeLockedKeys.has(field.fieldKey) ||
        evaluateReadonlyWhen(field.readonlyWhen, values);
      for (const form of this.getForms()) {
        const control = form.get(field.fieldKey);
        if (!control) {
          continue;
        }
        if (readonly && control.enabled) {
          control.disable({ emitEvent: false });
        } else if (!readonly && control.disabled) {
          control.enable({ emitEvent: false });
        }
        break;
      }
    }
    this.applyDateCompareBounds(doc);
  }

  /**
   * Luật COMPARE giữa 2 ô ngày (vd Ngày ký lệnh ≥ Ngày lập) ⇒ lịch của ô bị so không cho chọn vượt ô kia; gộp với
   * ngưỡng TODAY (luật MIN/MAX), lấy ngưỡng chặt hơn. BE vẫn kiểm khi lưu.
   */
  private applyDateCompareBounds(doc: DocType): void {
    const rules = this.activeRules(doc);
    const values = this.getRawValues();
    const items = this.dynamicFormConfig();
    let changed = false;
    for (const item of items) {
      if (item.type !== DynamicFieldTypes.DATE) {
        continue;
      }
      const bounds = dateBoundsOf(item.key, rules, values);
      const props = item.props ?? {};
      if (sameDay(props['minDate'], bounds.min) && sameDay(props['maxDate'], bounds.max)) {
        continue;
      }
      item.props = { ...props, minDate: bounds.min ?? undefined, maxDate: bounds.max ?? undefined };
      changed = true;
    }
    if (changed) {
      this.dynamicFormConfig.set([...items]);
      this.cdr.detectChanges();
    }
  }

  /** Giá trị mọi ô, KỂ CẢ ô bị khoá (`form.value` bỏ qua control disabled — mọi ô LABEL). */
  private getRawValues(): FieldValues {
    return Object.assign({}, ...this.getForms().map((form) => form.getRawValue()));
  }

  /** Nhóm hàng truyền từ thanh tab Lương thực / Muối (qua `?goodsGroup=`), không fallback. */
  private currentGoodsGroup(): string | null {
    return this.route.snapshot.queryParamMap.get('goodsGroup')?.trim().toUpperCase() || null;
  }

  private withAmbientParams(params: Record<string, string> | null): Record<string, string> | null {
    if (params === null) {
      return null;
    }
    const res: Record<string, string> = { ...params };
    const goodsGroup = this.currentGoodsGroup();
    if (goodsGroup) {
      res['goodsGroup'] = goodsGroup;
      res['categoryCode'] = goodsGroup;
    }
    return res;
  }

  /**
   * Giá trị dùng cho DEPENDS_ON/VISIBLE_WHEN/READONLY_WHEN. Ngoài field của form còn có ngữ cảnh chuẩn
   * để cùng một cấu hình phân biệt màn, chế độ thêm/sửa và đường vào trực tiếp/từ quy trình.
   */
  private currentValues(): FieldValues {
    const values = this.getRawValues();
    const explicitEntrySource = this.route.snapshot.queryParamMap.get('entrySource')?.trim().toUpperCase();
    const menuCode = this.activeMenuCode();
    const goodsGroup = this.currentGoodsGroup();
    // Nhóm hàng đang chọn ở thanh ngữ cảnh thắng `?goodsGroup=`; CATEGORY_CODES = các mã GOODS_CATEGORY của nhóm (AP_DOMAIN.VALUE).
    // Không còn suy `GOODS_CLASS` theo tiền tố mã loại hàng.
    const selectedGroup = this.ctx.selectedGoods();
    const categoryCode = selectedGroup ?? goodsGroup;
    // Nhóm chưa có VALUE (hoặc màn nhúng chưa nạp nhóm) ⇒ chính mã nhóm — cùng cách BE (CategoryCodesResolver).
    const categoryCodes = selectedGroup ? this.ctx.selectedCategoryCodes().join(',') || selectedGroup : goodsGroup;
    const fallback: FieldValues = {
      [PROCESS_INSTANCE_FIELD_KEY]: this.routeProcessInstanceId(),
      CATEGORY_CODE: categoryCode,
      CATEGORY_CODES: categoryCodes,
      METHOD: this.ctx.selectedMethod(),
      MENU_CODE: menuCode,
      FORM_MODE: this.recordId() ? 'EDIT' : 'CREATE',
      ENTRY_SOURCE: explicitEntrySource || (this.routeProcessInstanceId() || menuCode ? 'WORKFLOW' : 'DIRECT'),
      DIRECTION: this.currentDirection().toUpperCase(),
      ...(goodsGroup ? { GOODS_GROUP: goodsGroup, goodsGroup } : {}),
    };
    for (const [key, value] of Object.entries(fallback)) {
      if (isEmptyValue(values[key]) && !isEmptyValue(value)) {
        values[key] = value;
      }
    }
    if (goodsGroup) {
      values['GOODS_GROUP'] = goodsGroup;
      values['goodsGroup'] = goodsGroup;
      values['CATEGORY_CODE'] = categoryCode;
      values['CATEGORY_CODES'] = categoryCodes;
    }
    return values;
  }

  private visibilityContext(): FieldValues {
    return this.currentValues();
  }

  /** Giá trị ban đầu: của bản ghi → mặc định cấu hình → ngữ cảnh mở form (lượt chạy). `''` cũng coi là chưa có. */
  private initialValue(field: any): unknown {
    if ((this.recordId() || this.cloneDraft) && isSourceDefaultExpr(field.defaultExpr)) {
      return field.value ?? '';
    }
    // Lập mới từ tab KTCL trước / sau: Loại kiểm tra theo tab thắng mặc định cấu hình (DEFAULT_EXPR '0' = Trước)
    const routeKind = field.fieldKey === IMPORT_DECISION_FIELD.inspectionKind ? this.routePhase() : null;
    if (routeKind) {
      return routeKind;
    }
    for (const v of [field.value, field.defaultValue]) {
      if (!isEmptyValue(v)) {
        return v;
      }
    }
    if (field.fieldKey === PROCESS_INSTANCE_FIELD_KEY && this.routeProcessInstanceId()) {
      return this.routeProcessInstanceId();
    }
    return field.value ?? field.defaultValue ?? '';
  }

  /**
   * DOC_ATTR lưu chuỗi: MULTISELECT / MULTITREESELECT là các mã cách nhau dấu phẩy ⇒ đổi lại thành mảng cho control;
   * DATE là `yyyy-MM-dd` ⇒ đổi lại thành Date (ô lịch hiển thị theo dd/mm/yy, không đọc được chuỗi ISO nên để trống).
   */
  private toControlValue(widgetUpper: string, value: unknown): unknown {
    // DOC_ATTR lưu ngày `yyyy-MM-dd`; datepicker cần Date (lưu lại đi qua toAttrValue → toApiDate)
    if (widgetUpper === 'DATE') {
      return value instanceof Date ? value : this.toDate(value);
    }
    if (this.usesDateTimePicker(widgetUpper)) {
      return parseDateTimeValue(value);
    }
    if ((widgetUpper === 'MULTISELECT' || widgetUpper === 'MULTITREESELECT') && typeof value === 'string') {
      return value
        .split(',')
        .map((v) => v.trim())
        .filter(Boolean);
    }
    if (widgetUpper === 'MULTITREESELECT' && !value) {
      return [];
    }
    if (
      (widgetUpper === 'SELECT' ||
        widgetUpper === 'LABEL' ||
        widgetUpper === 'RADIO' ||
        widgetUpper === 'TREESELECT') &&
      typeof value === 'number'
    ) {
      return String(value);
    }
    return value;
  }

  // ===== Thẻ PREVIEW dưới ô chọn (WIDGET = 'PREVIEW') ======================================================

  isFieldEmpty(value: unknown): boolean {
    return isEmptyValue(value);
  }

  isParentFieldVisible(parentKey: string): boolean {
    const doc = this.renderedDoc;
    if (!doc) {
      return true;
    }
    const field = (doc.fields ?? []).find((f) => f.fieldKey === parentKey);
    if (!field) {
      return true;
    }
    if (isAlwaysHidden(field.visibleWhen)) {
      return false;
    }
    if (field.visibleWhen?.trim()) {
      return evaluateVisibleWhen(field.visibleWhen, this.currentValues());
    }
    return true;
  }

  getRawFieldValue(key: string): unknown {
    this.formValueTick();
    for (const form of this.getForms()) {
      const control = form.get(key);
      if (control) {
        return control.value;
      }
    }
    return this.getRawValues()[key];
  }

  getParentDisplayLabel(parentKey: string, parentVal: unknown): string {
    if (isEmptyValue(parentVal)) {
      return '';
    }
    // md 08: thẻ ghi riêng Số hợp đồng / Ngày lập / Trích yếu ⇒ dòng đầu chỉ là số, không lặp nhãn gợi ý "số - ngày - trích yếu"
    if (this.vtUi()) {
      return String(parentVal);
    }
    const item = this.dynamicFormConfig().find((i) => i.key === parentKey);
    const opts = (item?.props?.options ?? item?.options) as { label: string; value: any }[] | undefined;
    if (opts && Array.isArray(opts)) {
      const match = opts.find((o) => String(o.value) === String(parentVal));
      if (match?.label) {
        return match.label;
      }
    }
    return String(parentVal);
  }

  getPreviewFieldDisplay(pf: DocTypeField): string {
    const rawVal = this.getRawFieldValue(pf.fieldKey);
    if (isEmptyValue(rawVal)) {
      return '';
    }
    const item = this.dynamicFormConfig().find((i) => i.key === pf.fieldKey);
    const opts = (item?.props?.options ?? item?.options) as { label: string; value: any }[] | undefined;
    if (opts && Array.isArray(opts)) {
      const match = opts.find((o) => String(o.value) === String(rawVal));
      if (match?.label) {
        return match.label;
      }
      if (opts.length === 1 && opts[0].label) {
        return opts[0].label;
      }
    }
    const str = String(rawVal).trim();
    const dateMatch = /^(\d{4})-(\d{2})-(\d{2})(?:[T\s].*)?$/.exec(str);
    if (dateMatch) {
      return `${dateMatch[3]}/${dateMatch[2]}/${dateMatch[1]}`;
    }
    return str;
  }

  // ===== Cột lưới có nguồn SQL / API ======================================================================
  // Ô cha của cột có thể là trường đầu form (vd Tỉnh ← Số QĐ) hoặc cột khác CÙNG DÒNG (vd Xã ← Tỉnh).
  // Cột theo dòng: danh sách cache theo (lưới, cột, giá trị ô cha) — mỗi dòng một tỉnh thì một danh sách xã.

  private rowParentKeys(g: any, col: any): string[] {
    return parseFieldKeys(col.dependsOn).filter((k) => (g.cols || []).some((c: any) => c.fieldKey === k));
  }

  /** Cột cha đang ẩn (VISIBLE_WHEN) không bắt buộc có giá trị — vd Chi cục ẩn ở cấp Bộ thì Số lượng vẫn nạp được. */
  private colParams(g: any, col: any, row?: Record<string, any>): Record<string, string> | null {
    const values = { ...this.currentValues(), ...row };
    const visible = new Set(this.visibleCols(g).map((c: any) => c.fieldKey));
    let keys = parseFieldKeys(col.dependsOn).filter(
      (k) => visible.has(k) || !(g.cols || []).some((c: any) => c.fieldKey === k),
    );
    // Nguồn hàng có thể dùng COALESCE(:DECISION_NO, :DOC_NO): cấp cao nhất chưa có QĐ cấp trên.
    if (col.fieldKey === 'GOODS_ID' && keys.includes('DOC_NO') && isEmptyValue(values['DECISION_NO'])) {
      keys = keys.filter((k) => k !== 'DECISION_NO');
    }
    return buildDependencyParams(keys, values, optionalFieldKeys(col.dependsOn));
  }

  /** Khoá cache LUÔN kèm tham số: ô cha đổi A → B mà phản hồi A về sau thì không đè được danh sách của B. */
  private colCacheKey(g: any, col: any, params: Record<string, string> | null): string {
    return `${sqlColOptionKey(g.gridKey, col.fieldKey)}::${JSON.stringify(params)}`;
  }

  private loadGridRemoteOptions(doc: DocType, onlyCol?: (col: any) => boolean): void {
    for (const g of this.dynamicGrids()) {
      for (const col of g.cols || []) {
        if (!isRemoteOptionSource(col.sourceKind) || (onlyCol && !onlyCol(col))) {
          continue;
        }
        if (this.rowParentKeys(g, col).length > 0) {
          for (const row of this.gridRows()[g.gridKey] || []) {
            this.ensureColOptions(doc, g, col, row);
          }
        } else {
          this.ensureColOptions(doc, g, col, undefined, true);
        }
      }
    }
  }

  private ensureColOptions(doc: DocType, g: any, col: any, row?: Record<string, any>, force = false): void {
    const params = this.colParams(g, col, row);
    const cacheKey = this.colCacheKey(g, col, params);
    if (params === null) {
      this.gridColOptions.update((prev) => ({ ...prev, [cacheKey]: [] }));
      return;
    }
    const cached = this.gridColOptions()[cacheKey];
    if (!force && cached) {
      this.autoFillCol(doc, g, col, row, cacheKey, cached);
      return;
    }
    this.documentDynamicService
      .getRemoteFieldOptions(doc.code, col.fieldKey, g.gridKey, this.withAmbientParams(params))
      .subscribe((opts) => {
        if (this.selectedDoc?.code !== doc.code) {
          return;
        }
        this.gridColOptions.update((prev) => ({ ...prev, [cacheKey]: opts }));
        this.autoFillCol(doc, g, col, row, cacheKey, opts);
        this.cdr.detectChanges();
      });
  }

  /**
   * Cột tự động (LABEL) có đúng một lựa chọn ⇒ điền vào ô còn trống, giống ô LABEL đầu form.
   * Không đè ô đã có giá trị (mở bản ghi cũ); `row` rỗng = cột chỉ phụ thuộc đầu form ⇒ áp mọi dòng.
   */
  private autoFillCol(
    doc: DocType,
    g: any,
    col: any,
    row: Record<string, any> | undefined,
    cacheKey: string,
    opts: { label: string; value: any }[],
  ): void {
    const widget = (col.widget || '').toUpperCase();
    // Ô chọn bắt buộc lọc theo ô cha mà chỉ còn 1 lựa chọn (vd hợp đồng chỉ có 1 tên hàng) ⇒ chọn sẵn như ô LABEL
    const autoSelect = widget === 'SELECT' && !!col.isRequired && parseFieldKeys(col.dependsOn).length > 0;
    // Ô nhập số có nguồn SQL/API (vd Tổng số lượng nhập lấy sẵn từ QĐ cấp trên): điền gợi ý vào ô trống, người dùng vẫn sửa được
    const autoNumber = widget === 'NUMBER' && isRemoteOptionSource(col.sourceKind);
    // Ô chữ / ngày khai DEFAULT_EXPR = SOURCE_VALUE() của chứng từ bật riêng (BBLM: Tên nhà thầu, Ngày kết thúc nhập theo biên bản
    // nhập đầy kho của lô): điền gợi ý như ô số; chế độ Xem không điền để không hiện số liệu chưa lưu
    const autoSuggest = isSourceSuggestCol(doc.code, col) && !this.formLocked();
    if (
      (widget !== 'LABEL' && !autoSelect && !autoNumber && !autoSuggest) ||
      opts.length !== 1 ||
      isEmptyValue(opts[0].value)
    ) {
      return;
    }
    let filled = false;
    for (const r of row ? [row] : this.gridRows()[g.gridKey] || []) {
      // Ô cha của dòng đã đổi trong lúc chờ phản hồi ⇒ danh sách này không còn là của dòng đó
      if (!isEmptyValue(r[col.fieldKey]) || this.colCacheKey(g, col, this.colParams(g, col, r)) !== cacheKey) {
        continue;
      }
      r[col.fieldKey] = opts[0].value;
      this.cascadeRow(doc, g, r, col.fieldKey);
      if (col.fieldKey === SIGNER_GROUP_KEY && this.signerDefaultPending.delete(r)) {
        tickIfFirstOfGroup(this.gridRows()[g.gridKey] || [], r);
      }
      filled = true;
    }
    if (filled) {
      this.gridRows.update((prev) => ({ ...prev }));
    }
  }

  /**
   * Trường đầu form đổi ⇒ cột lưới phụ thuộc nó: xoá giá trị mọi dòng (người dùng đổi + CLEAR_ON_PARENT_CHANGE),
   * dây chuyền xuống các cột cùng dòng phụ thuộc cột vừa xoá, rồi nạp lại danh sách.
   */
  private onHeaderChangedForGrids(doc: DocType, key: string, clear: boolean): void {
    let cleared = false;
    for (const g of this.dynamicGrids()) {
      const cols = (g.cols || []).filter(
        (col: any) => parseFieldKeys(col.dependsOn).includes(key) && !this.rowParentKeys(g, col).includes(key),
      );
      for (const col of cols) {
        if (clear && col.clearOnParentChange !== 0) {
          cleared = this.clearColInAllRows(doc, g, col) || cleared;
        }
        if (isRemoteOptionSource(col.sourceKind)) {
          this.loadGridRemoteOptions(doc, (c) => c === col);
        }
      }
    }
    if (cleared) {
      this.gridRows.update((prev) => ({ ...prev }));
    }
    if (clear) {
      this.reloadSourceGrids(doc, key);
    } else {
      this.seedSourceGrids(doc, key);
    }
  }

  // ===== Lưới có nguồn (SOURCE_KIND = 'SQL') — xem utils/grid-row-source.util.ts ======================================

  /**
   * Thêm mới: lưới có nguồn còn trống và đủ ô cha (không cần ô cha = 3 dòng mặc định…) ⇒ sinh sẵn dòng. `parentKey`: chỉ
   * lưới nhận ô đó làm ô cha — gọi khi HỆ THỐNG điền ô cha (cây tiến trình điền sẵn + khoá Số HĐ, ô chỉ 1 lựa chọn tự chọn):
   * người dùng không đổi được ô cha nên không có lượt "đổi ô cha" nào để nạp lưới (G2 #1 BBKTSL/BBKTNQ lập từ cây).
   */
  private seedSourceGrids(doc: DocType, parentKey?: string): void {
    if (this.recordId() || this.formLocked()) {
      return; // Sửa/Xem: giữ nguyên dòng đã lưu, chỉ sinh lại khi người dùng đổi ô cha
    }
    for (const g of this.dynamicGrids()) {
      if (
        isSqlSourceGrid(g) &&
        (!parentKey || isGridSourceParent(g, parentKey)) &&
        (this.gridRows()[g.gridKey] || []).length === 0
      ) {
        this.loadSourceGridRows(doc, g, true);
      }
    }
  }

  /** Người dùng đổi ô đầu form `key` ⇒ sinh lại dòng các lưới có nguồn nhận ô này làm ô cha. */
  private reloadSourceGrids(doc: DocType, key: string): void {
    if (this.formLocked()) {
      return;
    }
    for (const g of this.dynamicGrids()) {
      if (isGridSourceParent(g, key)) {
        this.loadSourceGridRows(doc, g, false);
      }
    }
  }

  /**
   * Gọi `grid-rows` rồi đổ vào lưới, giữ phần người dùng đã nhập ở dòng còn trong nguồn (mergeSourceRows).
   * Mọi ô cha đều trống: lúc mở form thì chờ; người dùng xoá ô cha thì xoá dòng. Phản hồi cũ về muộn bị bỏ.
   */
  private loadSourceGridRows(doc: DocType, g: any, onOpen: boolean): void {
    const seq = (this.sourceGridSeq.get(g.gridKey) ?? 0) + 1;
    this.sourceGridSeq.set(g.gridKey, seq);
    const params = buildSourceParams(gridSourceParams(g), this.currentValues());
    if (params === null) {
      if (!onOpen) {
        this.gridRows.update((prev) => ({ ...prev, [g.gridKey]: [] }));
        this.cdr.detectChanges();
      }
      return;
    }
    this.documentDynamicService.getGridRows(doc.code, g.gridKey, params).subscribe({
      next: (result) => {
        if (this.selectedDoc?.code !== doc.code || this.sourceGridSeq.get(g.gridKey) !== seq) {
          return;
        }
        const rows = mergeSourceRows(
          this.gridRows()[g.gridKey] || [],
          toGridRows(g.cols, result),
          rowIdentityKeys(g.cols, result),
        );
        this.gridRows.update((prev) => ({ ...prev, [g.gridKey]: rows }));
        // Cột có nguồn của dòng mới (nhãn ô chọn, ô LABEL theo ô cha cùng dòng) nạp như dòng thêm tay
        this.loadGridRemoteOptions(doc, (col) => (g.cols || []).includes(col));
        this.applyDefaultExpressions(doc, true);
        this.cdr.detectChanges();
      },
      // Lỗi đã được AppInterceptor hiện toast — giữ nguyên dòng đang có
      error: () => undefined,
    });
  }

  /** Xoá giá trị một cột ở mọi dòng của lưới, dây chuyền xuống cột cháu cùng dòng. Trả true nếu có dòng bị xoá. */
  private clearColInAllRows(doc: DocType, g: any, col: any): boolean {
    let cleared = false;
    for (const row of this.gridRows()[g.gridKey] || []) {
      if (!isEmptyValue(row[col.fieldKey])) {
        row[col.fieldKey] = '';
        this.cascadeRow(doc, g, row, col.fieldKey);
        cleared = true;
      }
    }
    return cleared;
  }

  /** Cột `changedKey` của một dòng vừa đổi ⇒ xoá + nạp lại các cột cùng dòng phụ thuộc nó, đệ quy xuống cháu. */
  private cascadeRow(doc: DocType, g: any, row: Record<string, any>, changedKey: string, depth = 0): boolean {
    // depth: chặn vòng lặp khi cấu hình phụ thuộc vòng (A ← B ← A)
    if (depth > 10) {
      return false;
    }
    const children = (g.cols || []).filter((col: any) => this.rowParentKeys(g, col).includes(changedKey));
    for (const col of children) {
      this.resetRowCol(doc, g, row, col, depth);
    }
    return children.length > 0;
  }

  /** Xoá giá trị cột con của một dòng (nếu CLEAR_ON_PARENT_CHANGE), dây chuyền xuống cháu, rồi nạp lại danh sách. */
  private resetRowCol(doc: DocType, g: any, row: Record<string, any>, col: any, depth: number): void {
    if (col.clearOnParentChange !== 0 && !isEmptyValue(row[col.fieldKey])) {
      row[col.fieldKey] = '';
      this.cascadeRow(doc, g, row, col.fieldKey, depth + 1);
    }
    if (isRemoteOptionSource(col.sourceKind)) {
      this.ensureColOptions(doc, g, col, row);
    }
  }

  /** Các FormGroup hiện có — mỗi đoạn khối trường một form. */
  private getForms(): FormGroup[] {
    const forms: FormGroup[] = [];
    for (const df of this.dfs?.toArray() ?? []) {
      const form = typeof df.form === 'function' ? df.form() : df.form;
      if (form) {
        forms.push(form);
      }
    }
    return forms;
  }

  /** `onReady`: chạy đúng một lần khi form đã nhận giá trị (hoặc không có gì để nhận). */
  private syncFormData(doc: DocType, retriesLeft = PREFILL_RETRY_LIMIT, onReady?: () => void): void {
    if (!doc.fields) {
      onReady?.();
      return;
    }
    const pending = this.remapDecisionPrefill(doc, this.pendingFormValues);
    const patchObj = this.buildPatchValues(doc.fields, pending);
    // Nhóm hàng (Lương thực / Muối) biết ngay từ nút bấm ở danh sách — không đợi chọn Số hợp đồng — để ẩn / hiện ô theo nhóm
    // đúng từ lúc vào form (vd Muối không có Loại kiểm tra).
    const routeGroup = this.routeGoodsGroup(doc);
    if (routeGroup) {
      patchObj[GOODS_GROUP_FIELD_KEY] = routeGroup;
    }
    if (Object.keys(patchObj).length === 0) {
      this.pendingFormValues = null;
      onReady?.();
      return;
    }

    const forms = this.getForms();
    // Form nhiều lưới dựng lâu: chờ tới khi có đủ ô đầu form cần điền sẵn (trước 13/10 chỉ chờ 250 ms rồi bỏ giá trị
    // ⇒ Số QĐ cấp trên do cây gửi sang mất, QĐ lưu không có cấp trên)
    if (pending && retriesLeft > 0 && !this.hasHeaderControls(doc, forms, Object.keys(pending))) {
      setTimeout(() => this.syncFormData(doc, retriesLeft - 1, onReady), PREFILL_RETRY_MS);
      return;
    }
    this.pendingFormValues = null;
    this.unlockUnfilledTreeKeys(doc, this.patchOwnControls(forms, patchObj));
    onReady?.();
  }

  /** Giá trị điền vào form: giá trị server, giá trị đang nhập dở, mặc định từ nguồn (khi sửa), Loại kiểm tra theo tab. */
  private buildPatchValues(fields: DocTypeField[], pending: Record<string, unknown> | null): Record<string, unknown> {
    const patchObj: Record<string, unknown> = {};
    assignNonEmpty(
      patchObj,
      fields.map((f) => [f.fieldKey, this.toControlValue((f.widget || '').toUpperCase(), f.value)] as const),
    );
    // Giá trị người dùng đang nhập trước khi nạp lại do đổi cấu hình thắng giá trị từ server
    assignNonEmpty(patchObj, Object.entries(pending ?? {}));
    const editing = !!this.recordId();
    for (const f of fields) {
      const widget = (f.widget || '').toUpperCase();
      // Giá trị điền sẵn (cây gửi sang) là chuỗi `yyyy-MM-dd`; ô lịch nhận chuỗi sẽ in nguyên chuỗi ⇒ đổi sang Date để hiện dd/MM/yyyy
      if ((widget === 'DATE' || this.usesDateTimePicker(widget)) && typeof patchObj[f.fieldKey] === 'string') {
        patchObj[f.fieldKey] = this.toControlValue(widget, patchObj[f.fieldKey]);
      }
      if (editing && isSourceDefaultExpr(f.defaultExpr)) {
        patchObj[f.fieldKey] = this.toControlValue(widget, f.value ?? '');
      }
    }
    // Lập mới từ tab KTCL trước / sau: Loại kiểm tra theo tab thắng mặc định của ô ở MỌI lần dựng lại form
    const routeKind = this.routePhase();
    if (routeKind) {
      patchObj[IMPORT_DECISION_FIELD.inspectionKind] = routeKind;
    }
    return patchObj;
  }

  /**
   * Mỗi form chỉ nhận đúng các key nó có, tránh patch key lạ sang form khác. KHÔNG dùng form.contains(): Angular trả
   * false với ô disabled ⇒ ô cây khoá sẵn (Số QĐ cấp trên, Loại kiểm tra) không bao giờ nhận giá trị điền sẵn.
   * @return các key đã điền được
   */
  private patchOwnControls(forms: FormGroup[], patchObj: Record<string, unknown>): Set<string> {
    const applied = new Set<string>();
    for (const form of forms) {
      const own = Object.fromEntries(Object.entries(patchObj).filter(([key]) => hasControl(form, key)));
      if (Object.keys(own).length > 0) {
        form.patchValue(own, { emitEvent: false });
        Object.keys(own).forEach((key) => {
          applied.add(key);
        });
      }
    }
    return applied;
  }

  /** Form đã có control cho mọi ô đầu form trong `keys` (khoá không phải ô đầu form của biểu mẫu thì bỏ qua). */
  private hasHeaderControls(doc: DocType, forms: FormGroup[], keys: string[]): boolean {
    if (forms.length === 0) {
      return false;
    }
    const header = headerKeys(doc);
    return keys.filter((key) => header.has(key)).every((key) => forms.some((form) => hasControl(form, key)));
  }

  /** Ô đầu form cây khoá mà không điền được giá trị ⇒ mở khoá cho người dùng tự chọn, không để khoá mà trống. */
  private unlockUnfilledTreeKeys(doc: DocType, applied: ReadonlySet<string>): void {
    const header = headerKeys(doc);
    const kept = [...this.treeLockedKeys].filter((key) => !header.has(key) || applied.has(key));
    if (kept.length !== this.treeLockedKeys.size) {
      this.treeLockedKeys = new Set(kept);
    }
  }

  /** Giá trị để lưu: gồm cả ô tự động (khoá) — `form.value` bỏ mất chúng vì control bị disabled. */
  getFormValues(): Record<string, unknown> | null {
    const forms = this.getForms();
    if (forms.length === 0) {
      return null;
    }
    return this.getRawValues();
  }

  private resolveFieldType(widget?: string): DynamicFormItem['type'] {
    const w = (widget || '').toUpperCase();
    switch (w) {
      case 'DATE':
        return DynamicFieldTypes.DATE;
      case 'DATETIME':
        // Ô lịch có giờ (cả nhập lẫn xuất)
        return this.usesDateTimePicker(w) ? DynamicFieldTypes.DATE : DynamicFieldTypes.TEXT;
      case 'SELECT':
        return DynamicFieldTypes.SELECT;
      case 'MULTISELECT':
        return DynamicFieldTypes.MULTISELECT;
      case 'FILE':
        return DynamicFieldTypes.FILE;
      case 'PASSWORD':
        return DynamicFieldTypes.PASSWORD;
      case 'TEXTAREA':
        return DynamicFieldTypes.TEXTAREA;
      case 'CHECKBOX':
        return DynamicFieldTypes.CHECKBOX;
      case 'SWITCH':
        return DynamicFieldTypes.SWITCH;
      case 'RADIO':
        return DynamicFieldTypes.RADIO;
      case 'LABEL':
      case 'NUMBER':
      case 'INPUT':
      default:
        return DynamicFieldTypes.TEXT;
    }
  }

  private parseStaticOptions(sourceRef: string): { label: string; value: any }[] {
    try {
      if (sourceRef.startsWith('[') || sourceRef.startsWith('{')) {
        const parsed = JSON.parse(sourceRef);
        if (Array.isArray(parsed)) {
          return parsed.map((item) =>
            typeof item === 'object' && item !== null
              ? { label: item.label ?? item.name ?? String(item.value), value: item.value ?? item.code ?? item }
              : { label: String(item), value: item },
          );
        }
      }
      return sourceRef.split(',').map((pair) => {
        const [val, lbl] = pair.split(':');
        return { value: (val || '').trim(), label: (lbl || val || '').trim() };
      });
    } catch {
      return [];
    }
  }

  /** Ô chọn bắt buộc lọc theo ô cha chỉ còn 1 lựa chọn và đang chọn đúng nó (đã tự chọn sẵn) ⇒ hiện dạng khoá. */
  isSingleOptionCell(col: any, row: Record<string, any>): boolean {
    if (col.widget !== 'SELECT' || !col.gridKey) {
      return false;
    }
    const g = this.dynamicGrids().find((it) => it.gridKey === col.gridKey);
    const meta = (g?.cols || []).find((c: any) => c.fieldKey === col.field);
    if (!meta?.isRequired || parseFieldKeys(meta.dependsOn).length === 0 || isEmptyValue(row?.[col.field])) {
      return false;
    }
    const opts = this.getColOptions(col, col.gridKey, row);
    return opts.length === 1 && String(opts[0].value) === String(row[col.field]);
  }

  getColOptions(col: any, gridKey?: string, row?: Record<string, any>): { label: string; value: any }[] {
    if (row && this.isQualitySensoryCell(col, row)) {
      return [
        { value: '0', label: 'Đạt' },
        { value: '1', label: 'Không đạt' },
      ];
    }
    const options = this.withSavedValue(this.columnOptions(col, gridKey, row), col, gridKey, row);
    if (!(gridKey && row) || options.length === 0) {
      return options;
    }
    return this.withoutValuesTakenElsewhere(options, col.fieldKey ?? col.field, gridKey, row);
  }

  /**
   * Biên bản bàn giao hồ sơ (PM-603): Họ tên ở bảng Thành phần đã lưu mà không còn trong danh sách hiện tại (vd người
   * đã chuyển phòng) vẫn phải hiện khi Sửa, không rơi về "-- Chọn --". Chỉ áp cho 3 bảng này — ô chọn khác (vd mặt hàng
   * theo QĐ) cố ý không giữ giá trị lạc để chặn lưu. Giữ tham chiếu mảng ổn định để ô chọn không dựng lại mỗi lần render.
   */
  private withSavedValue(
    options: { label: string; value: any }[],
    col: any,
    gridKey?: string,
    row?: Record<string, any>,
  ): { label: string; value: any }[] {
    const key = col.fieldKey ?? col.field;
    if (
      !(row && gridKey) ||
      key !== 'MEMBER_NAME' ||
      !HANDOVER_REP_GRIDS.has(gridKey) ||
      isEmptyValue(row[key]) ||
      qualityKind(this.renderedDoc) !== 'HANDOVER' ||
      !this.recordId()
    ) {
      return options;
    }
    const saved = String(row[key]);
    if (options.some((o) => String(o.value) === saved)) {
      return options;
    }
    const cacheKey = `${key}|${saved}`;
    const cached = this.savedOptionCache.get(cacheKey);
    // Danh sách chưa nạp là mảng rỗng mới mỗi lần ⇒ coi mọi mảng rỗng là cùng một nguồn.
    if (cached && (cached.source === options || (cached.source.length === 0 && options.length === 0))) {
      return cached.result;
    }
    const result = [...options, { value: saved, label: saved }];
    this.savedOptionCache.set(cacheKey, { source: options, result });
    return result;
  }

  /** Cột ô chọn của lưới có luật UNIQUE (mức ERROR) — tính một lần cho mỗi lần dựng form. */
  private uniqueColumnsOf(gridKey: string): Set<string> {
    const doc = this.renderedDoc;
    const grids = this.dynamicGrids();
    if (this.uniqueColsCache?.doc !== doc || this.uniqueColsCache?.grids !== grids) {
      this.uniqueColsCache = { doc, grids, byGrid: new Map() };
    }
    let cols = this.uniqueColsCache.byGrid.get(gridKey);
    if (!cols) {
      const grid = grids.find((g: any) => g.gridKey === gridKey);
      cols = uniqueSelectColumns(this.activeRules(doc), gridKey, grid?.cols ?? []);
      this.uniqueColsCache.byGrid.set(gridKey, cols);
    }
    return cols;
  }

  /**
   * Cột có luật UNIQUE: bỏ khỏi danh sách các giá trị đã chọn ở DÒNG KHÁC cùng cột (giá trị của chính dòng đang xét
   * luôn giữ lại). Trả về CÙNG mảng khi danh sách và tập đã chọn không đổi để `gridSelectProps` (cache theo mảng) không
   * dựng lại ô chọn mỗi lần kiểm tra thay đổi.
   */
  private withoutValuesTakenElsewhere(
    options: { label: string; value: any }[],
    fieldKey: string,
    gridKey: string,
    row: Record<string, any>,
  ): { label: string; value: any }[] {
    if (!this.uniqueColumnsOf(gridKey).has(fieldKey)) {
      return options;
    }
    const own = isEmptyValue(row[fieldKey]) ? '' : String(row[fieldKey]);
    const taken = new Set<string>();
    for (const other of this.gridRows()[gridKey] || []) {
      if (other !== row && !isEmptyValue(other[fieldKey])) {
        taken.add(String(other[fieldKey]));
      }
    }
    taken.delete(own);
    if (taken.size === 0) {
      return options;
    }
    const signature = [...taken].sort((a, b) => a.localeCompare(b)).join('');
    const cacheKey = `${gridKey}|${fieldKey}|${own}`;
    const cached = this.uniqueOptionCache.get(cacheKey);
    if (cached?.source === options && cached.signature === signature) {
      return cached.result;
    }
    const result = options.filter((o) => !taken.has(String(o.value)));
    this.uniqueOptionCache.set(cacheKey, { source: options, signature, result });
    return result;
  }

  private columnOptions(col: any, gridKey?: string, row?: Record<string, any>): { label: string; value: any }[] {
    if (isRemoteOptionSource(col.sourceKind) && gridKey) {
      const g = this.dynamicGrids().find((it) => it.gridKey === gridKey);
      if (!g) {
        return [];
      }
      return this.gridColOptions()[this.colCacheKey(g, col, this.colParams(g, col, row))] || [];
    }
    if (col.sourceKind === 'AP_DOMAIN' && col.sourceRef) {
      return this.gridColOptions()[col.sourceRef.trim()] || [];
    }
    if (col.sourceKind === 'STATIC' && col.sourceRef) {
      return this.parseStaticOptions(col.sourceRef);
    }
    return [];
  }

  isStockGrid(g: any): boolean {
    return String(g?.sourceKind ?? '').toUpperCase() === 'STOCK';
  }

  /**
   * Ngữ cảnh phiếu cho bộ chọn serial: vị trí kho (cấp sâu nhất đã chọn), mặt hàng, số lượng theo phiếu, số phiếu.
   * Lấy từ trường đầu form; chứng từ đặt các trường này ở lưới GOODS (như XHTT) thì lấy từ dòng đầu của lưới đó.
   */
  serialContext(): {
    warehouseId: number | null;
    goodsId: number | null;
    required: number | null;
    voucherNo: string | null;
  } {
    this.formValueTick();
    const header = this.currentValues() as Record<string, unknown>;
    const goodsRow = ((this.gridRows()['GOODS'] || [])[0] ?? {}) as Record<string, unknown>;
    const pick = (key: string): unknown => (!isEmptyValue(header[key]) ? header[key] : goodsRow[key]);
    const toId = (value: unknown): number | null => {
      const n = Number(stringifyValue(value).split(',')[0].trim());
      return Number.isFinite(n) && n > 0 ? n : null;
    };
    const location = ['LOT_ID', 'COMPARTMENT_ID', 'STOREHOUSE_ID', 'WAREHOUSE_ID']
      .map(pick)
      .find((v) => !isEmptyValue(v));
    return {
      warehouseId: toId(location),
      goodsId: toId(pick('GOODS_ID')),
      required: toId(pick('DOC_QTY')),
      voucherNo: isEmptyValue(pick('VOUCHER_NO')) ? null : String(pick('VOUCHER_NO')),
    };
  }

  /**
   * Phiếu Xuất hàng theo serial: lý do khóa nút Lưu / Gửi duyệt theo số serial đã chọn (md xuat-hang-theo-serial.md:115).
   * `null` khi chứng từ không có lưới chọn serial hoặc nút đang mở.
   */
  serialBlockedReason(action: SerialGateAction): string | null {
    const grid = this.dynamicGrids().find((g) => this.isStockGrid(g));
    if (!grid) {
      return null;
    }
    return serialGateReason(action, this.serialSelected(grid).length, this.serialContext().required);
  }

  serialTitle(g: any): string {
    const voucher = this.serialContext().voucherNo;
    const suffix = voucher ? ` — PHIẾU ${voucher}` : '';
    return `${g.name || g.gridKey}${suffix}`;
  }

  /** Chưa lưu · đã lưu (xem, khoá tick) · đang sửa lại bản đã lưu. */
  serialStatus(g: any): SerialPickerStatus {
    if (this.formLocked()) {
      return (this.gridRows()[g.gridKey] || []).length > 0 ? 'saved' : 'new';
    }
    return this.currentDocHeaderId() ? 'editing' : 'new';
  }

  serialSelected(g: any): string[] {
    return (this.gridRows()[g.gridKey] || []).map((r) => String(r['SERIAL_NO'] ?? '')).filter((s) => s !== '');
  }

  /** Tick / bỏ tick / nạp từ file: ghi lại dòng của lưới (giữ dòng đã có của serial còn chọn, thêm dòng mới cho serial mới). */
  onSerialSelected(g: any, serials: string[]): void {
    this.gridTouched = true;
    const existing = new Map((this.gridRows()[g.gridKey] || []).map((r) => [String(r['SERIAL_NO'] ?? ''), r]));
    const info = new Map((this.serialItems()[g.gridKey] || []).map((s) => [s.serialNo, s]));
    const rows = serials.map((serialNo) => {
      const kept = existing.get(serialNo);
      if (kept) {
        return kept;
      }
      const row: Record<string, any> = {};
      for (const col of g.cols || []) {
        row[col.fieldKey] = '';
      }
      row['SERIAL_NO'] = serialNo;
      const item = info.get(serialNo);
      if ('GOODS_CODE' in row && item?.goodsCode) {
        row['GOODS_CODE'] = item.goodsCode;
      }
      if ('GOODS_NAME' in row && item?.goodsName) {
        row['GOODS_NAME'] = item.goodsName;
      }
      return row;
    });
    this.gridRows.update((prev) => ({ ...prev, [g.gridKey]: rows }));
    this.cdr.detectChanges();
  }

  /** Nạp lại danh sách serial của mọi lưới STOCK khi ngữ cảnh phiếu (kho, hàng) đổi. */
  private refreshSerialItems(): void {
    const doc = this.selectedDoc;
    if (!doc) {
      return;
    }
    const ctx = this.serialContext();
    for (const g of this.dynamicGrids().filter((it) => this.isStockGrid(it))) {
      const request = this.serialRequest(doc.code, g.gridKey, ctx);
      const key = JSON.stringify(request);
      if (this.serialLoadedFor.get(g.gridKey) === key) {
        continue;
      }
      this.serialLoadedFor.set(g.gridKey, key);
      this.documentDynamicService.getStockSerials(request).subscribe((items) => {
        if (this.serialLoadedFor.get(g.gridKey) === key) {
          this.serialItems.update((prev) => ({ ...prev, [g.gridKey]: items }));
        }
      });
    }
  }

  private serialRequest(
    code: string,
    gridKey: string,
    ctx: ReturnType<DynamicDocumentWorkspaceComponent['serialContext']>,
  ): SerialContext {
    return {
      code,
      gridKey,
      warehouseId: ctx.warehouseId,
      goodsId: ctx.goodsId,
      required: ctx.required,
      voucherNo: ctx.voucherNo,
      excludeDocHeaderId: this.currentDocHeaderId(),
    };
  }

  onSerialImportFile(g: any, file: File): void {
    const doc = this.selectedDoc;
    if (!doc) {
      return;
    }
    this.serialImporting.set(g.gridKey);
    this.serialImportError.update((prev) => ({ ...prev, [g.gridKey]: null }));
    this.documentDynamicService
      .importSerials(file, this.serialRequest(doc.code, g.gridKey, this.serialContext()))
      .pipe(finalize(() => this.serialImporting.set(null)))
      .subscribe({
        next: (result) => {
          this.serialImportRows.update((prev) => ({ ...prev, [g.gridKey]: result.rows }));
          this.onSerialSelected(
            g,
            result.rows.map((r) => r.serialNo),
          );
        },
        error: (err) => {
          this.serialImportError.update((prev) => ({
            ...prev,
            [g.gridKey]: err?.error?.message || 'Không đọc được tệp Excel. Vui lòng kiểm tra lại tệp.',
          }));
        },
      });
  }

  /** Bỏ file: xoá luôn bảng kết quả và serial đã nạp từ file đó. */
  onSerialImportCleared(g: any): void {
    this.serialImportRows.update((prev) => ({ ...prev, [g.gridKey]: [] }));
    this.serialImportError.update((prev) => ({ ...prev, [g.gridKey]: null }));
    this.onSerialSelected(g, []);
  }

  onSerialTemplate(): void {
    this.documentDynamicService.downloadSerialTemplate().subscribe({
      next: (blob) => saveAs(blob, 'mau-nhap-serial.xlsx'),
      error: () => this.toastService.error('Không tải được file mẫu. Vui lòng thử lại sau.'),
    });
  }

  /**
   * Hủy: lập mới thì quay lại danh sách (không lưu); đang sửa bản đã lưu thì bỏ thay đổi, nạp lại bản đã lưu và về chế độ
   * Xem (quy-uoc-ql-nk.md; Bien-ban-ban-giao-kho.md "Hủy"). Đã nhập dữ liệu thì hỏi xác nhận trước khi bỏ.
   */
  onCancelEdit(): void {
    // md 08: Hủy ở màn Sửa quay lại màn Xem ngay, không hỏi lại (dữ liệu chưa lưu bỏ đi)
    if (!this.hasUnsavedChanges() || (this.vtUi() && this.recordId())) {
      this.discardEdit();
      return;
    }
    this.dialogService
      .openDialog(DialogConfirmComponent, {
        title: 'Hủy thao tác',
        description: 'Dữ liệu đã nhập chưa được lưu và sẽ mất. Bạn có chắc chắn muốn hủy?',
        iconType: DIALOG_ICON_ENUM.WARNING,
        btnCancelLabel: 'Tiếp tục nhập',
        btnConfirmLabel: 'Hủy bỏ',
        submitHandler: (dialogRef: DynamicDialogRef) => {
          dialogRef.close(true);
          this.discardEdit();
        },
        closeHandler: (dialogRef: DynamicDialogRef) => dialogRef.close(false),
      })
      .subscribe();
  }

  private discardEdit(): void {
    if (!this.currentDocHeaderId() || !this.selectedDoc) {
      this.goBack();
      return;
    }
    this.forceEdit.set(false);
    this.forceView.set(true);
    // onEnterEdit đã đổi URL sang `mode=edit`; về màn Xem thì URL phải về `mode=view`, không thì F5 mở lại ở chế độ sửa
    this.syncUrl(this.formUrl(this.currentDocHeaderId() as number, { docCode: this.selectedDoc.code, mode: 'view' }));
    this.serialImportRows.set({});
    this.serialImportError.set({});
    this.onSelectDocType(this.selectedDoc, true);
  }

  /** Làm mới (chỉ lập mới): đặt lại form về trống như lúc mới mở — nạp lại cấu hình, bỏ dòng lưới và dữ liệu đang nhập. */
  onResetForm(): void {
    if (!this.selectedDoc || this.currentDocHeaderId()) {
      return;
    }
    this.pendingFormValues = null;
    this.pendingGridRows = null;
    this.gridRows.set({});
    this.serialImportRows.set({});
    this.serialImportError.set({});
    this.onSelectDocType(this.selectedDoc, true);
  }

  // ===== Nhập dòng lưới từ Excel (DOC_TYPE_GRID.ALLOW_IMPORT_XLS) ==============================================
  // BE chỉ đọc tệp và trả chữ theo FIELD_KEY; ô chọn lưu MÃ nên chữ trong tệp (tên kho, tên hàng…) được đổi thành mã ở đây,
  // vì danh sách chọn nằm ở FE. Nối thêm vào cuối lưới, không ghi CSDL — chỉ lưu khi người dùng bấm Lưu.

  onGridImportClick(gridKey: string): void {
    this.importTargetGrid = gridKey;
    const input = this.gridImportInput.nativeElement;
    input.value = '';
    input.click();
  }

  onGridImportFile(event: Event): void {
    const input = event.target as HTMLInputElement;
    const file = input.files?.[0];
    input.value = '';
    const doc = this.selectedDoc;
    const grid = this.dynamicGrids().find((g) => g.gridKey === this.importTargetGrid);
    if (!(file && doc && grid)) {
      return;
    }
    this.importingGridKey.set(grid.gridKey);
    this.documentDynamicService.importGridRows(doc.code, grid.gridKey, file).subscribe({
      next: (result) => {
        void this.applyImportedRows(doc, grid, result).finally(() => {
          this.importingGridKey.set(null);
          this.cdr.detectChanges();
        });
      },
      // Lỗi đã được AppInterceptor hiện toast
      error: () => this.importingGridKey.set(null),
    });
  }

  private async applyImportedRows(doc: DocType, g: any, result: GridImportResult): Promise<void> {
    const imported = result?.rows ?? [];
    const current = this.gridRows()[g.gridKey] || [];
    const name = g.name || g.gridKey;
    if (g.maxRows > 0 && current.length + imported.length > g.maxRows) {
      this.toastService.error(
        `${name} chỉ được có tối đa ${g.maxRows} dòng (đang có ${current.length}, tệp có ${imported.length}).`,
      );
      return;
    }

    const newRows: Record<string, any>[] = imported.map(() => {
      const row: Record<string, any> = {};
      for (const col of g.cols || []) {
        row[col.fieldKey] = '';
      }
      return row;
    });
    const unmatched = new Map<string, { label: string; count: number; sample: string }>();
    // Cột cha trước cột con để danh sách chọn của cột con (vd Lô theo Ngăn) tra theo giá trị cha ĐÃ đổi thành mã
    for (const col of this.importColumnOrder(g)) {
      await this.populateImportedColumnCells(doc, g, col, imported, newRows, unmatched);
    }
    if (this.selectedDoc?.code !== doc.code) {
      return; // người dùng đã chuyển sang biểu mẫu khác trong lúc chờ
    }

    this.gridTouched = true;
    this.gridRows.update((prev) => ({ ...prev, [g.gridKey]: [...(prev[g.gridKey] || []), ...newRows] }));
    this.loadGridRemoteOptions(doc, (col) => (g.cols || []).includes(col));
    this.applyDefaultExpressions(doc, true);

    this.toastService.success(`Đã nhập ${newRows.length} dòng vào "${name}" từ Excel.`);
    if (result.ignoredColumns?.length) {
      this.toastService.warn(`Bỏ qua cột không có trên lưới: ${result.ignoredColumns.join(', ')}.`);
    }
    if (unmatched.size > 0) {
      const detail = [...unmatched.values()].map((u) => `${u.label}: ${u.count} ô (vd "${u.sample}")`).join('; ');
      this.toastService.warn(`Giá trị không khớp danh sách chọn, ô đã để trống — ${detail}.`);
    }
  }

  private async populateImportedColumnCells(
    doc: DocType,
    g: any,
    col: any,
    imported: Record<string, any>[],
    newRows: Record<string, any>[],
    unmatched: Map<string, { label: string; count: number; sample: string }>,
  ): Promise<void> {
    const widget = (col.widget || '').toUpperCase();
    if (widget === 'LABEL' || widget === 'FILE') {
      return;
    }
    for (let i = 0; i < imported.length; i++) {
      const text = imported[i][col.fieldKey];
      if (isEmptyValue(text)) {
        continue;
      }
      if (widget === 'DATE') {
        newRows[i][col.fieldKey] = normalizeImportDate(text);
      } else if (widget === 'SELECT' || widget === 'RADIO' || widget === 'TOGGLE') {
        const options = await this.importColOptions(doc, g, col, newRows[i]);
        const hit = matchImportOption(text, options);
        if (hit) {
          newRows[i][col.fieldKey] = hit.value;
        } else {
          const entry = unmatched.get(col.fieldKey) ?? { label: col.label || col.fieldKey, count: 0, sample: text };
          entry.count++;
          unmatched.set(col.fieldKey, entry);
        }
      } else {
        newRows[i][col.fieldKey] = text;
      }
    }
  }

  /** Cột không phụ thuộc cột cùng dòng đứng trước; vòng phụ thuộc (cấu hình sai) thì để cuối, không treo. */
  private importColumnOrder(g: any): any[] {
    const cols: any[] = [...(g.cols || [])];
    const ordered: any[] = [];
    const done = new Set<string>();
    let progressed = true;
    while (ordered.length < cols.length && progressed) {
      progressed = false;
      for (const col of cols) {
        if (!done.has(col.fieldKey) && this.rowParentKeys(g, col).every((k) => done.has(k))) {
          ordered.push(col);
          done.add(col.fieldKey);
          progressed = true;
        }
      }
    }
    return ordered.concat(cols.filter((col) => !done.has(col.fieldKey)));
  }

  /** Danh sách chọn của một ô lưới để khớp chữ trong Excel: cột nguồn từ xa thì nạp (và nhớ) theo giá trị cha của dòng. */
  private async importColOptions(
    doc: DocType,
    g: any,
    col: any,
    row: Record<string, any>,
  ): Promise<{ label: string; value: any }[]> {
    if (!isRemoteOptionSource(col.sourceKind)) {
      return this.getColOptions(col, g.gridKey, row);
    }
    const params = this.colParams(g, col, row);
    if (params === null) {
      return []; // thiếu ô cha ⇒ không tra được danh sách
    }
    const cacheKey = this.colCacheKey(g, col, params);
    const cached = this.gridColOptions()[cacheKey];
    if (cached) {
      return cached;
    }
    const options = await firstValueFrom(
      this.documentDynamicService.getRemoteFieldOptions(
        doc.code,
        col.fieldKey,
        g.gridKey,
        this.withAmbientParams(params),
      ),
    );
    this.gridColOptions.update((prev) => ({ ...prev, [cacheKey]: options }));
    return options;
  }

  addGridRow(gridKey: string): void {
    if (!this.qualityCanAddGrid(gridKey)) {
      return;
    }
    this.gridTouched = true;
    const current = this.gridRows()[gridKey] || [];
    const newRow: Record<string, any> = {};
    const gridDef = this.dynamicGrids().find((g) => g.gridKey === gridKey);
    if (gridDef?.cols) {
      for (const col of gridDef.cols) {
        newRow[col.fieldKey] = '';
      }
    }
    Object.assign(newRow, this.blankQualityRow(gridDef));
    this.gridRows.update((prev) => ({
      ...prev,
      [gridKey]: [...current, newRow],
    }));
    // Cột chỉ phụ thuộc đầu form đã có danh sách ⇒ dòng mới được tự điền ngay (cột theo dòng chờ ô cha của dòng)
    const doc = this.renderedDoc;
    if (doc && gridDef) {
      for (const col of gridDef.cols || []) {
        if (isRemoteOptionSource(col.sourceKind) && this.rowParentKeys(gridDef, col).length === 0) {
          this.ensureColOptions(doc, gridDef, col, newRow);
        }
      }
    }
    if (doc) {
      this.applyDefaultExpressions(doc, true);
    }
    this.cdr.detectChanges();
  }

  /** Xoá theo THAM CHIẾU dòng (không theo index) — `cdtnn-table` không cấp rowIndex cho customTemplate. */
  deleteGridRow(gridKey: string, rowData: Record<string, any>): void {
    if (!this.canDeleteGridRow(gridKey, rowData)) {
      return;
    }
    this.gridTouched = true;
    const current = this.gridRows()[gridKey] || [];
    const updated = current.filter((r) => r !== rowData);
    if (!updated.length && qualityBlankGrid(qualityKind(this.renderedDoc), gridKey, this.renderedDoc?.code)) {
      updated.push(this.blankQualityRow(this.dynamicGrids().find((g) => g.gridKey === gridKey)));
    }
    this.gridRows.update((prev) => ({
      ...prev,
      [gridKey]: updated,
    }));
    if (this.renderedDoc) {
      this.applyDefaultExpressions(this.renderedDoc, true);
    }
    this.cdr.detectChanges();
  }

  /** Định dạng nhận ở cột FILE — md Phiếu xuất kho BR5: PDF · DOC · DOCX · XLS · XLSX · JPG · JPEG · PNG. */
  readonly gridFileAccept = '.pdf,.doc,.docx,.xls,.xlsx,.jpg,.jpeg,.png';
  /** Ô FILE đang tải: khoá `gridKey|rowKey|fieldKey`. */
  private readonly uploadingCells = signal<Set<string>>(new Set());
  /** Khoá ổn định cho 1 object dòng (thay cho rowIndex — cdtnn-table không cấp rowIndex cho customTemplate). */
  private readonly rowIds = new WeakMap<object, number>();
  private rowIdSeq = 0;

  private rowKey(row: Record<string, any>): number {
    let id = this.rowIds.get(row);
    if (id === undefined) {
      id = ++this.rowIdSeq;
      this.rowIds.set(row, id);
    }
    return id;
  }

  isUploading(gridKey: string, rowData: Record<string, any>, fieldKey: string): boolean {
    return this.uploadingCells().has(`${gridKey}|${this.rowKey(rowData)}|${fieldKey}`);
  }

  /**
   * Tải tệp của một ô FILE. Xong thì ghi tên tệp vào chính cột đó và — theo quy ước khoá của lưới đính kèm
   * (thiet-ke-database.md: ATTACH_FILE_NAME · ATTACH_FILE_PATH · ATTACH_FILE_SIZE) — đường dẫn đối tượng vào
   * cột `<tiền tố>_PATH`, dung lượng vào `<tiền tố>_SIZE` nếu lưới có 2 cột đó.
   */
  onGridFileSelected(gridKey: string, rowData: Record<string, any>, fieldKey: string, files: File[]): void {
    this.gridTouched = true;
    // cdtnn-file-upload chỉ phát tệp HỢP LỆ (định dạng · dung lượng); sai thì nó tự báo lỗi tại chỗ
    const file = files[0];
    if (!(file && rowData)) {
      return;
    }
    const cell = `${gridKey}|${this.rowKey(rowData)}|${fieldKey}`;
    this.uploadingCells.update((s) => new Set(s).add(cell));
    this.documentDynamicService.uploadFile(file).subscribe({
      next: (stored) => {
        const prefix = fieldKey.replace(/_NAME$/, '');
        rowData[fieldKey] = stored.originalFilename || file.name;
        rowData[`${prefix}_PATH`] = stored.fullKey || stored.key || '';
        rowData[`${prefix}_SIZE`] = stored.size ?? file.size;
        this.gridRows.update((prev) => ({ ...prev }));
      },
      error: (err) => {
        console.warn('[DynamicDocumentWorkspace] Tải tệp thất bại', file.name, err);
        this.finishUpload(cell);
      },
      complete: () => this.finishUpload(cell),
    });
  }

  /** Đường dẫn đối tượng của tệp ở cột FILE (`<tiền tố>_NAME` → `<tiền tố>_PATH`). */
  gridFilePath(rowData: Record<string, any>, fieldKey: string): string {
    return String(rowData?.[`${fieldKey.replace(/_NAME$/, '')}_PATH`] ?? '').trim();
  }

  /** Mở tệp đính kèm ở tab mới (PDF/ảnh xem trực tiếp, loại khác trình duyệt tự tải). */
  onViewGridFile(rowData: Record<string, any>, fieldKey: string): void {
    const key = this.gridFilePath(rowData, fieldKey);
    if (!key) {
      return;
    }
    // Mở tab trước (đồng bộ với cú bấm) để không bị chặn popup, rồi nạp nội dung khi tải xong.
    const tab = window.open('', '_blank');
    this.documentDynamicService.viewStoredFile(key).subscribe({
      next: (blob) => {
        const url = URL.createObjectURL(blob);
        if (tab) {
          tab.location.href = url;
        } else {
          window.open(url, '_blank');
        }
        setTimeout(() => URL.revokeObjectURL(url), 60_000);
      },
      error: () => tab?.close(),
    });
  }

  private finishUpload(cell: string): void {
    this.uploadingCells.update((s) => {
      const next = new Set(s);
      next.delete(cell);
      return next;
    });
    this.cdr.detectChanges();
  }

  /** Giá trị hiện ở cột khoá: có danh sách chọn thì hiện NHÃN của mã đang lưu. */
  getColDisplay(col: any, gridKey: string, row: Record<string, any>): string {
    const value = row[col.fieldKey];
    if (isEmptyValue(value)) {
      return '';
    }
    if (col.widget === 'MULTISELECT') {
      const options = this.getColOptions(col, gridKey, row);
      return this.cellMultiValue(value)
        .map((v) => options.find((o) => String(o.value) === v)?.label ?? v)
        .join(', ');
    }
    if (col.widget === 'MULTITREESELECT') {
      const treeNodes = this.toTreeNodes(this.getColOptions(col, gridKey, row));
      const arr = this.cellMultiValue(value);
      const foundNodes = this.findTreeNodesByKeys(treeNodes, arr);
      return foundNodes.map((n) => n.label || n.key).join(', ');
    }
    if (col.widget === 'TREESELECT') {
      const treeNodes = this.toTreeNodes(this.getColOptions(col, gridKey, row));
      const found = this.findTreeNodeByKey(treeNodes, value);
      return found ? found.label || String(found.key) : String(value);
    }
    const opt = this.getColOptions(col, gridKey, row).find((o) => String(o.value) === String(value));
    const shown = opt ? opt.label : String(value);
    // Cột số khoá (LABEL nguồn SQL: Số lượng, Đơn giá, Thành tiền…) vẫn hiện ngăn cách nghìn `.`; không phải số thì giữ nguyên
    return this.isNumberCol(col) ? this.formatColNumber(col, shown) || shown : shown;
  }

  // ===== TIỆN ÍCH DẠNG CÂY (TREESELECT & MULTITREESELECT) ==================================================

  /**
   * Chuyển đổi danh sách options (có thể phẳng có parentId hoặc phẳng thông thường) sang mảng TreeNode[] của PrimeNG.
   */
  toTreeNodes(rawOptions: any[], locationTree = false): TreeNode[] {
    if (!(rawOptions && Array.isArray(rawOptions)) || rawOptions.length === 0) {
      return [];
    }
    // Nếu đã là cấu trúc TreeNode có children sẵn
    if (rawOptions[0]?.children !== undefined && rawOptions[0]?.key !== undefined) {
      return rawOptions as TreeNode[];
    }

    const items = rawOptions.map((opt) => {
      const key = String(opt.value !== undefined ? opt.value : (opt.id ?? opt.code ?? ''));
      const label = String(opt.label !== undefined ? opt.label : (opt.name ?? opt.code ?? key));
      const parentId = opt.parentId ?? opt.parent_id ?? opt.parentKey ?? null;
      // Cây vị trí kho: cột SELECTABLE của nguồn SQL quyết định cấp nào chọn được (vd Phiếu nhập kho chỉ chọn tới Lô);
      // nút không chọn được chỉ để bung cấp con. Các ô cây khác giữ nguyên hành vi cũ (chọn được mọi nút).
      const groupOnly = locationTree && opt.selectable === false;
      return {
        key,
        label,
        data: opt,
        // `selectable === false` (nút nhóm: Chi cục, Điểm kho…) ⇒ p-tree khoá chọn; null/undefined ⇒ chọn được như cũ
        ...(opt.selectable === false ? { selectable: false } : {}),
        parentId: parentId !== null && parentId !== undefined ? String(parentId) : null,
        children: [] as TreeNode[],
        ...(locationTree ? { selectable: !groupOnly, styleClass: groupOnly ? LOCATION_GROUP_CLASS : undefined } : {}),
      };
    });

    const hasHierarchy = items.some((it) => it.parentId !== null);
    if (!hasHierarchy) {
      return items.map((it) => ({
        key: it.key,
        label: it.label,
        data: it.data,
        ...(it.selectable === false ? { selectable: false } : {}),
        leaf: true,
      }));
    }

    const itemMap = new Map<string, any>();
    for (const it of items) {
      itemMap.set(it.key, it);
    }

    const roots: TreeNode[] = [];
    for (const it of items) {
      if (it.parentId && itemMap.has(it.parentId)) {
        const parent = itemMap.get(it.parentId)!;
        if (!parent.children) {
          parent.children = [];
        }
        parent.children.push(it);
      } else {
        roots.push(it);
      }
    }

    const markLeaves = (nodes: TreeNode[]) => {
      for (const node of nodes) {
        if (node.children && node.children.length > 0) {
          node.leaf = false;
          markLeaves(node.children);
        } else {
          node.leaf = true;
        }
      }
    };
    markLeaves(roots);
    if (locationTree) {
      this.decorateLocationTree(roots);
    }

    return roots;
  }

  /**
   * Icon theo cấp kho (Chi cục → Điểm kho → Nhà kho → Ngăn → Lô) và bung sẵn 2 cấp đầu, như giao diện chọn vị trí lưu kho.
   * Cấp lấy từ cột `WH_LEVEL` của nguồn SQL (`data.level`) nếu có; không có thì suy theo độ sâu: gốc là "Chi cục…" thì bắt
   * đầu từ BRANCH, ngược lại từ SITE ([Inference] — nguồn SQL nên khai WH_LEVEL để chính xác).
   */
  private decorateLocationTree(roots: TreeNode[]): void {
    const startAt = roots.some((r) => /chi\s*cục/i.test(String(r.label ?? ''))) ? 0 : 1;
    const walk = (nodes: TreeNode[], depth: number): void => {
      for (const node of nodes) {
        const level = String(
          (node.data as { level?: string } | undefined)?.level ?? WH_LEVEL_ORDER[startAt + depth] ?? '',
        );
        const icon = WH_LEVEL_ICON[level.toUpperCase()];
        if (icon && !node.icon) {
          node.icon = icon;
        }
        if (depth < 2 && node.children?.length && node.expanded === undefined) {
          node.expanded = true;
        }
        walk(node.children ?? [], depth + 1);
      }
    };
    walk(roots, 0);
  }

  /** Ô cây chọn vị trí kho (Điểm kho / Nhà kho / Ngăn / Lô) — khoá trường theo cấu hình chứng từ. */
  isLocationTree(item: DynamicFormItem): boolean {
    return LOCATION_TREE_KEYS.has(String(item.key ?? '').toUpperCase());
  }

  /** Đường dẫn của nút đã chọn trên ô cây vị trí kho: nhãn từ gốc tới nút, nối bằng " › ". */
  getLocationPath(item: DynamicFormItem, value: unknown): string {
    if (isEmptyValue(value)) {
      return '';
    }
    const options = (item.props?.options ?? item.options ?? []) as Array<{ value: any; label: string; parentId?: string | null }>;
    const byValue = new Map(options.map((o) => [String(o.value), o]));
    const labels: string[] = [];
    const seen = new Set<string>();
    let current = byValue.get(String(value));
    while (current && !seen.has(String(current.value))) {
      seen.add(String(current.value));
      labels.unshift(String(current.label ?? current.value));
      current = current.parentId ? byValue.get(String(current.parentId)) : undefined;
    }
    return labels.join(' › ');
  }

  treeFilterPlaceholder(item: DynamicFormItem): string {
    return this.isLocationTree(item) ? 'Tìm điểm kho, nhà kho, ngăn/lô' : 'Tìm kiếm';
  }

  clearSelectionLabel(): string {
    return this.translate.instant('common.clearSelection');
  }

  findTreeNodeByKey(nodes: TreeNode[], key: unknown): TreeNode | null {
    if (key === null || key === undefined || key === '') {
      return null;
    }
    const strKey = stringifyValue(key);
    for (const node of nodes) {
      if (String(node.key) === strKey) {
        return node;
      }
      if (node.children && node.children.length > 0) {
        const found = this.findTreeNodeByKey(node.children, key);
        if (found) {
          return found;
        }
      }
    }
    return null;
  }

  findTreeNodesByKeys(nodes: TreeNode[], keys: unknown[]): TreeNode[] {
    if (!Array.isArray(keys) || keys.length === 0) {
      return [];
    }
    const strKeys = new Set(keys.map(String));
    const result: TreeNode[] = [];
    const walk = (list: TreeNode[]) => {
      for (const node of list) {
        if (strKeys.has(String(node.key))) {
          result.push(node);
        }
        if (node.children && node.children.length > 0) {
          walk(node.children);
        }
      }
    };
    walk(nodes);
    return result;
  }

  getTreeOptions(item: DynamicFormItem): TreeNode[] {
    const raw = item.props?.options || item.options || [];
    if (item.props?._lastOptionsRef === raw && item.props?.treeNodes) {
      return item.props.treeNodes;
    }
    const nodes = this.toTreeNodes(raw, this.isLocationTree(item));
    if (item.props) {
      item.props._lastOptionsRef = raw;
      item.props.treeNodes = nodes;
    }
    return nodes;
  }

  /** Nhóm chọn (`selectGroup` từ cột SELECT_GROUP của SQL nguồn) của một nút cây; `null` khi nút không thuộc nhóm nào. */
  private treeNodeGroup(node: TreeNode): string | null {
    const g = node.data?.selectGroup;
    return typeof g === 'string' && g !== '' ? g : null;
  }

  private treeHasSelectGroup(nodes: TreeNode[]): boolean {
    return nodes.some((n) => this.treeNodeGroup(n) !== null || (n.children ? this.treeHasSelectGroup(n.children) : false));
  }

  /** Các lựa chọn của ô cây có khai `selectGroup` (ô chỉ cho chọn trong MỘT nhóm). */
  hasTreeSelectGroup(item: DynamicFormItem): boolean {
    // Tính theo đúng mảng nút đang dùng: nạp options (applyOptions…) dựng sẵn treeNodes + _lastOptionsRef nên
    // getTreeOptions trả bản cache, cờ gắn lúc dựng cây không được cập nhật
    const nodes = this.getTreeOptions(item);
    if (!item.props) {
      return this.treeHasSelectGroup(nodes);
    }
    if (item.props._selectGroupNodesRef !== nodes) {
      item.props._selectGroupNodesRef = nodes;
      item.props._hasSelectGroup = this.treeHasSelectGroup(nodes);
    }
    return item.props._hasSelectGroup === true;
  }

  /**
   * Ô cây nhiều lựa chọn có nhóm: tick nút thuộc nhóm KHÁC nhóm đang giữ ⇒ bỏ hết lựa chọn cũ, chỉ giữ các nút của nhóm
   * vừa tick. Nút không có nhóm (nút cha…) không tham gia so sánh; không nút nào có nhóm ⇒ trả nguyên.
   */
  private limitToOneSelectGroup(prevKeys: unknown, selected: TreeNode[]): TreeNode[] {
    const groups = new Set(selected.map((n) => this.treeNodeGroup(n)).filter((g): g is string => g !== null));
    if (groups.size <= 1) {
      return selected;
    }
    const prev = new Set((Array.isArray(prevKeys) ? prevKeys : []).map(String));
    const prevGroups = new Set(
      selected.filter((n) => prev.has(String(n.key))).map((n) => this.treeNodeGroup(n)).filter((g) => g !== null),
    );
    const addedGroups = selected
      .filter((n) => !prev.has(String(n.key)))
      .map((n) => this.treeNodeGroup(n))
      .filter((g): g is string => g !== null);
    const target = addedGroups.find((g) => !prevGroups.has(g)) ?? addedGroups[0] ?? [...groups][0];
    return selected.filter((n) => this.treeNodeGroup(n) === target);
  }

  /** "<tên nhóm> — <mục đã chọn, nối phẩy>" cho ô cây có nhóm; `null` khi không có nhóm hoặc chưa chọn gì. */
  getTreeGroupDisplay(item: DynamicFormItem, rawVal: unknown): string | null {
    const nodes = this.getTreeOptions(item);
    let arr: unknown[] = [];
    if (Array.isArray(rawVal)) {
      arr = rawVal;
    } else if (typeof rawVal === 'string' && rawVal.trim() !== '') {
      arr = rawVal.split(',').map((s) => s.trim());
    }
    const selected = this.findTreeNodesByKeys(nodes, arr);
    if (selected.length === 0) {
      return null;
    }
    const list = selected.map((n) => n.label || n.key).join(', ');
    const group = selected.map((n) => this.treeNodeGroup(n)).find((g) => g !== null);
    const groupLabel = group ? this.findTreeNodeByKey(nodes, group)?.label : null;
    return groupLabel ? `${groupLabel} — ${list}` : list;
  }

  getTreeSelectModel(item: DynamicFormItem, rawVal: unknown): TreeSelectModel {
    const isMulti = item.props?.selectionMode === 'checkbox';
    const valKey = isMulti && Array.isArray(rawVal) ? rawVal.join(',') : stringifyValue(rawVal);
    if (item.props?._lastRawVal === valKey && item.props?._cachedModel !== undefined) {
      return item.props._cachedModel;
    }
    const nodes = this.getTreeOptions(item);
    if (nodes.length === 0) {
      return null;
    }
    let model: TreeSelectModel = null;
    if (isMulti) {
      let arr: unknown[] = [];
      if (Array.isArray(rawVal)) {
        arr = rawVal;
      } else if (typeof rawVal === 'string' && rawVal.trim().length > 0) {
        arr = rawVal.split(',').map((s) => s.trim());
      }
      model = this.findTreeNodesByKeys(nodes, arr);
    } else {
      model = this.findTreeNodeByKey(nodes, rawVal);
    }
    if (item.props) {
      item.props._lastRawVal = valKey;
      item.props._cachedModel = model;
    }
    return model;
  }

  onTreeSelectChange(item: DynamicFormItem, control: any, event: unknown): void {
    if (!control) {
      return;
    }
    const isMulti = item.props?.selectionMode === 'checkbox';
    if (isMulti) {
      const picked = Array.isArray(event) ? (event as TreeNode[]) : [];
      const selectedNodes = this.limitToOneSelectGroup(control.value, picked);
      // Lấy danh sách key (ưu tiên các node lá nếu có phân cấp con)
      const leaves = selectedNodes.filter((n) => n.leaf !== false || !n.children || n.children.length === 0);
      const keys = (leaves.length > 0 ? leaves : selectedNodes).map((n) => n.key);
      control.setValue(keys);
      if (item.props) {
        item.props._lastRawVal = keys.join(',');
        item.props._cachedModel = selectedNodes;
      }
    } else {
      const node = event as TreeNode | null;
      control.setValue(node?.key ?? null);
      if (item.props) {
        item.props._lastRawVal = String(node?.key ?? '');
        item.props._cachedModel = node;
      }
    }
    control.markAsDirty();
    control.markAsTouched();

    this.lastFieldValues = { ...this.lastFieldValues, [item.key]: control.value };
    this.formValueTick.update((n) => n + 1);
    if (this.selectedDoc) {
      this.reloadDependents(this.selectedDoc, item.key, this.getRawValues(), false);
    }
    this.cdr.detectChanges();
  }

  onTreeSelectClear(item: DynamicFormItem, control: any): void {
    if (!control) {
      return;
    }
    const isMulti = item.props?.selectionMode === 'checkbox';
    control.setValue(isMulti ? [] : null);
    if (item.props) {
      item.props._lastRawVal = '';
      item.props._cachedModel = isMulti ? [] : null;
    }
    control.markAsDirty();
    control.markAsTouched();

    this.lastFieldValues = { ...this.lastFieldValues, [item.key]: control.value };
    this.formValueTick.update((n) => n + 1);
    if (this.selectedDoc) {
      this.reloadDependents(this.selectedDoc, item.key, this.getRawValues(), false);
    }
    this.cdr.detectChanges();
  }

  getTreeSelectDisplay(item: DynamicFormItem, rawVal: unknown): string {
    const nodes = this.getTreeOptions(item);
    if (nodes.length === 0 || rawVal === null || rawVal === undefined || rawVal === '') {
      return '—';
    }
    const isMulti = item.props?.selectionMode === 'checkbox';
    if (isMulti) {
      let arr: unknown[] = [];
      if (Array.isArray(rawVal)) {
        arr = rawVal;
      } else if (typeof rawVal === 'string') {
        arr = rawVal.split(',').map((s) => s.trim());
      }
      if (this.hasTreeSelectGroup(item)) {
        return this.getTreeGroupDisplay(item, arr) || '—';
      }
      const foundNodes = this.findTreeNodesByKeys(nodes, arr);
      return foundNodes.map((n) => n.label || n.key).join(', ') || '—';
    }
    const found = this.findTreeNodeByKey(nodes, rawVal);
    return found ? found.label || String(found.key) : stringifyValue(rawVal);
  }

  getGridTreeValue(col: any, value: unknown, gridKey?: string, row?: Record<string, any>): TreeSelectModel {
    const nodes = this.toTreeNodes(this.getColOptions(col, gridKey, row));
    if (nodes.length === 0) {
      return null;
    }
    if (col.widget === 'MULTITREESELECT') {
      const arr = this.cellMultiValue(value);
      return this.findTreeNodesByKeys(nodes, arr);
    }
    return this.findTreeNodeByKey(nodes, value);
  }

  onGridTreeChange(
    gridKey: string,
    rowData: Record<string, any>,
    fieldKey: string,
    event: unknown,
    widget: string,
  ): void {
    if (widget === 'MULTITREESELECT') {
      const selectedNodes = Array.isArray(event) ? (event as TreeNode[]) : [];
      const leaves = selectedNodes.filter((n) => n.leaf !== false || !n.children || n.children.length === 0);
      const keys = (leaves.length > 0 ? leaves : selectedNodes).map((n) => n.key);
      this.onCellChange(gridKey, rowData, fieldKey, keys.join(', '));
    } else {
      const node = event as TreeNode | null;
      this.onCellChange(gridKey, rowData, fieldKey, node?.key ?? '');
    }
  }

  /** Sửa thẳng object dòng (tham chiếu) rồi tính lại cascade — không cần tìm theo rowIndex nữa. */
  // ===== NÚT GẠT (WIDGET = 'TOGGLE') ======================================================================

  /** Nút của lựa chọn `optValue` đang bật (so theo chuỗi: giá trị lưới luôn là chuỗi, option có thể là số). */
  isToggleOn(value: unknown, optValue: unknown): boolean {
    return !isEmptyValue(value) && String(value) === String(optValue);
  }

  /** Bấm nút đang bật ⇒ bỏ chọn (về rỗng); bấm nút kia ⇒ chọn nút đó. */
  onToggleCell(gridKey: string, rowData: Record<string, any>, fieldKey: string, optValue: unknown): void {
    this.onCellChange(gridKey, rowData, fieldKey, this.isToggleOn(rowData[fieldKey], optValue) ? '' : optValue);
  }

  /** Lựa chọn thứ nhất = tích cực (xanh, vd Đạt), thứ hai = tiêu cực (đỏ, vd Không đạt). */
  toggleButtonClass(index: number, on: boolean): string {
    const base = 'px-3 py-1 text-xs font-semibold rounded-md border transition-colors cursor-pointer outline-none';
    if (!on) {
      return `${base} bg-white border-gray-300 text-gray-600 hover:bg-gray-50`;
    }
    return index === 0
      ? `${base} bg-green-600 border-green-600 text-white`
      : `${base} bg-red-600 border-red-600 text-white`;
  }

  /** Màu chữ ở chế độ Xem theo vị trí của lựa chọn đang lưu. */
  toggleTextClass(col: any, row: Record<string, any>): string {
    const value = row[col.fieldKey];
    if (isEmptyValue(value)) {
      return 'text-gray-400';
    }
    const index = this.getColOptions(col, col.gridKey, row).findIndex((o) => String(o.value) === String(value));
    if (index < 0) {
      return 'text-gray-800';
    }
    return index === 0 ? 'text-green-600' : 'text-red-600';
  }

  /** Màu chữ của ô lưới theo `TONE` của lựa chọn đang lưu (cột tuỳ chọn của SQL nguồn); `''` khi không khai. */
  cellToneClass(col: any, row: Record<string, any>): string {
    const value = row[col.fieldKey];
    // TONE chỉ đến từ nguồn SQL/API ⇒ cột khác khỏi tra lại danh sách mỗi lượt change detection
    if (isEmptyValue(value) || !isRemoteOptionSource(col.sourceKind)) {
      return '';
    }
    const option = this.getColOptions(col, col.gridKey, row).find((o) => String(o.value) === String(value));
    return toneTextClass((option as { tone?: string } | undefined)?.tone);
  }

  onCellChange(gridKey: string, rowData: Record<string, any>, fieldKey: string, value: any): void {
    this.gridTouched = true;
    const cellValue =
      qualityKind(this.renderedDoc) === 'HANDOVER' && gridKey === 'DELIVERER_REPS' && fieldKey === 'MEMBER_ID_NO'
        ? String(value ?? '')
            .replace(/\D/g, '')
            .slice(0, 12)
        : value;
    rowData[fieldKey] = cellValue;
    if (
      qualityKind(this.renderedDoc) === 'LAB' &&
      gridKey === 'CRITERIA' &&
      fieldKey === 'CRITERIA_VALUE' &&
      this.isQualitySensoryCell({ gridKey, fieldKey }, rowData)
    ) {
      rowData['CRITERIA_RESULT'] = cellValue;
    }
    // Cột cùng dòng phụ thuộc cột vừa đổi (vd Xã ← Tỉnh): xoá giá trị cũ rồi nạp danh sách theo giá trị mới
    const g = this.dynamicGrids().find((it) => it.gridKey === gridKey);
    const doc = this.renderedDoc;
    if (!(g && doc)) {
      return;
    }
    if (fieldKey === 'MEMBER_NAME' && isSignerGroupGrid(g.cols)) {
      this.signerDefaultPending.add(rowData); // chọn người đầu tiên của chức vụ ⇒ tự tick khi vai ký nạp xong (autoFillCol)
    }
    this.cascadeRow(doc, g, rowData, fieldKey);
    this.applyRowFormulas(g, rowData);
    this.gridRows.update((prev) => ({ ...prev }));
    this.applyDefaultExpressions(doc, true);
    this.cdr.detectChanges();
  }

  /** Tiêu đề khung đứng trước lưới của Biên bản bàn giao hồ sơ; `null` = lưới không mở khung mới. */
  handoverFrameTitle(gridKey: string): { title: string; required: boolean } | null {
    if (qualityKind(this.renderedDoc) !== 'HANDOVER') {
      return null;
    }
    // "Thành phần tham dự" trên 3 bảng đại diện nay là KHỐI cấu hình (29/10: 3 lưới chung khối S02_PARTICIPANTS)
    return gridKey === 'ATTACH_DOC' ? { title: 'Chứng từ kèm theo', required: true } : null;
  }

  /** Biểu mẫu QLCL (có luật QUALITY_POLICY): Biên bản bàn giao hồ sơ, Phiếu kiểm nghiệm chất lượng. */
  isQualityForm(): boolean {
    return !!qualityKind(this.renderedDoc);
  }

  isQualityLab(): boolean {
    return qualityKind(this.renderedDoc) === 'LAB';
  }

  readonly qualityStandardHint = QUALITY_STANDARD_HINT;

  /** Dải thông báo đầu form (vd Lần kiểm tra nhập chữ); `null` = không hiện. */
  readonly formNotice = signal<string | null>(null);

  selectedHeaderLabel(item: DynamicFormItem, value: unknown): string {
    const options = (item.props?.options ?? item.options ?? []) as Array<{ value: unknown; label: string }>;
    return options.find((option) => String(option.value) === String(value))?.label ?? stringifyValue(value);
  }

  /** Chữ của ô khoá; ô số đại lượng (props.mode = decimal) hiện `1.234.567`, năm/mã/ID giữ nguyên. */
  headerDisplayText(item: DynamicFormItem, value: unknown): string {
    const text = this.selectedHeaderLabel(item, value);
    const grouped = item.props?.['mode'] === 'decimal' && isGroupedNumberKey(item.key) && isPlainNumberText(text);
    return grouped ? this.formatNumber(text, 4) || text : text;
  }

  /** Ô số đầu form: control giữ chuỗi số thô như ô chữ trước đây (luật, lưu, so sánh không đổi). */
  onHeaderNumberChange(control: any, value: number | null | undefined): void {
    const next = value === null || value === undefined ? '' : String(value);
    if (String(control?.value ?? '') === next) {
      return;
    }
    control?.setValue(next);
    control?.markAsDirty();
    control?.markAsTouched();
  }

  onHeaderSelectChange(control: any, value: unknown): void {
    control?.setValue(value);
    control?.markAsDirty();
    control?.markAsTouched();
  }

  headerControlError(item: DynamicFormItem, control: any): string | null {
    if (!this.ruleErrorsRevealed || this.formLocked()) {
      return null;
    }
    if (item.key === QUALITY_LOCATION_FIELD && this.inlineHeaderErrors()) {
      return qualityLocationFullyChosen(this.getRawValues()) ? null : QUALITY_LOCATION_FULL_MESSAGE;
    }
    if (item.key === 'QUALITY_LOCATION_ID' && qualityKind(this.renderedDoc)) {
      return qualityLocationError(this.getRawValues(), qualityKind(this.renderedDoc));
    }
    // Ô tự điền bị khoá: control disabled không bao giờ invalid ⇒ đọc thẳng luật, chỉ khi lượt Lưu đã chạm tới ô
    if (this.lockedFieldTemplate && item.formControlTemplate === this.lockedFieldTemplate) {
      return control?.touched ? this.headerFieldRuleError(item.key) : null;
    }
    return control?.invalid ? this.headerFieldRuleError(item.key) : null;
  }

  gridValidationError(grid: any): string | null {
    if (!this.ruleErrorsRevealed || this.formLocked() || !this.isGridVisible(grid.gridKey)) {
      return null;
    }
    const rows = this.gridRows()[grid.gridKey] ?? [];
    const keys = this.visibleCols(grid).map((col: any) => col.fieldKey);
    const count = rows.filter((row) => keys.some((key: string) => !isEmptyValue(row[key]))).length;
    if (grid.minRows > 0 && count < grid.minRows) {
      return `Vui lòng nhập ít nhất ${grid.minRows} dòng cho ${this.gridTitle(grid)}.`;
    }
    if (grid.maxRows > 0 && count > grid.maxRows) {
      return `${this.gridTitle(grid)} chỉ được có tối đa ${grid.maxRows} dòng.`;
    }
    const rules = this.activeRules().filter((rule) => rule.gridKey === grid.gridKey);
    if (!rules.length) {
      return null;
    }
    const data = this.buildSaveData(this.getRawValues());
    return validateDocRules(rules, this.docRuleContext(data.attrs ?? {}, data.gridAttrs ?? {}))
      .find((violation) => violation.severity === 'ERROR')?.message ?? null;
  }
  /** Nội dung dải đầu form do thiếu dòng ở bảng (để lần Lưu sau đủ dòng thì gỡ đúng dải đó). */
  private gridNotice: string | null = null;

  /** Ô viền đỏ: gắn lỗi lên control (validator chạy lại ở lần nhập sau sẽ tự xóa). */
  private flagInvalidField(fieldKey: string, errorKey = 'digitsOnly'): void {
    for (const form of this.getForms()) {
      const control = form.get(fieldKey);
      if (control) {
        control.setErrors({ ...control.errors, [errorKey]: true });
        control.markAsTouched();
        return;
      }
    }
  }

  /** Cuộn tới ô / bảng lỗi đầu tiên sau khi bấm Lưu (ô viền đỏ của form động hoặc dải cảnh báo đầu form). */
  private scrollToFirstInvalid(): void {
    setTimeout(() => {
      const target = document.querySelector('.ng-invalid.ng-touched, .p-invalid, [role="alert"]');
      target?.scrollIntoView({ behavior: 'smooth', block: 'center' });
    });
  }

  /** Phiếu kiểm tra chất lượng: Quy chuẩn mà chưa nạp được bảng chỉ tiêu ⇒ nhắc chọn Số hợp đồng / đủ vị trí kho. */
  qualityStandardEmptyHint(): boolean {
    this.formValueTick();
    return qualityStandardHintApplies(this.renderedDoc?.code, this.getRawValues(), this.gridRows()['CRITERIA']);
  }

  qualityStandardNeedsLocation(): boolean {
    this.formValueTick();
    const values = this.getRawValues();
    return values['CRITERIA_BASIS'] === 'STANDARD' && (!qualityLocationComplete(values) || !values['GOODS_NAME']);
  }

  /**
   * Lưới khóa toàn bộ theo điều kiện đầu form (vd BBNTBQ Giai đoạn Tổng hợp — BB_NTBQ.md "Khóa form: ẩn nút xóa/thêm dòng ở các
   * bảng") ⇒ ẩn Thêm dòng / "+" / Nhập Excel / cột xóa dòng. Đổi điều kiện (Giai đoạn khác) ⇒ nút hiện lại.
   */
  gridRowsLocked(grid: any): boolean {
    this.formValueTick();
    return isGridLockedByCondition(this.visibleCols(grid), () => this.currentValues());
  }

  /** Lưới đúng 1 dòng cố định theo cấu hình (MIN_ROWS = MAX_ROWS = 1, nhập tay) — không thêm / xóa / nhập Excel dòng. */
  isFixedRowGrid(grid: any): boolean {
    return isFixedSingleRowGrid(grid);
  }

  /** Lưới 1 dòng cố định đã có dòng ⇒ ẩn Thêm dòng (thêm nữa là vượt MAX_ROWS). */
  gridRowsFull(grid: any): boolean {
    return this.isFixedRowGrid(grid) && (this.gridRows()[grid.gridKey] ?? []).length >= 1;
  }

  /**
   * Nút xóa của một dòng: `ALLOW_DEL_ROW = 2` ⇒ chỉ dòng không bị khoá ô theo điều kiện của dòng (dòng nạp từ nguồn khoá,
   * dòng thêm tay xoá được — grid-row-delete.util.ts); 0 / 1 như cũ (cột xóa do {@link canDeleteGridRows} quyết).
   */
  canDeleteGridRow(gridKey: string, row: Record<string, unknown>): boolean {
    const grid = this.dynamicGrids().find((g) => g.gridKey === gridKey);
    return isGridRowDeletable(grid, row, () => this.currentValues());
  }

  /** Cột / nút xóa dòng: cấu hình cho xóa, form mở, lưới không khoá theo điều kiện, không phải lưới 1 dòng cố định. */
  canDeleteGridRows(grid: any): boolean {
    return grid.allowDelRow !== 0 && !this.formLocked() && !this.gridRowsLocked(grid) && !this.isFixedRowGrid(grid);
  }

  qualityCanAddGrid(key: string): boolean {
    this.formValueTick();
    return !this.isQualityLab() || key !== 'DOSSIER_DOC' || qualityLocationComplete(this.getRawValues());
  }

  isQualitySensoryCell(col: any, row: Record<string, any>): boolean {
    return sensoryQualityCell(qualityKind(this.renderedDoc), col.gridKey, col.fieldKey ?? col.field, row);
  }

  /** Cột tách lưới thành nhiều bảng con: `DOC_TYPE_GRID.GROUP_BY_FIELD` (29/10; PKNCL/PKTCL khai CRITERIA_GROUP). */
  gridGroupByField(grid: any): string | null {
    return grid.groupByField ? String(grid.groupByField) : null;
  }

  /**
   * Cột tách bảng ẩn khỏi bảng (tiêu đề bảng con đã nói giá trị). Lưới cho thêm dòng thì giữ cột: dòng mới phải chọn được
   * nhóm, không thì rơi vào "Khác" mà không sửa được — và luật bắt buộc trên cột ẩn sẽ chặn lưu.
   */
  isGroupColHidden(grid: any, fieldKey: string): boolean {
    const groupBy = this.gridGroupByField(grid);
    return !!groupBy && fieldKey === groupBy && grid.allowAddRow === 0;
  }

  /** Cột của dòng tổng — cùng tập cột với bảng để ô tổng thẳng cột. */
  totalRowCols(grid: any): any[] {
    return this.visibleCols(grid).filter((col: any) => !this.isGroupColHidden(grid, col.fieldKey));
  }

  displayGridGroups(grid: any): { title: string; rows: any[] }[] {
    const rows = this.gridRows()[grid.gridKey] ?? [];
    const groupBy = this.gridGroupByField(grid);
    if (!groupBy || !rows.length) {
      return [{ title: '', rows }];
    }
    const groups = new Map<string, any[]>();
    for (const row of rows) {
      const title = String(row[groupBy] ?? '').trim() || (groupBy === 'CRITERIA_GROUP' ? 'Chỉ tiêu khác' : 'Khác');
      if (!groups.has(title)) {
        groups.set(title, []);
      }
      groups.get(title)!.push(row);
    }
    return Array.from(groups, ([title, groupedRows]) => ({ title, rows: groupedRows }));
  }

  gridEmptyMessage(key: string): string {
    const own = gridEmptyMessageFor((this.renderedDoc ?? this.selectedDoc)?.code, key);
    if (own) {
      return own;
    }
    if (this.isQualityLab() && key === 'DOSSIER_DOC') {
      // DTNN_2026_PM-751: "Chưa có hồ sơ kèm theo" chỉ ở màn Xem; Thêm mới/Sửa chưa đủ cấp kho thì nhắc chọn đủ.
      if (!this.formLocked() && !qualityLocationComplete(this.getRawValues())) {
        return 'Chọn đủ Điểm kho, Kho, Ngăn, Lô trước để lấy được danh sách chứng từ';
      }
      return 'Chưa có hồ sơ kèm theo';
    }
    if (this.vtUi()) {
      return this.formLocked() ? QUALITY_VT_GRID_EMPTY_VIEW : QUALITY_VT_GRID_HINT_EMPTY;
    }
    return this.formLocked()
      ? 'Chưa có dòng dữ liệu nào.'
      : 'Chưa có dòng dữ liệu nào. Bấm Thêm dòng ở trên để nhập dữ liệu cho lưới này.';
  }

  private blankQualityRow(grid: any): Record<string, any> {
    const row: Record<string, any> = {};
    if (!grid || !qualityBlankGrid(qualityKind(this.renderedDoc), grid.gridKey, this.renderedDoc?.code)) {
      return row;
    }
    for (const col of grid.cols ?? []) {
      row[col.fieldKey] = evaluateDefaultExpr(col.defaultExpr ?? '', this.currentValues(), this.gridRows()) ?? '';
    }
    return row;
  }

  private syncQualitySummary(): void {
    if (!this.isQualityLab() || this.formLocked()) {
      return;
    }
    const values = this.getRawValues();
    const s = summarizeQuality(this.gridRows(), values['CRITERIA_BASIS']);
    for (const [key, value] of Object.entries({
      PKNCL_CRITERIA_TOTAL: String(s.total),
      PKNCL_CRITERIA_DONE: String(s.done),
      PKNCL_CRITERIA_FAILED: String(s.failed),
      RESULT: s.result,
    })) {
      this.setFieldValue(key, value, false);
    }
    if (stringifyValue(values['CONCLUSION_MANUAL']) !== '1') {
      this.setFieldValue('CONCLUSION', s.result, false);
    }
  }

  private syncQualityLabels(): void {
    if (qualityKind(this.renderedDoc) !== 'HANDOVER') {
      return;
    }
    const category = scalarText(this.getRawValues()['GOODS_CATEGORY']);
    const sample = ({ GAO: 'gạo', THOC: 'thóc', MUOI: 'muối' } as Record<string, string>)[category] ?? 'hàng';
    let changed = false;
    const items = this.dynamicFormConfig().map((item) => {
      const field = this.renderedDoc?.fields?.find((f) => f.fieldKey === item.key);
      if (!field?.label) {
        return item;
      }
      let label = field.label.replaceAll('Mẫu hàng', `Mẫu ${sample}`);
      if (category === 'THOC') {
        label = label.replaceAll(/, Giấy xác nhận an toàn thực phẩm|, Giấy xác nhận ATTP/g, '');
      }
      if (label === item.label) {
        return item;
      }
      changed = true;
      return { ...item, label };
    });
    if (changed) {
      this.dynamicFormConfig.set(items);
    }
  }

  /** Cột có DEFAULT_EXPR dạng công thức theo dòng (vd Thành tiền = Số lượng × Đơn giá): hệ thống tính, không nhập tay. */
  isFormulaCol(col: any): boolean {
    return isRowFormulaExpr(col?.defaultExpr);
  }

  private applyRowFormulas(g: any, row: Record<string, any>): void {
    for (const col of g.cols || []) {
      if (isRowFormulaExpr(col.defaultExpr)) {
        row[col.fieldKey] = evaluateRowFormula(col.defaultExpr, row) ?? '';
      }
    }
  }

  isCellChecked(value: unknown): boolean {
    return (
      value === true || value === 1 || (typeof value === 'string' && ['1', 'TRUE'].includes(value.trim().toUpperCase()))
    );
  }

  /** Ô tick có DEPENDS_ON cùng dòng (vd Người ký ← Họ và tên): chưa có ô cha thì chưa tick được. */
  isCheckCellDisabled(col: any, rowData: Record<string, any>): boolean {
    const g = this.dynamicGrids().find((it) => it.gridKey === col.gridKey);
    return !!g && this.rowParentKeys(g, col).some((key) => isEmptyValue(rowData?.[key]));
  }

  /** Lưu '1' / '0' để luật SUM(GRID.FIELD) của BE đếm được; cột có luật `SUM(GRID.FIELD) <= 1` ⇒ tick dòng này bỏ tick dòng khác. */
  onCheckCellChange(gridKey: string, rowData: Record<string, any>, fieldKey: string, checked: boolean): void {
    const grid = this.dynamicGrids().find((it) => it.gridKey === gridKey);
    if (checked && fieldKey === SIGNER_TICK_KEY && grid && isSignerGroupGrid(grid.cols)) {
      // Bảng có cột vai ký (BBLM — Đại diện Điểm kho): mỗi chức vụ 1 người ký, chức vụ khác giữ nguyên tick
      untickOthersInGroup(this.gridRows()[gridKey] || [], rowData);
    } else if (checked && fieldKey === SIGNER_TICK_KEY && grid && isSignerExclusiveGrid(grid.cols)) {
      // Bảng có cột nhóm "chỉ loại trừ" (BBBGM): tick người mới thì bỏ tick người cùng chức vụ / chức danh, không tự tick, không bắt buộc
      untickOthersInExclusiveGroup(this.gridRows()[gridKey] || [], rowData);
    } else if (checked && this.isSingleCheckCol(gridKey, fieldKey)) {
      for (const row of this.gridRows()[gridKey] || []) {
        if (row !== rowData && this.isCellChecked(row[fieldKey])) {
          row[fieldKey] = '0';
        }
      }
    }
    this.onCellChange(gridKey, rowData, fieldKey, checked ? '1' : '0');
  }

  private isSingleCheckCol(gridKey: string, fieldKey: string): boolean {
    return (this.renderedDoc?.rules ?? []).some(
      (r: any) =>
        (r.status === null || r.status === undefined || r.status === 1) &&
        r.ruleKind?.toUpperCase() === 'EXPR' &&
        isSingleCheckRuleFor(r.ruleParam, gridKey, fieldKey),
    );
  }

  /** Cột lưới có READONLY_WHEN đúng cho dòng này (ngữ cảnh = đầu form + dòng) ⇒ ô chỉ đọc. */
  isGridCellReadonly(col: any, row: Record<string, unknown>): boolean {
    return evaluateGridCellReadonly(col?.readonlyWhen, () => this.currentValues(), row);
  }

  isNumberCol(col: any): boolean {
    const w = (col.widget || '').toUpperCase();
    return w === 'NUMBER' || col.dataType === 'NUMBER';
  }

  /** Cột số là năm (vd Năm sản xuất MFG_YEAR) ⇒ không ngăn nghìn. */
  isYearCol(col: any): boolean {
    return this.isNumberCol(col) && isYearFieldKey(col.fieldKey ?? col.field);
  }

  /** Số của một cột lưới để hiển thị: năm giữ nguyên (2026), còn lại kiểu Việt Nam (1.234,5). */
  formatColNumber(col: any, value: unknown): string {
    if (!this.isYearCol(col)) {
      return this.formatNumber(value, 4);
    }
    const n = this.toNumber(value);
    return n === null ? '' : String(Math.trunc(n));
  }

  /** Số cột trong lưới, gắn `customTemplate` dùng chung + `gridKey` để ô đọc đúng options/gọi đúng lưới khi xoá.
   *  `index` là BẮT BUỘC: core (`computedColumn`) lọc bỏ hẳn mọi cột không có `index` truthy khỏi thân bảng. */
  isGridVisible(gridKey: string): boolean {
    return this.visibleGridKeys().has(gridKey);
  }

  /** Tiêu đề khối có lưới hiện khi khối còn ít nhất 1 lưới hoặc 1 trường đang hiện (thẻ xem trước không tính). */
  blockVisible(gridKeys: string[], items: DynamicFormItem[]): boolean {
    this.formValueTick();
    return (
      gridKeys.some((key) => this.isGridVisible(key)) ||
      // visibleWhen của trường do resolveVisibilityConfig dựng, tự đọc ngữ cảnh — không dùng tham số
      items.some(
        (item) =>
          !String(item.key).startsWith('__PREVIEW_CARD_') &&
          !item.hidden &&
          (item.visibleWhen?.(undefined, undefined as never) ?? true),
      )
    );
  }

  /** Tên lưới: lưới đứng riêng khối luôn hiện; lưới trong khối chung chỉ hiện khi từ 2 lưới của khối đang hiện. */
  gridTitleShown(blockGridKeys: string[]): boolean {
    return blockGridKeys.length === 0 || blockGridKeys.filter((key) => this.isGridVisible(key)).length > 1;
  }

  /** Tiêu đề khối (đoạn `title` của bố cục) — cùng quy tắc với nhãn nhóm của form, kể cả khối `NOTITLE_` không tiêu đề. */
  blockTitle(title: string, sectionCode: string): string {
    return this.formatSectionTitle(title, sectionCode);
  }

  visibleCols(grid: any): any[] {
    return this.visibleGridCols()[grid.gridKey] ?? grid.cols ?? [];
  }

  gridColumns(grid: any): ColumnDefinition[][] {
    const cols: ColumnDefinition[] = this.visibleCols(grid)
      .filter((col: any) => !this.isGroupColHidden(grid, col.fieldKey))
      .map((col: any, i: number) => ({
        ...col,
        field: col.fieldKey,
        header: this.gridColLabel(col) + (col.isRequired ? ' *' : ''),
        customTemplate: this.gridCellTemplate,
        gridKey: grid.gridKey,
        index: i + 1,
        minWidth: GRID_COL_MIN_WIDTH[String(col.widget ?? '').toUpperCase()] ?? GRID_COL_MIN_WIDTH['INPUT'],
      }));
    if (this.vtUi()) {
      // md 08: (xóa dòng) · STT · các cột — cột xóa đứng đầu, bảng tắt isShowOrder và tự đếm STT
      const lead: ColumnDefinition[] = [];
      if (this.canDeleteGridRows(grid)) {
        lead.push({ field: '__action__', header: '', width: '48px', customTemplate: this.gridDeleteTemplate, gridKey: grid.gridKey });
      }
      lead.push({ field: '__stt__', header: 'STT', width: '56px', customTemplate: this.gridSttTemplate, gridKey: grid.gridKey });
      const vtMinWidth = (c: any): string =>
        (({ FILE: '200px', TOGGLE: '150px' }) as Record<string, string>)[String(c.widget ?? '').toUpperCase()] ?? '150px';
      return [[...lead, ...cols.map((c) => ({ ...c, minWidth: vtMinWidth(c) }))].map((c, i) => ({ ...c, index: i + 1 }))];
    }
    if (this.canDeleteGridRows(grid)) {
      cols.push({
        field: '__action__',
        header: 'Thao tác',
        width: '64px',
        isFrozen: true,
        alignFrozen: 'right',
        customTemplate: this.gridDeleteTemplate,
        gridKey: grid.gridKey,
        index: cols.length + 1,
      });
    }
    return [cols];
  }

  /** Tên lưới (DOC_TYPE_GRID.NAME) có thể chứa biến `{FIELD_KEY}` / `{FIELD_KEY|chữ dự phòng}` — xem `resolveGridTitle`. */
  gridTitle(grid: { name?: string | null; gridKey: string }): string {
    return this.resolveHeaderVariables(grid.name || grid.gridKey);
  }

  /**
   * Nhãn cột lưới (LABEL của DOC_TYPE_FIELD) cũng nhận biến như tên lưới, vd
   * "Thời điểm hút khí lô/ngăn {GOODS_CATEGORY:lower|thóc (gạo)} …" đổi theo Loại hàng.
   */
  gridColLabel(col: { label?: string | null; fieldKey?: string }): string {
    return this.resolveHeaderVariables(col.label || col.fieldKey || '');
  }

  /** Thay biến `{FIELD_KEY}` trong chữ khai cấu hình bằng nhãn giá trị ô đầu form — xem `resolveGridTitle`. */
  private resolveHeaderVariables(raw: string): string {
    if (!raw.includes('{')) {
      return raw;
    }
    this.formValueTick(); // chữ đổi theo giá trị ô đầu form
    const values = this.getRawValues();
    const items = this.dynamicFormConfig();
    return resolveGridTitle(raw, (key) => {
      const value = values[key];
      if (isEmptyValue(value)) {
        return undefined;
      }
      const options = items.find((it) => it.key === key)?.options as { label: string; value: unknown }[] | undefined;
      const hit = options?.find((o) => String(o.value) === String(value));
      // Giá trị người dùng nhập đi vào câu báo lỗi, mà toast in câu bằng [innerHTML] ⇒ bỏ < > để không chèn được thẻ HTML
      return (hit?.label ?? String(value)).replaceAll(/[<>]/g, '');
    });
  }

  /** Đặt số dòng/trang = tổng số dòng thật, để `paginator:false` hiện ĐỦ mọi dòng, không bị cắt ở mặc định 10. */
  gridPageSize(gridKey: string): number {
    return Math.max((this.gridRows()[gridKey] || []).length, 1);
  }

  /** '' = chưa chọn (ô lưới lẫn field vùng đầu form); cmm-select cần null để hiện placeholder và ẩn nút X; số chuyển sang chuỗi để khớp với options (PrimeNG so sánh ===). */
  cellSelectValue(value: unknown): unknown {
    if (value === '' || value === undefined || value === null) {
      return null;
    }
    return typeof value === 'number' ? String(value) : value;
  }

  /** Props của ô chọn trong lưới; bám theo mảng options nên ổn định khi options không đổi. */
  gridSelectProps(options: { label: string; value: any }[]): Record<string, unknown> {
    let props = this.selectPropsCache.get(options);
    if (!props) {
      props = {
        options,
        optionLabel: 'label',
        optionValue: 'value',
        fluid: true,
        filter: true,
        showClear: true,
        appendTo: 'body',
        placeholder: '-- Chọn --',
      };
      this.selectPropsCache.set(options, props);
    }
    return props;
  }

  private readonly multiselectPropsCache = new WeakMap<object, Record<string, unknown>>();
  private readonly multiValueCache = new Map<string, string[]>();

  /**
   * Ô lưới lưu chuỗi "a,b" (dòng lưới là Map<String,String> ở backend); cmm-multiselect cần mảng. Cache theo chuỗi
   * để cùng giá trị luôn ra CÙNG một mảng — trả mảng mới mỗi lần change detection thì ô tưởng giá trị vừa đổi.
   */
  cellMultiValue(value: unknown): string[] {
    const raw = Array.isArray(value) ? value.join(',') : stringifyValue(value);
    let arr = this.multiValueCache.get(raw);
    if (!arr) {
      arr = raw
        .split(',')
        .map((s) => s.trim())
        .filter((s) => s.length > 0);
      this.multiValueCache.set(raw, arr);
    }
    return arr;
  }

  cellMultiToString(selected: unknown): string {
    return Array.isArray(selected) ? selected.join(',') : '';
  }

  /** Props của ô chọn nhiều trong lưới; bám theo mảng options nên ổn định khi options không đổi. */
  gridMultiselectProps(options: { label: string; value: any }[]): Record<string, unknown> {
    let props = this.multiselectPropsCache.get(options);
    if (!props) {
      props = {
        options,
        optionLabel: 'label',
        optionValue: 'value',
        fluid: true,
        filter: true,
        showClear: true,
        display: 'chip',
        appendTo: 'body',
        placeholder: '-- Chọn --',
      };
      this.multiselectPropsCache.set(options, props);
    }
    return props;
  }

  private readonly selectPropsCache = new WeakMap<object, Record<string, unknown>>();
  private readonly dateCache = new Map<string, Date>();
  readonly gridDateProps = {
    fluid: true,
    dateFormat: 'dd/mm/yy',
    showIcon: true,
    showClear: true,
    placeholder: 'dd/mm/yyyy',
  };

  /** Số hiển thị kiểu Việt Nam: `.` ngăn nghìn, `,` thập phân; rỗng/không phải số ⇒ chuỗi rỗng. */
  formatNumber(value: unknown, maxFractionDigits = 4): string {
    const n = this.toNumber(value);
    return n === null ? '' : n.toLocaleString('vi-VN', { maximumFractionDigits: maxFractionDigits });
  }

  toNumber(value: unknown): number | null {
    if (value === '' || value === null || value === undefined) {
      return null;
    }
    const n = Number(value);
    return Number.isFinite(n) ? n : null;
  }

  /** Ô ngày lưu chuỗi `yyyy-MM-dd` (như input type=date trước đây); datepicker cần Date. */
  toDate(value: unknown): Date | null {
    if (typeof value !== 'string' || !/^\d{4}-\d{2}-\d{2}/.test(value)) {
      return null;
    }
    let date = this.dateCache.get(value);
    if (!date) {
      const [y, m, d] = value.slice(0, 10).split('-').map(Number);
      date = new Date(y, m - 1, d);
      this.dateCache.set(value, date);
    }
    return date;
  }

  fromDate(value: Date | Date[] | null | undefined): string {
    const date = Array.isArray(value) ? value[0] : value;
    if (!(date instanceof Date) || Number.isNaN(date.getTime())) {
      return '';
    }
    const mm = String(date.getMonth() + 1).padStart(2, '0');
    const dd = String(date.getDate()).padStart(2, '0');
    return `${date.getFullYear()}-${mm}-${dd}`;
  }

  calculateGridTotal(gridKey: string, fieldKey: string): number {
    const headerKey = this.gridTotalHeaderKey(gridKey, fieldKey);
    if (headerKey) {
      // Ô đầu form mang tổng của cột (vd dòng I của BBDC: SL theo HĐ ký chỉ có ở tổng — bien-ban-doi-chieu.md:132,139)
      this.formValueTick();
      const val = Number.parseFloat(String(this.getRawValues()[headerKey] ?? ''));
      return Number.isNaN(val) ? 0 : val;
    }
    const rows = this.gridRows()[gridKey] || [];
    let sum = 0;
    for (const r of rows) {
      const val = Number.parseFloat(r[fieldKey]);
      if (!Number.isNaN(val)) {
        sum += val;
      }
    }
    return sum;
  }

  /**
   * Chỉ hiện tổng ở cột đã được khai báo bằng DEFAULT_EXPR = SUM(GRID.FIELD), hoặc cột có ô đầu form mang tổng theo quy ước
   * tên `NH_SUM_<LƯỚI>_<CỘT>` (cấu hình sẵn ở BBDC, BBKK, BKCH, PNK…).
   */
  shouldShowGridTotal(gridKey: string, fieldKey: string): boolean {
    return (this.renderedDoc?.fields ?? []).some((field) => isSumDefaultExprFor(field.defaultExpr, gridKey, fieldKey))
      || this.gridTotalHeaderKey(gridKey, fieldKey) !== null;
  }

  /**
   * Ô đầu form `NH_SUM_<LƯỚI>_<CỘT>` KHÔNG khai SUM(…) — tổng của cột không cộng từ các dòng mà lấy nguồn riêng (vd SL theo
   * HĐ ký của BBDC chỉ ở dòng I, dòng ngăn kho để trống; Tổng cộng = dòng I). Ô khai SUM(…) giữ cách cộng dòng như cũ.
   */
  private gridTotalHeaderKey(gridKey: string, fieldKey: string): string | null {
    const key = `NH_SUM_${gridKey}_${fieldKey}`.toUpperCase();
    const field = (this.renderedDoc?.fields ?? []).find((f) => String(f.fieldKey ?? '').toUpperCase() === key);
    return field && !isSumDefaultExprFor(field.defaultExpr, gridKey, fieldKey) ? field.fieldKey : null;
  }

  /**
   * Cờ `printable` của `/render` (biểu mẫu đang dựng): false = loại chứng từ không khai mẫu in và bản ghi không có văn bản
   * lưu ⇒ ẩn Xem văn bản (bấm chắc chắn lỗi "chưa có mẫu in", vd Nhập hàng vào kho). Thiếu cờ (BE cũ) ⇒ hiện như trước.
   */
  printable(): boolean {
    return (this.renderedDoc as { printable?: boolean | null } | null)?.printable !== false;
  }

  /**
   * Xem văn bản theo mẫu (quy-uoc-ql-nk.md: "In/xem trước" ở cả chế độ Xem lẫn Thêm mới / Sửa):
   * - form đang mở sửa (Thêm mới / Cập nhật): điền mẫu bằng dữ liệu ĐANG NHẬP, chưa cần lưu;
   * - chế độ Xem: văn bản của bản ghi đã lưu (nháp sinh lại từ mẫu, đã trình thì bản đóng băng / đã ký).
   * Luôn PDF. Các trường nội dung được ACTION_POLICY cho phép có thể sửa ngay trong popup.
   */
  onPreviewPrint(): void {
    const id = this.currentDocHeaderId();
    let source$: Observable<Blob>;
    if (!this.formLocked()) {
      const payload = this.buildPreviewPayload();
      if (!payload) {
        this.toastService.warn('Chưa chọn loại chứng từ để xem văn bản.');
        return;
      }
      source$ = this.documentDynamicService.renderPreviewFromForm(payload);
    } else if (id) {
      source$ = this.documentDynamicService.renderDocument(id, false, true);
    } else {
      this.toastService.warn('Chưa có bản ghi để xem văn bản.');
      return;
    }

    const data: DocumentPrintPreviewData = {
      source$,
      // Phê duyệt / Từ chối ngay trên màn xem trước, chỉ khi chứng từ đang chờ duyệt (phieu-xuat-kho.md, Xem văn bản)
      canDecide: this.formLocked() && this.canDecide(),
      // md 08: popup "Xem trước" + dòng "Vai trò đăng nhập: <tên người đăng nhập>"
      ...(this.vtUi()
        ? {
            title: 'Xem trước',
            subtitle: `Vai trò đăng nhập: ${this.currentUser.user()?.fullName ?? ''}`,
            sectionTitle: QUALITY_VT_PREVIEW_SECTION_TITLE,
          }
        : {}),
      ...(id && this.previewContentFields().length
        ? {
            loadContent: () =>
              this.documentDynamicService.getPreviewContent(id).pipe(
                map((content) => ({
                  ...content,
                  fields: this.formLocked()
                    ? content.fields
                    : content.fields.map((field) => ({
                        ...field,
                        html: String(this.getFormValues()?.[field.fieldKey] ?? field.html),
                      })),
                })),
              ),
            saveContent: (request: import('../../dto/document-dynamic.dto').DocPreviewContentRequest) =>
              this.documentDynamicService.savePreviewContent(id, request),
            onContentSaved: (content: import('../../dto/document-dynamic.dto').DocPreviewContent) => {
              content.fields.forEach((field) => {
                this.setFieldValue(field.fieldKey, field.html);
              });
            },
            reloadSource: () =>
              this.formLocked()
                ? this.documentDynamicService.renderDocument(id, false, true)
                : this.documentDynamicService.renderPreviewFromForm(this.buildPreviewPayload()!),
          }
        : {}),
    };
    this.dialogService.openDialog(DocumentPrintPreviewDialogComponent, data, { width: '960px' }).subscribe((result) => {
      if (result === 'approve') {
        this.onApprove();
      } else if (result === 'reject') {
        this.onReject();
      }
    });
  }

  /**
   * Payload xem trước = đúng dữ liệu sẽ gửi khi lưu (`attrs` + `gridAttrs`), nhưng KHÔNG kiểm hợp lệ và không đòi đủ
   * dòng lưới: xem trước là để soát văn bản, không phải để lưu. `null` khi chưa chọn loại chứng từ.
   */
  private buildPreviewPayload(): DocHeaderDto | null {
    const doc = this.selectedDoc;
    const values = this.getFormValues();
    if (!(doc && values)) {
      return null;
    }
    const id = this.currentDocHeaderId();
    return {
      direction: this.currentDirection().toUpperCase(),
      docTypeCode: doc.code,
      ...(id ? { docHeaderId: id } : {}),
      ...this.buildSaveData(values),
    };
  }

  /** Lưu bản Dự thảo (tạo mới hoặc cập nhật), trạng thái giữ nguyên. */
  onSaveDraft(): void {
    const minutes = this.buildMinutes();
    if (minutes) {
      this.runAction(
        minutes.pipe(
          switchMap((m) =>
            m.docHeaderId ? this.documentDynamicService.updateMinutes(m) : this.documentDynamicService.createMinutes(m),
          ),
        ),
        this.savedDraftMessage(),
        true,
      );
    }
  }

  /**
   * Toast sau khi Lưu: câu riêng theo loại chứng từ khai ở khoá i18n `documentSaved.<DOC_TYPE_CODE>` (vd BBKTDK
   * "Đã lưu biên bản kiểm tra độ kín lô hàng"); không khai thì giữ câu cũ.
   */
  private savedDraftMessage(): string {
    const key = `documentSaved.${this.selectedDoc?.code ?? ''}`;
    const text = this.translate.instant(key);
    if (typeof text === 'string' && text.trim() !== '' && text !== key) {
      return text;
    }
    return this.vtUi() ? qualityVtSavedMessage(this.selectedDoc?.name) : 'Lưu chứng từ thành công.';
  }

  /**
   * Lưu bản Dự thảo rồi chạy đúng luồng nút Gửi duyệt (kênh QLVB · hình thức trình ký · popup Người ký). Popup Người ký
   * cần chứng từ đã có id nên không gộp lưu + gửi trong một lần gọi; hủy popup thì bản ghi vẫn là Dự thảo đã lưu.
   * Biên bản đối chiếu chỉ tiêu chất lượng (md 08): hỏi Hình thức gửi duyệt + Xác nhận TRƯỚC, đồng ý mới lưu rồi gửi
   * (prototype chạy lại nút gốc sau popup) — hủy popup thì không lưu gì.
   */
  onSaveAndSubmit(): void {
    // Kiểm luật ở bước gửi duyệt (STEP = 'SUBMIT') ngay trước khi lưu: thiếu thì không lưu, như BE (gửi duyệt bị chặn thì phần lưu rollback)
    const minutes = this.buildMinutes(RULE_STEP.SUBMIT);
    if (!minutes) {
      return;
    }
    const save$ = minutes.pipe(
      switchMap((m) => (m.docHeaderId ? this.documentDynamicService.updateMinutes(m) : this.documentDynamicService.createMinutes(m))),
    );
    if (this.vtUi()) {
      this.askSubmitOptions(this.currentDocHeaderId()).subscribe((result) => {
        if (result) {
          // md 08: chỉ báo "Đã gửi duyệt biên bản <Số>" khi gửi xong, không báo bước lưu
          this.runAction(save$, '', true, (saved) => this.sendSubmit(saved.docHeaderId ?? null, result, saved.docNo ?? null));
        }
      });
      return;
    }
    this.runAction(save$, 'Lưu chứng từ thành công.', true, (saved) => this.startSubmit(saved.docHeaderId ?? null));
  }

  /** Gửi duyệt bản Dự thảo ĐÃ LƯU: chọn hình thức trình ký → `PUT /submit`. Trình ký ngoài phải tải văn bản phê duyệt lên trước. */
  onSubmitRecord(): void {
    // Chỉ luật khai STEP kiểm sớm (trước popup trình ký / người ký) trên form đang mở; luật khác vẫn do BE kiểm khi gửi như trước
    if (!this.checkDocRules(true, RULE_STEP.SUBMIT, true)) {
      return;
    }
    this.startSubmit(this.currentDocHeaderId());
  }

  private startSubmit(id: number | null): void {
    if (!id || this.saving()) {
      return;
    }
    // Loại chứng từ ký qua QLVB (DOC_TYPE.EXT_SIGN_ENDPOINT, hanx 12/10): chỉ xác nhận rồi gửi thẳng, không popup hình thức.
    // Có thêm lựa chọn "Bên ngoài" (submitModes chứa EXTERNAL) ⇒ popup chọn giữa QLVB và upload văn bản.
    this.signerPlanApi.submitChannel(id).subscribe((channel) => {
      if (!channel.extSignEndpoint) {
        this.openSubmitApprovalDialog(id);
        return;
      }
      this.approvalFlow.offersExternal(id).subscribe((offersExternal) => {
        if (offersExternal) {
          this.openSubmitApprovalDialog(id);
          return;
        }
        confirmExtSign(this.dialogService, channel.endpointName).subscribe((ok) => {
          if (ok) {
            this.submitToExtSystem(id);
          }
        });
      });
    });
  }

  private submitToExtSystem(id: number): void {
    this.runAction(
      this.documentDynamicService.submit(id, { signSubmitMode: 'INTERNAL' }),
      'Đã gửi sang hệ thống quản lý văn bản ký.',
      false,
      (saved) => this.signAfterSubmit(id, saved),
    );
  }

  private openSubmitApprovalDialog(id: number): void {
    this.askSubmitOptions(id).subscribe((result) => {
      if (result) {
        this.sendSubmit(id, result, null);
      }
    });
  }

  /**
   * Popup "Hình thức gửi duyệt" theo hình thức của chứng từ (+ "Xác nhận gửi duyệt" với md 08); phát lựa chọn, hoặc `null`
   * khi người dùng đóng / không đồng ý / lỗi cấu hình. Trình ký ngoài phải kèm file văn bản phê duyệt.
   * `id` null = md 08 "Lưu và gửi duyệt" bản chưa lưu: chưa đọc được hình thức của chứng từ ⇒ popup đủ 2 lựa chọn.
   */
  private askSubmitOptions(id: number | null): Observable<VtSubmitChoice | null> {
    const vt = this.vtUi();
    let choice$: Observable<SubmitChoice | null>;
    if (vt) {
      choice$ = this.chooseVtSubmit(id);
    } else if (id) {
      choice$ = this.approvalFlow.chooseSubmit(id);
    } else {
      choice$ = of(null);
    }
    return choice$.pipe(
      take(1),
      switchMap((result) => {
        if (!result || result.extSystem) {
          return of(result);
        }
        if (result.signSubmitMode === 'EXTERNAL' && !result.file) {
          this.toastService.error('Vui lòng tải lên văn bản phê duyệt.');
          return of(null);
        }
        return vt ? this.askVtSignThenConfirm(id, result) : of(result);
      }),
    );
  }

  /**
   * md 08 theo prototype (thứ tự BA chốt theo prototype 29/10): Hình thức gửi duyệt → (trong hệ thống) kiểm chân người lập (R3) →
   * popup "Gửi duyệt — Ký số" → "Xác nhận gửi duyệt"; bên ngoài / ký SIM ⇒ chỉ "Xác nhận gửi duyệt". Phát lựa chọn kèm PIN; `null` khi
   * bị chặn hoặc người dùng đóng popup (Lưu và gửi duyệt chưa lưu gì).
   */
  private askVtSignThenConfirm(id: number | null, result: SubmitChoice): Observable<VtSubmitChoice | null> {
    const confirm = (choice: VtSubmitChoice): Observable<VtSubmitChoice | null> =>
      this.confirmVtSubmit().pipe(map((go) => (go ? choice : null)));
    if (result.signSubmitMode === 'EXTERNAL' || result.signMethod === 'SIM') {
      return confirm(result);
    }
    return this.vtFirstSignerAllowed(id).pipe(
      switchMap((ok) => (ok ? this.askVtSubmitPin() : of(null))),
      switchMap((pin) => (pin ? confirm({ ...result, pin }) : of(null))),
    );
  }

  /** R3 trước popup PIN; bản chưa lưu (Lưu và gửi duyệt lập mới) chưa có kế hoạch người ký ⇒ kiểm lại ngay trước khi gửi. */
  private vtFirstSignerAllowed(id: number | null): Observable<boolean> {
    if (!id) {
      return of(true);
    }
    return this.signerPlanApi.plan(id).pipe(
      take(1),
      catchError(() => of(null)),
      map((plan) => this.checkVtFirstSigner(plan?.steps?.[0])),
    );
  }

  /** R3 (md 08 dòng 130): chân ký đầu (người lập) không phải người đang đăng nhập ⇒ báo "Không gửi duyệt được", giữ Dự thảo. */
  private checkVtFirstSigner(step: Parameters<typeof qualityVtFirstSignerMismatch>[0]): boolean {
    if (qualityVtFirstSignerMismatch(step, accessTokenUsername(this.tokenService.getAccessToken()))) {
      this.toastService.error(qualityVtNoSignerMessage(this.currentUser.user()?.positionName));
      return false;
    }
    return true;
  }

  /** Popup "Gửi duyệt — Ký số" của prototype (không có dòng Chứng từ); phát mã PIN, `null` khi Hủy / ×. */
  private askVtSubmitPin(): Observable<string | null> {
    return this.dialogService
      .openDialog(
        VtSignDialogComponent,
        {
          title: QUALITY_VT_SUBMIT_SIGN_TITLE,
          hint: QUALITY_VT_SUBMIT_SIGN_HINT,
          confirmLabel: QUALITY_VT_SUBMIT_SIGN_CONFIRM,
          hideDocInfo: true,
        } satisfies VtSignDialogData,
        { width: '480px' },
      )
      .pipe(
        take(1),
        map((pin) => (typeof pin === 'string' && pin ? pin : null)),
      );
  }

  /** md 08: hộp Hình thức gửi duyệt với hình thức của chứng từ (khi đã có id) và ô theo md 08 (Số văn bản 100 ký tự, .pdf .jpg .jpeg .png). */
  private chooseVtSubmit(id: number | null): Observable<SubmitChoice | null> {
    const vtOptions: SubmitApprovalDialogData = {
      allowFile: true,
      extApprovalNoMaxLength: 100,
      fileAccept: QUALITY_VT_SUBMIT_FILE_ACCEPT,
      extApprovalNoPlaceholder: 'Nhập số văn bản',
      uploadHint: 'Tải lên văn bản phê duyệt',
      silentErrors: true,
      cancelIcon: 'pi pi-times',
    };
    const data$: Observable<SubmitApprovalDialogData> = id
      ? this.documentDynamicService.getApprovalMethods(id).pipe(
          map((methods) => ({
            ...vtOptions,
            submitModes: methods.submitModes,
            signMethods: methods.signMethods,
            defaultSignMethod: methods.defaultSignMethod,
          })),
        )
      : of(vtOptions);
    return data$.pipe(
      switchMap((data) => this.dialogService.openDialog(SubmitApprovalDialogComponent, data, { width: '520px' })),
      take(1),
      map((value) => (value as SubmitChoice | null) ?? null),
      catchError(() => of(null)),
    );
  }

  /** Gửi duyệt theo lựa chọn đã hỏi: QLVB → gửi thẳng; (trong hệ thống) chốt người ký → (ngoài) tải file → `PUT /submit`. */
  private sendSubmit(id: number | null, result: VtSubmitChoice, savedDocNo: string | null): void {
    if (!id) {
      return;
    }
    if (result.extSystem) {
      this.submitToExtSystem(id);
      return;
    }
    const vt = this.vtUi();
    const docNo = savedDocNo ?? this.currentDocNo();
    const isExternal = result.signSubmitMode === 'EXTERNAL';
    // Trình trong hệ thống: popup "Người ký" (chọn người ký thay theo bước) đã lưu xong mới gửi duyệt.
    // md 08 không có popup này: chỉ hiện khi có bước chưa tìm được người ký (không có thì BE không gửi được).
    let signers$: Observable<boolean>;
    if (isExternal) {
      signers$ = of(true);
    } else if (vt) {
      signers$ = this.confirmVtSignersIfNeeded(id);
    } else {
      signers$ = confirmSigners(this.dialogService, id);
    }
    signers$.subscribe((ok) => {
      if (!ok) {
        return;
      }
      // md 08 (28/10): gửi trong hệ thống ⇒ người lập ký chân 1 ngay khi gửi; ký SIM vẫn đi màn ký SIM sau khi gửi như cũ
      if (vt && !isExternal && result.pin) {
        this.submitVtWithSign(id, result, result.pin, docNo);
        return;
      }
      const documentIds: Observable<number[] | undefined> =
        isExternal && result.file
          ? this.documentDynamicService.uploadApprovalDocument(result.file).pipe(map((documentId) => [documentId]))
          : of(undefined);
      let successMessage = 'Gửi duyệt thành công.';
      if (vt) {
        successMessage = isExternal ? QUALITY_VT_EXTERNAL_SUBMITTED_MESSAGE : `Đã gửi duyệt biên bản ${docNo}`.trim();
      } else if (isExternal) {
        successMessage = 'Đã ghi nhận phê duyệt bên ngoài.';
      }
      this.runAction(
        documentIds.pipe(
          switchMap((ids) =>
            this.documentDynamicService.submit(id, {
              signSubmitMode: result.signSubmitMode,
              ...(result.signMethod ? { signMethod: result.signMethod } : {}),
              extApprovalNo: result.extApprovalNo,
              extApprovalDate: result.extApprovalDate,
              ...(ids ? { documentIds: ids } : {}),
            }),
          ),
        ),
        successMessage,
        false,
        (saved) => this.signAfterSubmit(id, saved),
      );
    });
  }

  /**
   * md 08 (dòng 130, 164–170): người lập đã nhập PIN ở popup "Gửi duyệt — Ký số" ⇒ gửi duyệt rồi ký chân 1 bằng PIN đó (bước đầu của
   * quy trình là người lập). Kiểm lại R3 (Lưu và gửi duyệt bản mới chưa kiểm được trước popup). Gửi được mà ký chân 1 lỗi ⇒ biên bản đã
   * Chờ duyệt, báo để người lập bấm Phê duyệt ký tiếp. Câu báo theo prototype (BA chốt theo prototype 29/10): "Đã gửi duyệt biên bản <Số>".
   */
  private submitVtWithSign(id: number, result: SubmitChoice, pin: string, docNo: string): void {
    this.signerPlanApi
      .plan(id)
      .pipe(
        take(1),
        catchError(() => of(null)),
      )
      .subscribe((plan) => {
        if (!this.checkVtFirstSigner(plan?.steps?.[0])) {
          return;
        }
        const submitAndSign$ = this.documentDynamicService
          .submit(id, {
            signSubmitMode: result.signSubmitMode,
            ...(result.signMethod ? { signMethod: result.signMethod } : {}),
            extApprovalNo: result.extApprovalNo,
            extApprovalDate: result.extApprovalDate,
          })
          .pipe(
            switchMap((submitted) =>
              this.documentDynamicService.approve(id, pin).pipe(
                catchError(() => {
                  this.toastService.warn('Đã gửi duyệt nhưng chưa ký được chân người lập — bấm Phê duyệt để ký.');
                  return of(submitted);
                }),
              ),
            ),
          );
        this.runAction(submitAndSign$, `Đã gửi duyệt biên bản ${docNo}`.trim(), false);
      });
  }

  /** md 08 (vt): hiện popup "Người ký" chỉ khi có bước ký bắt buộc chọn mà chưa có người; đủ người mặc định thì gửi luôn. */
  private confirmVtSignersIfNeeded(id: number): Observable<boolean> {
    return this.signerPlanApi.plan(id).pipe(
      take(1),
      catchError(() => of(null)),
      switchMap((plan) =>
        plan?.steps.some((s) => s.editable && !(s.chosenUsername ?? s.defaultUsername))
          ? confirmSigners(this.dialogService, id)
          : of(true),
      ),
    );
  }

  /** Gửi duyệt xong mà BE báo `simSignRequired` ⇒ mở ngay màn Ký số SIM; ký xong thì nạp lại chứng từ. */
  private signAfterSubmit(id: number, submitted: DocHeaderDto): void {
    this.simSign
      .signAfterSubmit({ baseUrl: SIM_SIGN_BASE.businessMinutes, id }, submitted)
      .subscribe((outcome) => {
        if (outcome === 'signed') {
          this.runAction(this.documentDynamicService.getMinutesById(id), '');
        }
      });
  }

  /**
   * Phê duyệt. Ký số SIM bật ⇒ màn "Ký số SIM" (BE lưu bản ký + hoàn thành bước, màn chỉ tải lại);
   * tắt ⇒ luồng cũ: nhập mã PIN ký số (popup Ký số). BE chỉ cho người được giao bước đang mở.
   */
  onApprove(): void {
    const id = this.currentDocHeaderId();
    if (!id) {
      return;
    }
    // Báo cáo kết quả chiều xuất: hộp "Xác nhận phê duyệt", không ký số (bao-cao-ket-qua.md §5)
    if (approvesWithoutPin(this.currentDirection(), this.selectedDoc?.code)) {
      this.dialogService
        .openDialog(DialogConfirmComponent, {
          title: 'Xác nhận phê duyệt',
          description: 'Phê duyệt báo cáo kết quả này?',
          iconType: DIALOG_ICON_ENUM.WARNING,
          btnCancelLabel: 'Hủy',
          btnConfirmLabel: 'Phê duyệt',
          submitHandler: (dialogRef: DynamicDialogRef) => dialogRef.close(true),
          closeHandler: (dialogRef: DynamicDialogRef) => dialogRef.close(false),
        })
        .subscribe((confirmed) => {
          if (confirmed) {
            this.runAction(
              this.documentDynamicService.approve(id, ''),
              'Đã duyệt báo cáo kết quả — hoàn thành quyết định xuất.',
            );
          }
        });
      return;
    }
    this.approvalFlow.chooseApprove(id).subscribe((method) => {
      if (method === 'REMOTE') {
        if (this.vtUi()) {
          this.approveVtWithPin(id);
        } else {
          this.approveWithPin(id);
        }
      } else if (method === 'SIM') {
        this.simSign.sign({ baseUrl: SIM_SIGN_BASE.businessMinutes, id }).subscribe((outcome) => {
          if (outcome === 'disabled') {
            this.toastService.error('Ký số SIM chưa được bật, liên hệ quản trị hệ thống.');
          } else if (outcome === 'signed') {
            // Toast "Ký số thành công" đã do màn ký hiện — chỉ nạp lại chứng từ (trạng thái, số hiệu, file ký).
            this.runAction(this.documentDynamicService.getMinutesById(id), '');
          }
        });
      }
    });
  }

  /** md 08: popup "Phê duyệt — Ký số" (mã PIN) thay hộp PIN chung. */
  private approveVtWithPin(id: number): void {
    // md 08: popup "Phê duyệt — Ký số" ghi "Ký chân: <khung> (k/n)" (bước ký của quy trình + chữ ký đã lưu), tự báo PIN
    // trống; ký xong thì popup Thông báo k/n. Không lấy được bước ký / chữ ký ⇒ vẫn ký được, câu báo chung.
    forkJoin({
      plan: this.signerPlanApi.plan(id).pipe(catchError(() => of(null))),
      detail: this.documentDynamicService.getMinutesById(id).pipe(catchError(() => of(null))),
    }).subscribe(({ plan, detail }) => {
      const steps = qualityVtSignSteps(plan?.steps);
      const before = qualityVtSignProgress(steps, detail?.signatures);
      this.dialogService
        .openDialog(
          VtSignDialogComponent,
          { docNo: this.currentDocNo(), signLabel: qualityVtSignLabel(before) },
          { width: '480px' },
        )
        .pipe(take(1))
        .subscribe((pin) => {
          if (typeof pin === 'string' && pin) {
            this.runAction(this.documentDynamicService.approve(id, pin), '', false, (saved) =>
              this.openVtNotice(
                qualityVtSignedMessage(
                  before,
                  qualityVtSignProgress(steps, saved?.signatures),
                  saved?.approvalStatus === DOCUMENT_APPROVAL_STATUS.approved,
                ),
              ),
            );
          }
        });
    });
  }

  private approveWithPin(id: number): void {
    openRequiredTextDialog(
      () => this.dialogService.openDialog(PinDialogComponent, {}, { width: '420px' }),
      () => this.toastService.warn('Vui lòng nhập mã PIN ký số.'),
    ).subscribe((pin) => {
      if (pin) {
        this.runAction(this.documentDynamicService.approve(id, pin), 'Phê duyệt thành công.');
      }
    });
  }

  /** Từ chối — lý do bắt buộc. */
  onReject(): void {
    const id = this.currentDocHeaderId();
    if (!id) {
      return;
    }
    const vt = this.vtUi();
    // md 08: popup "Từ chối phê duyệt"; xong thì popup Thông báo kèm lý do
    const labels: ReasonDialogLabels = vt
      ? {
          titleKey: 'Từ chối phê duyệt',
          reasonKey: 'Lý do từ chối',
          placeholderKey: 'Nhập lý do từ chối',
          confirmKey: 'Xác nhận từ chối',
          confirmIcon: 'pi pi-ban',
          closeKey: 'Đóng',
          requiredMessageKey: 'Vui lòng nhập lý do từ chối.',
          rows: 3,
          confirmSeverity: 'primary',
        }
      : {};
    openRequiredTextDialog(
      () => this.dialogService.openDialog(RejectDialogComponent, labels, { width: '520px' }),
      () => this.toastService.warn('Vui lòng nhập lý do từ chối.'),
    ).subscribe((reason) => {
      if (reason) {
        if (vt) {
          this.runAction(this.documentDynamicService.reject(id, reason), '', false, () =>
            this.openVtNotice(`Đã từ chối phê duyệt — biên bản chuyển trạng thái Từ chối. — Lý do: ${reason}`),
          );
          return;
        }
        this.runAction(this.documentDynamicService.reject(id, reason), 'Đã từ chối chứng từ.');
      }
    });
  }

  /** Hủy văn bản (Đã duyệt; Chờ duyệt nếu loại chứng từ cho) — lý do bắt buộc. */
  onCancelDocument(): void {
    const id = this.currentDocHeaderId();
    if (!id) {
      return;
    }
    const vt = this.vtUi();
    // md 08: popup "Hủy biên bản"; xong thì popup Thông báo "Đã hủy biên bản. Lý do: <lý do>"
    // Biểu mẫu QLCL khác (MD "Hủy văn bản"): popup "Hủy biên bản" · Đóng / Xác nhận hủy
    const quality = !!qualityKind(this.renderedDoc);
    const labels: ReasonDialogLabels = vt
      ? {
          titleKey: 'Hủy biên bản',
          reasonKey: 'Lý do hủy',
          placeholderKey: 'Nhập lý do hủy',
          confirmKey: 'Xác nhận hủy',
          confirmIcon: 'pi pi-ban',
          closeKey: 'Đóng',
          requiredMessageKey: 'Vui lòng nhập lý do hủy.',
          rows: 3,
          confirmSeverity: 'primary',
        }
      : {
          titleKey: quality ? 'qualityWorkflow.cancelMinutes.title' : 'qualityWorkflow.cancel.title',
          reasonKey: 'qualityWorkflow.cancel.reason',
          placeholderKey: quality ? 'qualityWorkflow.cancelMinutes.reasonPlaceholder' : 'qualityWorkflow.cancel.reasonPlaceholder',
          closeKey: 'common.close',
          requiredMessageKey: 'qualityWorkflow.cancel.reasonRequired',
          confirmKey: quality ? 'qualityWorkflow.cancelMinutes.confirm' : 'qualityWorkflow.action.cancelDoc',
          confirmIcon: 'pi pi-times-circle',
        };
    openRequiredTextDialog(
      () => this.dialogService.openDialog(RejectDialogComponent, labels, { width: '520px' }),
      () => this.toastService.warn('Vui lòng nhập lý do hủy.'),
    ).subscribe((reason) => {
      if (reason) {
        if (vt) {
          this.runAction(this.documentDynamicService.cancel(id, reason), '', false, () =>
            this.openVtNotice(`Đã hủy biên bản. Lý do: ${reason}`),
          );
          return;
        }
        this.runAction(this.documentDynamicService.cancel(id, reason), 'Đã hủy văn bản.');
      }
    });
  }

  onNextStep(): void {
    if (!this.recordId() || this.approvalWarning() || this.approvalStatus() !== this.approvalStatusCode.approved) {
      return;
    }
    if (!this.treePanel?.openNextStep(this.currentDocHeaderId())) {
      this.toastService.warn('Chưa tìm thấy bước tiếp theo trong cây quy trình của biên bản.');
    }
  }

  /**
   * Bản ghi đầu tiên mở theo route (Quyết định hoặc chứng từ của nhánh — BE đi ngược liên kết DECISION tới cùng cây)
   * ⇒ làm gốc cây tiến trình. Bản ghi mở / lưu từ trong cây giữ nguyên gốc cũ; cây tự nạp lại sau khi lưu.
   * Không xét chiều: F5 thì chiều (theo menu) có thể về sau form — gốc gán sẵn vô hại vì panel nạp lại khi chiều đổi.
   */
  private syncTreeDecision(): void {
    const id = this.currentDocHeaderId();
    if (!id || this.treeDecisionId() !== null) {
      return;
    }
    this.treeDecisionId.set(id);
  }

  /** Node cây tiến trình yêu cầu mở màn: có bản ghi ⇒ Xem bản ghi; không ⇒ lập mới, điền sẵn theo nhánh. */
  openTreeStep({ target, docType }: ProcessTreeOpenStep): void {
    this.treeRestoreNode.set(null);
    if (!docType) {
      return; // panel tự báo bước chưa gắn được biểu mẫu
    }
    if (target.noSignChain) {
      this.noSignChainDocTypes ??= new Set<string>();
      this.noSignChainDocTypes.add(docType.code);
    }
    if (target.mode === 'view' && target.recordId) {
      this.treeAddNodeId = null;
      // Biên bản QLCL mở từ cây: giữ số HĐ / số QĐ đã lưu, chỉ khoá (ô không có số lưu được mở khoá lại khi nạp form)
      this.treeLockedKeys = new Set(target.lockedFields ?? []);
      this.pendingFormValues = null;
      this.forceEdit.set(false);
      this.forceView.set(true);
      this.recordId.set(target.recordId);
      this.syncUrl(this.formUrl(Number(target.recordId), { docCode: docType.code, mode: 'view' }));
      this.onSelectDocType(docType, true);
      return;
    }
    // Số QĐ cấp trên (hoặc số QĐ giao NV của nhánh), Loại kiểm tra nhận qua cơ chế giữ giá trị khi dựng form
    this.forceView.set(false);
    this.pendingFormValues = Object.keys(target.prefill).length > 0 ? { ...target.prefill } : null;
    this.openBlankForm(docType, target.addNodeId ?? null, target.lockedFields ?? []);
  }

  /** Kết thúc nhập/xuất hàng từ cây xong ⇒ báo kết quả, nạp lại form (trạng thái thực hiện đổi). */
  onTreeChanged({ ok, message, action }: { ok: boolean; message?: string; action: 'start' | 'end' | 'reopen' }): void {
    const goods = this.currentDirection() === 'export' ? 'xuất hàng' : 'nhập hàng';
    if (action === 'reopen') {
      if (!ok) {
        this.toastService.error(message || 'Không mở lại hồ sơ xuất hàng được.');
        return;
      }
      this.toastService.success('Đã mở lại hồ sơ xuất hàng.');
      if (this.selectedDoc) {
        this.onSelectDocType(this.selectedDoc, true);
      }
      return;
    }
    const verb = action === 'start' ? 'bắt đầu thực hiện' : 'kết thúc';
    if (!ok) {
      this.toastService.error(message || `Không ${verb} ${goods} được.`);
      return;
    }
    this.toastService.success(`Đã ${verb} ${goods}.`);
    if (this.selectedDoc) {
      this.onSelectDocType(this.selectedDoc, true);
    }
  }

  /**
   * Mở chế độ sửa (vd `?mode=edit` từ danh sách / cây tiến trình) mà Quyết định đã Đang thực hiện / Hoàn thành ⇒
   * báo lý do; form tự khoá như chế độ Xem vì `canEditRecord` = false.
   */
  private warnIfExecutionLocked(): void {
    const execution = this.executionStatus();
    if (this.recordId() && !this.viewMode() && execution && execution !== DOCUMENT_EXECUTION_STATUS.notStarted) {
      this.toastService.warn(
        `Chỉ được chỉnh sửa quyết định khi Trạng thái thực hiện là "Chưa thực hiện". ` +
          `Quyết định này đang ở trạng thái "${this.executionStatusLabel()}".`,
      );
    }
  }

  /** Từ chế độ Xem sang Sửa: dựng lại form để mở khoá các ô (readonly được tính lúc dựng). */
  onEnterEdit(): void {
    const id = this.currentDocHeaderId();
    if (!(this.selectedDoc && id)) {
      return;
    }
    this.forceEdit.set(true);
    this.forceView.set(false);
    this.recordId.set(String(id));
    this.syncUrl(this.recordUrl(id));
    this.onSelectDocType(this.selectedDoc, true);
  }

  /** Xoá có hỏi lại; xong thì về danh sách. BE chỉ cho xoá bản Dự thảo. */
  onDelete(): void {
    const id = this.currentDocHeaderId();
    if (!id) {
      return;
    }
    this.dialogService
      .openDialog(DialogConfirmComponent, {
        // Cùng tiêu đề và câu hỏi với nút Xóa ở danh sách (md 08: "Xác nhận xóa" · "…xóa bản ghi đã chọn?")
        title: this.vtUi() ? 'Xác nhận xóa' : this.translate.instant(DELETE_CONFIRM_TITLE_KEY),
        description: this.vtUi()
          ? 'Bạn có chắc chắn muốn xóa bản ghi đã chọn?'
          : deleteConfirmDescription(
              this.translate,
              this.selectedDoc?.name,
              (this.renderedDoc as { docNo?: string } | null)?.docNo,
            ),
        iconType: DIALOG_ICON_ENUM.DELETE,
        btnCancelLabel: 'common.cancel',
        btnConfirmLabel: 'common.delete',
        submitHandler: (dialogRef: DynamicDialogRef) => {
          dialogRef.close(true);
          this.saving.set(true);
          this.documentDynamicService
            .deleteDocument(id)
            .pipe(finalize(() => this.saving.set(false)))
            .subscribe({
              next: () => {
                this.toastService.success(this.vtUi() ? 'Đã xóa bản ghi đã chọn' : 'Đã xóa chứng từ.');
                this.goBack();
              },
              // Lỗi đã được AppInterceptor hiện toast
              error: () => undefined,
            });
        },
        closeHandler: (dialogRef: DynamicDialogRef) => dialogRef.close(false),
      })
      .subscribe();
  }

  /** Mở form thêm mới kế thừa dữ liệu; chỉ tạo bản ghi sau khi người dùng chọn lại số hiệu và Lưu. */
  onClone(): void {
    const id = this.currentDocHeaderId();
    if (id && this.selectedDoc) {
      this.router.navigateByUrl(this.formUrl('create', { docCode: this.selectedDoc.code, cloneFrom: String(id) }));
    }
  }

  /**
   * Chứng từ để gửi đi: tạo mới thì kèm chiều / loại / ngữ cảnh menu; sửa thì lấy bản hiện có rồi đè
   * `attrs` / `gridAttrs` (vì `/update` ghi đè toàn bộ cột header). `null` khi form chưa sẵn sàng.
   */
  private buildMinutes(step: RuleStep = RULE_STEP.SAVE): Observable<DocHeaderDto> | null {
    const doc = this.selectedDoc;
    const values = this.getFormValues();
    if (!(doc && values) || this.saving()) {
      return null;
    }
    const hostError = this.saveGuard?.();
    if (hostError) {
      this.toastService.error(hostError);
      return null;
    }
    // Biểu mẫu QLCL (MD): báo lỗi một lượt — lỗi dưới từng ô bắt buộc, ô vị trí kho báo đúng cấp còn thiếu, thiếu
    // người ở bảng Thành phần thì dải cảnh báo đầu form; không chặn sớm bằng một toast chung.
    const kind = qualityKind(this.renderedDoc);
    const quality = !!kind;
    this.ruleErrorsRevealed = true;
    const locationError = quality ? qualityLocationError(values, kind) : null;
    if (locationError) {
      this.flagInvalidField('QUALITY_LOCATION_ID', 'qualityLocation');
    }
    // Phiếu kiểm nghiệm (DTNN_2026_PM-743): ô cây chưa đủ cấp thì chặn ngay, chưa chạy các kiểm tra còn lại.
    if (locationError && kind === 'LAB') {
      this.scrollToFirstInvalid();
      return null;
    }
    const gridError = this.gridRowCountError();
    if (!this.applyGridRowCountError(gridError, quality)) {
      return null;
    }
    const goodsError = this.gridGoodsError();
    if (goodsError) {
      this.toastService.error(goodsError);
      return null;
    }
    const rulesOk = this.checkDocRules(true, step);
    if (!rulesOk || locationError || gridError) {
      if (rulesOk) {
        this.toastService.error(locationError ?? gridError ?? '');
      }
      this.scrollToFirstInvalid();
      return null;
    }
    const data = this.buildSaveData(values);
    const id = this.currentDocHeaderId();
    if (id) {
      return this.documentDynamicService
        .getMinutesById(id)
        .pipe(map((current) => ({ ...this.editableHeader(current), ...data, docHeaderId: id })));
    }
    return of({
      direction: this.currentDirection().toUpperCase(),
      docTypeCode: doc.code,
      menuCode: this.activeMenuCode() ?? undefined,
      categoryCode: this.ctx.selectedGoods() ?? undefined,
      method: this.ctx.selectedMethod() ?? undefined,
      ...data,
    });
  }

  /** Lỗi số dòng lưới: QLCL báo ở dải đầu form và đi tiếp; biểu mẫu khác báo toast và chặn lưu (`false`). */
  private applyGridRowCountError(gridError: string | null, quality: boolean): boolean {
    if (!gridError) {
      if (this.gridNotice && this.formNotice() === this.gridNotice) {
        this.formNotice.set(null);
        this.gridNotice = null;
      }
      return true;
    }
    if (!quality) {
      this.toastService.error(gridError);
      return false;
    }
    this.formNotice.set(gridError);
    this.gridNotice = gridError;
    return true;
  }

  /** Hàng phụ thuộc Số QĐ: bản cũ hoặc dòng sao chép cũng phải khớp danh sách của QĐ hiện tại. */
  private gridGoodsError(): string | null {
    for (const grid of this.dynamicGrids()) {
      if (!this.isGridVisible(grid.gridKey)) {
        continue;
      }
      const col = this.visibleCols(grid).find(
        (c: any) =>
          c.fieldKey === 'GOODS_ID' &&
          c.widget === 'SELECT' &&
          c.sourceKind === 'SQL' &&
          parseFieldKeys(c.dependsOn).includes('DECISION_NO'),
      );
      if (!col) {
        continue;
      }
      const error = this.gridGoodsRowError(grid, col);
      if (error) {
        return error;
      }
    }
    return null;
  }

  private gridGoodsRowError(grid: any, col: any): string | null {
    const rows = this.gridRows()[grid.gridKey] || [];
    for (let i = 0; i < rows.length; i++) {
      const value = rows[i][col.fieldKey];
      if (isEmptyValue(value)) {
        continue;
      }
      const params = this.colParams(grid, col, rows[i]);
      const opts = this.gridColOptions()[this.colCacheKey(grid, col, params)];
      if (params === null || opts === undefined) {
        return 'Chưa tải được danh sách hàng hóa theo Số QĐ đã chọn. Vui lòng chờ hoặc chọn lại Số QĐ.';
      }
      // Danh sách đủ 500 dòng có thể đã bị cắt; BE kiểm trực tiếp giá trị trong toàn bộ nguồn SQL.
      if (opts.length < 500 && !opts.some((o) => String(o.value) === String(value))) {
        return `Tên hàng trong bảng ${grid.name || grid.gridKey}, dòng ${i + 1} không thuộc Số QĐ đã chọn. Vui lòng chọn lại tên hàng.`;
      }
    }
    return null;
  }

  /** Lưới đang hiện thiếu/thừa dòng so với MIN_ROWS/MAX_ROWS — cùng luật BE (`validateGridRowCounts`). */
  private gridRowCountError(): string | null {
    for (const grid of this.dynamicGrids()) {
      if (!this.isGridVisible(grid.gridKey)) {
        continue;
      }
      const keys = this.visibleCols(grid).map((c: any) => c.fieldKey);
      const count = (this.gridRows()[grid.gridKey] || []).filter((row) =>
        keys.some((k) => !isEmptyValue(row[k])),
      ).length;
      const name = this.gridTitle(grid);
      if (grid.minRows > 0 && count < grid.minRows) {
        // Biên bản bàn giao hồ sơ: câu đúng MD cho 3 bảng Thành phần tham dự
        if (qualityKind(this.renderedDoc) === 'HANDOVER' && HANDOVER_REP_GRIDS.has(grid.gridKey)) {
          return `Vui lòng nhập ít nhất ${grid.minRows} ${name.charAt(0).toLowerCase()}${name.slice(1)} ở mục "Thành phần".`;
        }
        return `Vui lòng thêm ít nhất ${grid.minRows} dòng cho ${name}.`;
      }
      if (grid.maxRows > 0 && count > grid.maxRows) {
        return `${name} chỉ được có tối đa ${grid.maxRows} dòng.`;
      }
    }
    return null;
  }

  /** Chạy một thao tác ghi; xong thì chuyển sang bản ghi kết quả (tạo mới / nhân bản) và nạp lại form từ BE. */
  /**
   * @param toViewMode lưu xong về chế độ Xem — form khoá, thanh công cụ thành Gửi duyệt · Xem văn bản · Xóa · Chỉnh sửa
   *                   (Bien-ban-ban-giao-kho.md "Lưu … ở lại màn chi tiết, chế độ Xem khóa form")
   * @param afterSaved chạy sau khi thao tác ghi xong (vd Lưu và gửi duyệt mở tiếp luồng Gửi duyệt)
   */
  private runAction(
    request$: Observable<DocHeaderDto>,
    successMessage: string,
    toViewMode = false,
    afterSaved?: (saved: DocHeaderDto) => void,
  ): void {
    const doc = this.selectedDoc;
    if (!doc || this.saving()) {
      return;
    }
    this.saving.set(true);
    let savedResult: DocHeaderDto | null = null;
    request$
      .pipe(
        finalize(() => {
          this.saving.set(false);
          // Sau finalize: `saving` đã tắt thì thao tác kế (vd Gửi duyệt) mới chạy được
          if (savedResult && afterSaved) {
            afterSaved(savedResult);
          }
        }),
      )
      .subscribe({
        next: (saved) => {
          savedResult = saved;
          // Câu rỗng: thao tác tự báo kết quả (vd popup Thông báo của md 08)
          if (successMessage) {
            this.toastService.success(successMessage);
          }
          if (saved?.warning) {
            this.toastService.warn(saved.warning);
          }
          // Cây tiến trình: gắn số + id bản ghi cho node vừa bấm "+" rồi nạp lại chuỗi + nhánh từ BE
          const treeValues = saved?.docNo ? { ...this.getFormValues(), DOC_NO: saved.docNo } : this.getFormValues();
          this.treePanel?.notifySaved(treeValues, saved?.docHeaderId ?? null);
          if (toViewMode && saved?.docHeaderId) {
            this.forceEdit.set(false);
            this.forceView.set(true);
            this.recordId.set(String(saved.docHeaderId));
            this.treeAddNodeId = null;
            this.syncUrl(this.formUrl(saved.docHeaderId, { docCode: doc.code, mode: 'view' }));
          } else if (saved?.docHeaderId && saved.docHeaderId !== this.currentDocHeaderId()) {
            this.forceEdit.set(true);
            this.recordId.set(String(saved.docHeaderId));
            this.treeAddNodeId = null; // đã có bản ghi ⇒ F5 mở bản ghi, không bấm "+" lại
            this.syncUrl(this.recordUrl(saved.docHeaderId));
          }
          if (saved?.docHeaderId) {
            this.saved.emit({ docHeaderId: saved.docHeaderId, viewMode: toViewMode });
          }
          // Nạp lại từ BE: số hiệu tự sinh, trạng thái mới, đúng dữ liệu đã lưu
          this.onSelectDocType(doc, true);
        },
        // Lỗi đã được AppInterceptor hiện toast
        error: () => undefined,
      });
  }

  /** Id chứng từ đang mở: ưu tiên id `/render` trả về (route có thể mở theo số hiệu `?key=`). */
  private currentDocHeaderId(): number | null {
    const rendered = (this.renderedDoc as { docHeaderId?: number } | null)?.docHeaderId;
    const fromRoute = Number(this.recordId());
    return rendered ?? (Number.isFinite(fromRoute) && fromRoute > 0 ? fromRoute : null);
  }

  /**
   * Mọi trường đầu form vào `attrs` (BE tách khoá STORAGE=HEADER sang DOC_HEADER), dòng lưới vào `gridAttrs`.
   * Trường / cột đang ẩn theo VISIBLE_WHEN gửi `''`, lưới đang ẩn gửi `[]`: dữ liệu không còn khớp điều kiện hiện
   * (đổi Loại quyết định / Cấp đơn vị) bị xoá khi lưu. Khoá kỹ thuật luôn ẩn (`FALSE`) vẫn giữ giá trị.
   */
  private buildSaveData(
    values: Record<string, unknown>,
  ): Pick<DocHeaderDto, 'attrs' | 'gridAttrs' | 'numberingTicket'> {
    const attrs = this.headerAttrs(values);
    const gridAttrs: Record<string, Array<Record<string, string>>> = {};
    for (const grid of this.dynamicGrids()) {
      if (!this.isGridVisible(grid.gridKey)) {
        gridAttrs[grid.gridKey] = [];
        continue;
      }
      const visibleKeys = new Set(this.visibleCols(grid).map((c: any) => c.fieldKey));
      // Cột ẩn cố định (VISIBLE_WHEN = 'FALSE', vd tên hàng để kiểm "một tên hàng") vẫn gửi giá trị — như ô đầu form
      const hiddenKeys = (grid.cols || [])
        .filter((c: any) => !(visibleKeys.has(c.fieldKey) || isAlwaysHidden(c.visibleWhen)))
        .map((c: any) => c.fieldKey);
      gridAttrs[grid.gridKey] = (this.gridRows()[grid.gridKey] || [])
        .map((row) => {
          const out = Object.fromEntries(Object.entries(row).map(([k, v]) => [k, this.toAttrValue(v)]));
          for (const k of hiddenKeys) {
            out[k] = '';
          }
          return out;
        })
        .filter((row) => Object.values(row).some((v) => v !== ''));
    }
    return {
      attrs,
      gridAttrs,
    };
  }

  /** DOC_ATTR / DOC_GRID_ATTR lưu chuỗi: ngày `yyyy-MM-dd`, nhiều giá trị nối bằng dấu phẩy. */
  private toAttrValue(value: unknown): string {
    if (value === null || value === undefined) {
      return '';
    }
    if (value instanceof Date) {
      return toApiDate(value) ?? '';
    }
    if (Array.isArray(value)) {
      return value
        .map((v) => this.toAttrValue(v))
        .filter(Boolean)
        .join(',');
    }
    if (typeof value === 'string') {
      return value;
    }
    if (typeof value === 'number' || typeof value === 'boolean' || typeof value === 'bigint') {
      return String(value);
    }
    return JSON.stringify(value) ?? '';
  }

  /** Cột header mà `PUT /update` ghi đè toàn bộ — gửi lại giá trị hiện có để không bị xoá trống. */
  private editableHeader(current: DocHeaderDto): DocHeaderDto {
    const {
      docNo,
      planYear,
      orgUnitId,
      signSubmitMode,
      dispatchNo,
      method,
      contractNo,
      contractSignDate,
      startDate,
      endDate,
      deadlineDate,
      storageDuration,
      abstractText,
      note,
      conclusion,
    } = current;
    return {
      docNo,
      planYear,
      orgUnitId,
      signSubmitMode,
      dispatchNo,
      method,
      contractNo,
      contractSignDate,
      startDate,
      endDate,
      deadlineDate,
      storageDuration,
      abstractText,
      note,
      conclusion,
    };
  }

  /** URL sửa của bản ghi vừa tạo — cùng khuôn route màn danh sách mở bản ghi. */
  private recordUrl(id: number): string {
    return this.formUrl(id, { docCode: this.selectedDoc?.code, mode: 'edit' });
  }

  /** URL lập mới (route `create`) — giữ lượt chạy quy trình nếu đang lập trong cây quy trình. */
  private createUrl(docCode: string): string {
    const processInstanceId = this.routeProcessInstanceId();
    return this.formUrl('create', {
      docCode,
      ...(processInstanceId ? { processInstanceId } : {}),
      ...(this.treeAddNodeId ? { treeNode: this.treeAddNodeId } : {}),
    });
  }

  private formUrl(segment: string | number, queryParams: Record<string, string | undefined>): string {
    // Mở từ màn QLCL ⇒ ở lại route QLCL (cùng đường dẫn màn danh sách), giữ returnUrl/entrySource để F5 không mất
    const entrySource = this.route.snapshot.queryParamMap.get('entrySource')?.trim().toUpperCase();
    const ret = this.returnUrl();
    if (entrySource === 'QUALITY' && ret) {
      const goodsGroup = this.currentGoodsGroup();
      return this.router
        .createUrlTree([ret.split(/[?#]/)[0], segment], {
          queryParams: {
            ...queryParams,
            direction: this.currentDirection(),
            entrySource: 'QUALITY',
            returnUrl: ret,
            // Giữ nhóm hàng để F5 bản ghi vừa lưu vẫn khóa Loại kiểm tra / Quý / Ngày kiểm tra theo màn QLCL
            ...(goodsGroup ? { goodsGroup } : {}),
          },
        })
        .toString();
    }
    const menuCode = this.activeMenuCode();
    const base = menuCode ? ['/document-dynamic/menu', menuCode] : ['/document-dynamic', this.currentDirection()];
    const goods = this.ctx.selectedGoods();
    const method = this.ctx.selectedMethod();
    // Gốc cây tiến trình theo URL: F5 khi đang lập / xem chứng từ của nhánh vẫn dựng lại đúng cây
    const treeRoot = queryParams['cloneFrom'] ? null : this.treeDecisionId();
    return this.router
      .createUrlTree([...base, segment], {
        queryParams: {
          ...queryParams,
          ...(menuCode && goods ? { goods } : {}),
          ...(menuCode && method ? { method } : {}),
          ...(treeRoot ? { treeRoot: String(treeRoot) } : {}),
        },
      })
      .toString();
  }

  /**
   * Host đổi ngữ cảnh (Loại hàng / Hình thức) SAU khi form đã dựng ⇒ nạp lại các ô có DEPENDS_ON đúng khoá ngữ cảnh đó
   * (vd Loại văn bản ← METHOD) và xoá giá trị con, như khi một ô cha của form đổi.
   */
  private refreshContextDependents(keys: readonly string[]): void {
    const doc = this.selectedDoc;
    if (!(this.embedded && doc && this.dynamicFormConfig().length)) {
      return;
    }
    const values = this.currentValues();
    for (const key of keys) {
      this.reloadDependents(doc, key, values, true);
    }
  }

  /** Bản ghi đã lưu đang mở từ lá menu động: đổi Loại hàng / Hình thức ⇒ về màn danh sách (màn chính) của tổ hợp mới. */
  private leavesOnContextChange(): boolean {
    return !this.embedded && !!this.recordId() && !!this.activeMenuCode();
  }

  onContextGoodsChange(goods: string | null): void {
    if (this.leavesOnContextChange()) {
      // Hình thức bỏ trống: danh sách tự chọn hình thức mặc định của Loại hàng mới
      this.leaveForContext({ goods, method: null });
      return;
    }
    this.ctx.selectGoods(goods);
  }

  /** Ngữ cảnh gửi `/render`: Hình thức + chiều theo mục menu (`null` khi ngữ cảnh chưa nạp, không đoán chiều mặc định). */
  private labelContext(): { method: string | null; direction: string | null } {
    return { method: this.ctx.selectedMethod(), direction: this.ctx.direction() };
  }

  onContextMethodChange(method: string | null): void {
    if (this.leavesOnContextChange()) {
      this.leaveForContext({ goods: this.ctx.selectedGoods(), method });
      return;
    }
    this.ctx.selectMethod(method);
  }

  /**
   * Form Thêm mới có luật `LABEL` (nhãn ô theo Hình thức — BE áp lúc `/render`): đổi Hình thức ⇒ nạp lại form, giữ dữ liệu
   * đã nhập (cùng cách nạp lại khi cấu hình đổi). Bản ghi đã lưu: BE lấy hình thức của bản ghi, không nạp lại.
   */
  private reloadLabelsForMethod(): void {
    const current = this.selectedDoc;
    const hasLabelRule = ((this.renderedDoc as { rules?: { ruleKind?: string | null }[] } | null)?.rules ?? []).some(
      (r) => String(r.ruleKind ?? '').trim().toUpperCase() === 'LABEL',
    );
    if (!current || this.recordId() || this.loadingForm || !hasLabelRule) {
      return;
    }
    if (this.renderedLabelKey === labelContextKey(this.labelContext())) {
      return;
    }
    this.pendingFormValues = this.getFormValues();
    this.pendingGridRows = this.gridRows();
    this.onSelectDocType(current, true);
  }

  /** Về danh sách của lá menu với lựa chọn mới; đang sửa dở thì hỏi trước (như nút Hủy). */
  private leaveForContext(preset: { goods: string | null; method: string | null }): void {
    const menuCode = this.activeMenuCode();
    if (!menuCode) {
      return;
    }
    const go = (): void => {
      void this.router.navigate(['/document-dynamic/menu', menuCode], {
        queryParams: {
          ...(preset.goods ? { goods: preset.goods } : {}),
          ...(preset.method ? { method: preset.method } : {}),
        },
      });
    };
    if (!this.hasUnsavedChanges()) {
      go();
      return;
    }
    this.dialogService
      .openDialog(DialogConfirmComponent, {
        title: 'Đổi Loại hàng / Hình thức',
        description: 'Dữ liệu đã nhập chưa được lưu và sẽ mất khi quay về danh sách. Bạn có chắc chắn muốn đổi?',
        iconType: DIALOG_ICON_ENUM.WARNING,
        btnCancelLabel: 'Ở lại',
        btnConfirmLabel: 'Quay về danh sách',
        submitHandler: (dialogRef: DynamicDialogRef) => {
          dialogRef.close(true);
          go();
        },
        closeHandler: (dialogRef: DynamicDialogRef) => dialogRef.close(false),
      })
      .subscribe();
  }

  /** Đã có thay đổi chưa lưu: ô đầu form do người dùng sửa (control dirty — nạp / tự điền không tính) hoặc lưới đã bị sửa. */
  hasUnsavedChanges(): boolean {
    return this.gridTouched || this.getForms().some((form) => form.dirty);
  }

  /** Mã menu đang áp dụng: input của host (nhúng) hoặc param route. */
  private activeMenuCode(): string | null {
    return this.menuCodeInput || this.route.snapshot.paramMap.get('menuCode');
  }

  /** Đồng bộ URL với trạng thái form; nhúng thì URL thuộc về trang host nên bỏ qua. */
  private syncUrl(url: string): void {
    if (!this.embedded) {
      this.location.replaceState(url);
    }
  }

  goBack(): void {
    const ret = this.returnUrl();
    if (ret) {
      this.router.navigateByUrl(ret);
      return;
    }
    // Vào từ lá menu động ⇒ về danh sách của CHÍNH lá đó, giữ lựa chọn Loại hàng × Hình thức.
    const menuCode = this.activeMenuCode();
    if (menuCode) {
      this.router.navigate(['/document-dynamic/menu', menuCode], {
        queryParams: { goods: this.ctx.selectedGoods(), method: this.ctx.selectedMethod() },
      });
      return;
    }
    this.router.navigate(['/document-dynamic', this.currentDirection()]);
  }

  /**
   * Tên hiển thị của khối: backend (resolveSectionName) đã trả tên thật hoặc sectionCode thô khi
   * thiếu cấu hình — KHÔNG đoán lại theo từ khóa ở đây (số thứ tự S0N chỉ là vị trí tùy chứng từ,
   * không phải mã nghiệp vụ cố định, đoán sai sẽ che mất lỗi cấu hình thay vì lộ ra).
   */
  private formatSectionTitle(title?: string | null, sectionCode?: string | null): string {
    if (isUntitledSection(sectionCode)) {
      return '';
    }
    if (!title || title === 'default') {
      // md 08: khung đầu không tiêu đề
      return this.vtUi() ? '' : sectionTitleFor((this.renderedDoc ?? this.selectedDoc)?.code, 'Thông tin chung');
    }
    return this.vtUi() && title === 'Thông tin chung' ? '' : sectionTitleFor((this.renderedDoc ?? this.selectedDoc)?.code, title);
  }
}
