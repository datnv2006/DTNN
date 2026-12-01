import {
  ChangeDetectionStrategy,
  ChangeDetectorRef,
  Component,
  DestroyRef,
  EventEmitter,
  inject,
  Input,
  OnChanges,
  Output,
  SimpleChanges,
} from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormBuilder, FormsModule, ReactiveFormsModule, Validators } from '@angular/forms';
import {
  CmmButtonComponent,
  CmmCheckboxComponent,
  CmmHeadingDirective,
  CmmInputText,
  CmmSelectComponent,
  CmmTextareaDirective,
  CmmTextDirective,
  CDTNNTableModule,
  type ColumnDefinition,
  ValidationDirective,
} from '@cdtnn-core/ui';

import {
  GOODS_CATEGORY_OPTIONS,
  INSURANCE_GROUP_OPTIONS,
  MANAGING_LEVEL_OPTIONS,
  SCOPE_OPTIONS,
  STATUS_OPTIONS,
  UOM_OPTIONS,
  GOODS_STATUS,
  maxLength
} from '../../constants/goods.const';
import {
  Goods,
  GoodsAttribute,
  GoodsAttrAssignPayload,
  GoodsAttributeAssign,
  GoodsAttributeValue,
  GoodsFormMode,
  GoodsSubmitPayload,
  GoodsCategoryTreeNode,
  GoodsAttachmentItem,
  GoodsChildDto,
  GoodsTreeNode,
} from '../../dto/goods.dto';
import { ApDomainService } from '../../../ap-domain/services/ap-domain.service';
import { GoodsService } from '../../services/goods.service';
import { RegulationTypeService } from '../../../regulation-type/services/regulation-type.service';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { distinctUntilChanged } from 'rxjs';
import { saveAs } from 'file-saver';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';

@Component({
  selector: 'cdtnn-goods-form',
  standalone: true,
  imports: [
    CommonModule,
    FormsModule,
    ReactiveFormsModule,

    CDTNNTableModule,
    CmmHeadingDirective,
    CmmInputText,
    CmmTextareaDirective,
    CmmCheckboxComponent,
    CmmSelectComponent,
    CmmButtonComponent,
    CmmTextDirective,
    ValidationDirective,
    TranslatePipe,
  ],
  templateUrl: './goods-form.component.html',
  styleUrl: './goods-form.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class GoodsFormComponent implements OnChanges {
  private readonly fb = inject(FormBuilder);
  private readonly apDomainService = inject(ApDomainService);
  private readonly goodsService = inject(GoodsService);
  private readonly regulationTypeService = inject(RegulationTypeService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly changeDetectorRef = inject(ChangeDetectorRef);
  private readonly translate = inject(TranslateService);

  @Input() mode: GoodsFormMode = 'view';
  @Input() goods: Goods | null = null;
  @Input() parentNode: GoodsCategoryTreeNode | null = null;
  @Input() selectedGoodsNode: GoodsTreeNode | null = null;
  @Input() categories: GoodsCategoryTreeNode[] = [];
  @Input() goodsChildren: GoodsChildDto[] = [];
  @Input() loadingGoodsChildren = false;
  @Input() showInactive = false;
  @Input() saving = false;

  @Output() readonly saveRequested = new EventEmitter<GoodsSubmitPayload>();
  @Output() readonly cancelRequested = new EventEmitter<boolean>();
  @Output() readonly editRequested = new EventEmitter<void>();
  @Output() readonly deleteRequested = new EventEmitter<void>();
  @Output() readonly goodsChildSelected = new EventEmitter<GoodsChildDto>();

  readonly goodsCategoryOptions = GOODS_CATEGORY_OPTIONS;
  uomOptions = UOM_OPTIONS.map((option) => ({
    ...option,
    label: this.translate.instant(`goods.options.uom.${option.value || 'none'}`),
  }));
  riceTypeOptions: Array<{ value: string; label: string }> = [];
  brokenRateOptions: Array<{ value: string; label: string }> = [];
  preservationMethodOptions: Array<{ value: string; label: string }> = [];
  readonly managingLevelOptions = MANAGING_LEVEL_OPTIONS;
  readonly insuranceGroupOptions = INSURANCE_GROUP_OPTIONS;
  readonly scopeOptions = SCOPE_OPTIONS;
  statusOptions = STATUS_OPTIONS.map((option) => ({
    ...option,
    label: this.translate.instant(`goods.options.status.${option.value}`),
  }));
  regulationTypeOptions: Array<{ value: number; label: string }> = [];

  get isRiceCategory(): boolean {
    const categoryId = this.form.controls.goodsCategoryId.value;
    const category = this.categories.find(item => item.id === categoryId)
      ?? (this.parentNode?.id === categoryId ? this.parentNode : null);
    return category?.code === 'LT';
  }

  get canChangeGoodsCategory(): boolean {
    return this.mode === 'create' && !this.selectedGoodsNode;
  }

  get categoryOptions(): Array<{ value: number; label: string }> {
    return this.categories.map(category => ({ value: category.id, label: `${category.code} - ${category.name}` }));
  }

  get statusLabel(): string {
    const status = this.form.controls.status.value;
    return this.statusOptions.find(option => option.value === status)?.label ?? '';
  }

  get visibleGoodsChildren(): GoodsChildDto[] {
    return this.showInactive
      ? this.goodsChildren
      : this.goodsChildren.filter(child => child.status !== GOODS_STATUS.inactive);
  }

  attributesList: GoodsAttributeAssign[] = [];
  attachmentsList: GoodsAttachmentItem[] = [];
  readonly attributeColumns: ColumnDefinition[][] = [[
    { index: 1, field: 'action', header: 'goods.table.action', thClassName: 'goods-attributes-table__action' },
    { index: 2, field: 'index', header: 'goods.table.index', thClassName: 'goods-attributes-table__stt' },
    { index: 3, field: 'attribute', header: 'goods.table.attribute', thClassName: 'goods-attributes-table__field-label' },
    { index: 4, field: 'value', header: 'goods.table.value', thClassName: 'goods-attributes-table__field-label' },
  ]];
  readonly attachmentColumns: ColumnDefinition[][] = [[
    { index: 1, field: 'action', header: 'goods.table.action', thClassName: 'goods-attachments-table__action' },
    { index: 2, field: 'index', header: 'goods.table.index', thClassName: 'goods-attachments-table__stt' },
    { index: 3, field: 'content', header: 'goods.table.content' },
    { index: 4, field: 'fileName', header: 'goods.table.fileName' },
  ]];
  readonly goodsChildrenColumns: ColumnDefinition[][] = [[
    { index: 1, field: 'index', header: 'goods.children.index' },
    { index: 2, field: 'code', header: 'goods.children.code' },
    { index: 3, field: 'name', header: 'goods.children.name' },
    { index: 4, field: 'uom', header: 'goods.children.uom' },
    { index: 5, field: 'storageDuration', header: 'goods.children.storageDuration' },
    { index: 6, field: 'preservationMethod', header: 'goods.children.preservationMethod' },
    { index: 7, field: 'manageSerial', header: 'goods.children.manageSerial' },
    { index: 8, field: 'status', header: 'goods.children.status' },
  ]];
  availableAttributes: GoodsAttribute[] = [];
  availableAttributeValues: GoodsAttributeValue[] = [];
  private catalogOptionsLoaded = false;
  private initialSnapshot = '';
  readonly maxLength = maxLength;
  private attributeRequestId = 0;
  private attributeValuesRequestId = 0;
  private regulationTypeRequestId = 0;

  readonly form = this.fb.group({
    code: ['', [Validators.required, Validators.maxLength(this.maxLength.code)]],
    name: ['', [Validators.required, Validators.maxLength(this.maxLength.name)]],
    description: ['', Validators.maxLength(this.maxLength.description)],
    goodsCategoryId: [null as number | null, Validators.required],
    manageSerial: [false],
    symbol: [''],
    uom: [''],
    riceType: [''],
    brokenRate: [''],
    preservationMethod: [''],
    storageDuration: [null as number | null, Validators.min(0)],
    managingLevel: [''],
    regulationTypeId: [null as number | null],
    insuranceGroup: [''],
    scope: ['BO_NGANH' as string | null],
    status: [1 as number | null, Validators.required],
  });

  constructor() {
    this.form.controls.goodsCategoryId.valueChanges
      .pipe(distinctUntilChanged(), takeUntilDestroyed(this.destroyRef))
      .subscribe(categoryId => this.handleGoodsCategoryChange(categoryId));
  }

  get parentName(): string {
    if (this.mode === 'create') {
      return this.parentNode?.name ?? '—';
    }
    return this.parentNode?.name ?? '—';
  }

  get parentCode(): string {
    if (this.mode === 'create') {
      return this.parentNode?.code ?? '—';
    }
    return this.parentNode?.code ?? '—';
  }

  get title(): string {
    return this.translate.instant(this.mode === 'create' ? 'goods.form.createTitle' : 'goods.form.viewTitle');
  }

  get isView(): boolean {
    return this.mode === 'view';
  }

  ngOnChanges(changes: SimpleChanges): void {
    this.loadCatalogOptions();
    if (changes['mode'] || changes['goods'] || changes['parentNode'] || changes['selectedGoodsNode'] || changes['categories']) {
      this.patchFormValues();
      const categoryId = this.goods?.goodsCategoryId ?? this.parentNode?.id;
      this.loadRegulationTypeOptions(categoryId ?? null, true);
      this.loadAttributes(
        this.attributeGoodsId,
        this.mode === 'create' && !this.selectedGoodsNode ? categoryId ?? null : null,
      );
    }
  }

  get attributeGoodsId(): number | null {
    return this.goods?.id ?? this.selectedGoodsNode?.id ?? null;
  }

  private loadAttributes(goodsId: number | null, goodsCategoryId: number | null = null): void {
    const requestId = ++this.attributeRequestId;
    const valuesRequestId = ++this.attributeValuesRequestId;
    this.availableAttributes = [];
    this.availableAttributeValues = [];
    const attributesRequest = goodsId !== null
      ? this.goodsService.getAttributesByGoods(goodsId)
      : goodsCategoryId !== null
        ? this.goodsService.getAttributesByGoodsCategory(goodsCategoryId)
        : null;
    if (attributesRequest === null) {
      this.changeDetectorRef.markForCheck();
      return;
    }

    attributesRequest.subscribe({
      next: attributes => {
        if (requestId !== this.attributeRequestId) {
          return;
        }
        this.availableAttributes = attributes ?? [];
        this.changeDetectorRef.markForCheck();
      },
      error: () => {
        if (requestId !== this.attributeRequestId) {
          return;
        }
        this.availableAttributes = [];
        this.changeDetectorRef.markForCheck();
      },
    });

    if (goodsId === null) {
      return;
    }

    this.goodsService.getAttributeValuesByGoods(goodsId).subscribe({
      next: values => {
        if (valuesRequestId !== this.attributeValuesRequestId) {
          return;
        }
        this.availableAttributeValues = values ?? [];
        this.changeDetectorRef.markForCheck();
      },
      error: () => {
        if (valuesRequestId !== this.attributeValuesRequestId) {
          return;
        }
        this.availableAttributeValues = [];
        this.changeDetectorRef.markForCheck();
      },
    });
  }

  getAttributeValueOptions(attributeId: number): GoodsAttributeValue[] {
    return this.availableAttributeValues.filter(value => value.attributeId === attributeId);
  }

  clearFieldError(controlName: 'name'): void {
    this.form.controls[controlName].markAsUntouched();
  }

  private loadCatalogOptions(): void {
    if (this.catalogOptionsLoaded) {
      return;
    }
    this.catalogOptionsLoaded = true;

    this.apDomainService.getByTypeActive('UOM').subscribe({
      next: rows => {
        if (rows.length > 0) {
          this.uomOptions = rows.map(row => ({ value: row.code, label: row.name }));
        }
      },
    });
    this.apDomainService.getByTypeActive('GOODS_STATUS').subscribe({
      next: rows => {
        if (rows.length > 0) {
          this.statusOptions = rows.map(row => ({ value: Number(row.code), label: row.name }));
        }
      },
    });
    this.loadDomainOptions('RICETYPE', options => {
      this.riceTypeOptions = options;
    });
    this.loadDomainOptions('BROKENRATE', options => {
      this.brokenRateOptions = options;
    });
    this.loadDomainOptions('PRESERVATION_METHOD', options => {
      this.preservationMethodOptions = options;
    });
  }

  private loadDomainOptions(
    domainType: string,
    setOptions: (options: Array<{ value: string; label: string }>) => void,
  ): void {
    this.apDomainService.getByTypeActive(domainType).subscribe({
      next: rows => {
        setOptions(rows.map(row => ({ value: row.code, label: row.name })));
        this.changeDetectorRef.markForCheck();
      },
    });
  }

  private loadRegulationTypeOptions(categoryId: number | null, preserveValue = false): void {
    const requestId = ++this.regulationTypeRequestId;
    const currentRegulationTypeId = this.form.controls.regulationTypeId.value;
    this.regulationTypeOptions = [];
    if (!preserveValue) {
      this.form.controls.regulationTypeId.reset(null, { emitEvent: false });
    }

    if (!categoryId) {
      this.changeDetectorRef.markForCheck();
      return;
    }

    this.regulationTypeService.getByGoodsCategoryId(categoryId).subscribe({
      next: (rows) => {
        if (requestId !== this.regulationTypeRequestId) {
          return;
        }
        this.regulationTypeOptions = rows.map((row) => ({
          value: row.id,
          label: row.symbol + " — " + row.docName || row.docCode,
        }));
        if (preserveValue && currentRegulationTypeId !== null) {
          this.form.controls.regulationTypeId.setValue(currentRegulationTypeId, { emitEvent: false });
        }
        this.changeDetectorRef.markForCheck();
      },
      error: () => {
        if (requestId !== this.regulationTypeRequestId) {
          return;
        }
        this.regulationTypeOptions = [];
        this.changeDetectorRef.markForCheck();
      },
    });
  }

  private handleGoodsCategoryChange(categoryId: number | null): void {
    this.loadRegulationTypeOptions(categoryId);
    if (!this.canChangeGoodsCategory) {
      return;
    }

    this.attributesList = [];
    this.availableAttributes = [];
    this.availableAttributeValues = [];
    this.attributeRequestId++;
    this.attributeValuesRequestId++;
    this.form.controls.riceType.reset('', { emitEvent: false });
    this.form.controls.brokenRate.reset('', { emitEvent: false });
    this.form.controls.code.setValue(this.generateGoodsCode(categoryId), { emitEvent: false });
    if (categoryId !== null) {
      this.loadAttributes(null, categoryId);
    }
    this.changeDetectorRef.markForCheck();
  }

  private patchFormValues(): void {
    if (this.mode === 'create') {
      this.patchCreateFormValues();
      return;
    }

    if (this.goods) {
      this.patchExistingGoodsValues();
    }
  }

  private patchCreateFormValues(): void {
    this.form.reset({
      code: this.generateGoodsCode(this.parentNode?.id ?? null),
      name: '',
      description: '',
      symbol: '',
      uom: '',
      goodsCategoryId: this.parentNode?.id ?? null,
      manageSerial: false,
      riceType: '',
      brokenRate: '',
      preservationMethod: '',
      storageDuration: null,
      managingLevel: '',
      regulationTypeId: null,
      insuranceGroup: '',
      scope: 'BO_NGANH',
      status: 1,
    }, { emitEvent: false });
    this.attributesList = [];
    this.attachmentsList = [];
    this.form.enable();
    this.form.get('status')?.disable({ emitEvent: false });
    this.form.controls.code.disable({ emitEvent: false });
    if (this.canChangeGoodsCategory) {
      this.form.controls.goodsCategoryId.enable({ emitEvent: false });
    } else {
      this.form.controls.goodsCategoryId.disable({ emitEvent: false });
    }
    this.initialSnapshot = this.snapshot();
  }

  private patchExistingGoodsValues(): void {
    const goods = this.goods;
    if (!goods) {
      return;
    }

    this.form.patchValue({
      code: goods.code ?? '',
      name: goods.name ?? '',
      description: goods.description ?? '',
      goodsCategoryId: goods.goodsCategoryId ?? null,
      manageSerial: Number(goods.manageSerial) === 1,
      symbol: goods.symbol ?? '',
      uom: goods.uom ?? '',
      riceType: goods.riceType ?? '',
      brokenRate: goods.brokenRate == null ? '' : String(goods.brokenRate),
      preservationMethod: goods.preservationMethod ?? '',
      storageDuration: goods.storageDuration ?? null,
      managingLevel: goods.managingLevel ?? '',
      regulationTypeId: goods.regulationTypeId ?? null,
      insuranceGroup: goods.insuranceGroup ?? '',
      scope: goods.scope ?? null,
      status: goods.status ?? 1,
    }, { emitEvent: false });
    this.attributesList = structuredClone(goods.attributes ?? []);
    this.attachmentsList = structuredClone(goods.attachments ?? []);
    if (this.isView) {
      this.form.disable();
    } else {
      this.form.enable();
      this.form.get('status')?.disable({ emitEvent: false });
      this.form.controls.code.disable({ emitEvent: false });
      this.form.controls.goodsCategoryId.disable({ emitEvent: false });
    }
    this.initialSnapshot = this.snapshot();
  }

  addAttributeRow(): void {
    if (this.isView) {
      return;
    }
    this.attributesList = [...this.attributesList, {
      id: 0,
      goodsId: this.goods?.id ?? 0,
      attributeId: 0,
      attributeName: '',
      attributeCode: '',
      attributeDataType: 'TEXT',
      valueId: null,
      valueLabel: null,
      attrValue: '',
      sortOrder: this.attributesList.length + 1,
    }];
    this.changeDetectorRef.markForCheck();
  }

  removeAttributeRow(index: number): void {
    if (this.isView) {
      return;
    }
    this.attributesList = this.attributesList.filter((_, rowIndex) => rowIndex !== index);
    this.changeDetectorRef.markForCheck();
  }

  updateAttributeName(index: number, value: string): void {
    const selected = this.availableAttributes.find(attribute => attribute.id === Number(value));
    if (this.attributesList[index] && selected) {
      this.attributesList[index].attributeId = selected.id;
      this.attributesList[index].attributeName = selected.name;
      this.attributesList[index].attributeCode = selected.code;
      this.attributesList[index].attributeDataType = selected.dataType;
      this.attributesList[index].valueId = null;
      this.attributesList[index].valueLabel = null;
      this.attributesList[index].attrValue = null;
    }
  }

  updateAttributeValue(index: number, value: string): void {
    if (this.attributesList[index]) {
      const selected = this.getAttributeValueOptions(this.attributesList[index].attributeId)
        .find(option => option.id === Number(value));
      this.attributesList[index].valueId = selected?.id ?? null;
      this.attributesList[index].valueLabel = selected?.label ?? null;
      this.attributesList[index].attrValue = selected?.label ?? value;
    }
  }

  handleFileChange(index: number, event: Event): void {
    const file = (event.target as HTMLInputElement).files?.[0];
    if (file && this.attachmentsList[index]) {
      this.attachmentsList = this.attachmentsList.map((attachment, rowIndex) =>
        rowIndex === index ? { ...attachment, fileName: file.name, file } : attachment,
      );
      this.changeDetectorRef.markForCheck();
    }
  }

  addAttachment(): void {
    if (!this.isView) {
      this.attachmentsList = [...this.attachmentsList, { content: '', fileName: '' }];
      this.changeDetectorRef.markForCheck();
    }
  }

  removeAttachment(index: number): void {
    if (!this.isView) {
      this.attachmentsList = this.attachmentsList.filter((_, rowIndex) => rowIndex !== index);
      this.changeDetectorRef.markForCheck();
    }
  }

  downloadAttachment(attachment: GoodsAttachmentItem): void {
    if (!attachment.documentId) {
      return;
    }

    this.goodsService.downloadAttachment(attachment.documentId).subscribe({
      next: (blob) => saveAs(blob, attachment.fileName || 'tai-lieu-dinh-kem'),
    });
  }

  handleSubmit(): void {
    if (this.isView) {
      return;
    }

    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }

    const raw = this.form.getRawValue();

    const attributesPayload: GoodsAttrAssignPayload[] = this.attributesList.map((attr, idx) => ({
      id: attr.id || null,
      goodsId: attr.goodsId || this.goods?.id || 0,
      attributeId: Number(attr.attributeId) || idx + 1,
      valueId: attr.valueId ? Number(attr.valueId) : null,
      attrValue: attr.attrValue ? String(attr.attrValue).trim() : null,
      sortOrder: attr.sortOrder || idx + 1,
    }));

    const payload: GoodsSubmitPayload = {
      id: this.mode === 'edit' ? this.goods?.id : undefined,
      code: this.mode === 'edit' ? this.goods?.code ?? '' : (raw.code || '').trim(),
      name: (raw.name || '').trim(),
      goodsCategoryId: this.mode === 'edit'
        ? Number(this.goods?.goodsCategoryId)
        : Number(raw.goodsCategoryId),
      manageSerial: raw.manageSerial ? 1 : 0,
      description: raw.description ? String(raw.description).trim() : undefined,
      symbol: raw.symbol ? String(raw.symbol).trim() : undefined,
      uom: raw.uom ?? undefined,
      riceType: raw.riceType || null,
      brokenRate: raw.brokenRate || null,
      preservationMethod: raw.preservationMethod || null,
      storageDuration: raw.storageDuration === null ? null : Number(raw.storageDuration),
      managingLevel: raw.managingLevel ?? undefined,
      regulationTypeId: raw.regulationTypeId ? Number(raw.regulationTypeId) : undefined,
      insuranceGroup: raw.insuranceGroup ?? undefined,
      scope: (raw.scope as any) ?? undefined,
      status: raw.status !== null && raw.status !== undefined ? Number(raw.status) : 1,
      attributes: attributesPayload,
      attachments: this.attachmentsList,
    };

    this.saveRequested.emit(payload);
  }

  private generateGoodsCode(goodsCategoryId?: number | null): string {
    const category = goodsCategoryId === undefined
      ? this.parentNode
      : goodsCategoryId === null
        ? null
        : this.categories.find(item => item.id === goodsCategoryId)
          ?? (this.parentNode?.id === goodsCategoryId ? this.parentNode : null);
    if (!category) {
      return '';
    }

    const parent = this.selectedGoodsNode
      ? this.findGoodsNode(category.goodsList ?? [], this.selectedGoodsNode.id)
      : null;
    const prefix = parent?.code ?? category.code;
    const siblings = parent ? parent.children ?? [] : category.goodsList ?? [];
    let highestSequence = 0;

    for (const sibling of siblings) {
      const suffix = sibling.code.startsWith(`${prefix}.`)
        ? sibling.code.slice(prefix.length + 1)
        : '';
      if (/^\d+$/.test(suffix)) {
        highestSequence = Math.max(highestSequence, Number(suffix));
      }
    }

    const nextSequence = String(highestSequence + 1).padStart(2, '0');
    return `${prefix}.${nextSequence}`;
  }

  private findGoodsNode(nodes: GoodsTreeNode[], id: number): GoodsTreeNode | null {
    for (const node of nodes) {
      if (node.id === id) {
        return node;
      }
      const child = this.findGoodsNode(node.children ?? [], id);
      if (child) {
        return child;
      }
    }
    return null;
  }

  handleCancel(): void {
    this.cancelRequested.emit(this.isDirtyState());
  }

  private snapshot(): string {
    return JSON.stringify({
      form: this.form.getRawValue(),
      attributes: this.attributesList,
      attachments: this.attachmentsList.map(({ file, ...attachment }) => ({
        ...attachment,
        fileName: file?.name ?? attachment.fileName,
      })),
    });
  }

  private isDirtyState(): boolean {
    return this.form.dirty || this.snapshot() !== this.initialSnapshot;
  }

  handleEdit(): void {
    this.editRequested.emit();
  }

  handleDelete(): void {
    this.deleteRequested.emit();
  }
}
