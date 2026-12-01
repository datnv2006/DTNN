import { CommonModule } from '@angular/common';
import { Component, inject, OnInit, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { CmmButtonComponent, CmmInputText, CmmSelectComponent, CmmTextDirective, CmmTreeSelectComponent } from '@cdtnn-core/ui';
import { TranslatePipe } from '@ngx-translate/core';
import { DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';
import { buildOrgUnitTree, expandOrgUnitPath, findOrgUnitNode, type OrgUnitNode } from '../constants/org-unit-tree.util';
import { notBlank, utf8MaxBytes } from '../constants/user-form.validators';
import type { KeycloakUser, KeycloakUserRequest, PositionOption, UserDialogMode, UserFormDialogData } from '../dto/users-management.dto';
import { UsersManagementService } from '../services/users-management.service';

/** Theo byte UTF-8 — khớp `SYNC_USER.FULL_NAME VARCHAR2(255)` / `USERNAME VARCHAR2(100)` (DB đếm byte). */
export const USER_FULL_NAME_MAX_BYTES = 255;
export const USER_USERNAME_MAX_BYTES = 100;

@Component({
  selector: 'dtnn-users-form-dialog',
  standalone: true,
  imports: [CommonModule, ReactiveFormsModule, TranslatePipe, CmmButtonComponent, CmmInputText, CmmSelectComponent, CmmTextDirective, CmmTreeSelectComponent],
  templateUrl: './users-form-dialog.component.html',
  styleUrl: './users-form-dialog.component.scss',
})
export class UsersFormDialogComponent implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly service = inject(UsersManagementService);
  private readonly dialogConfig = inject(DynamicDialogConfig);
  private readonly dialogRef = inject(DynamicDialogRef);

  readonly data = this.dialogConfig.data as UserFormDialogData;
  readonly mode: UserDialogMode = this.data.mode;
  readonly isView = this.mode === 'view';
  readonly isEdit = this.mode === 'edit';
  readonly titleKey = `usersManagement.form.${this.mode}Title`;
  readonly fullNameMaxBytes = USER_FULL_NAME_MAX_BYTES;
  readonly usernameMaxBytes = USER_USERNAME_MAX_BYTES;
  positions: PositionOption[] = [];
  /** Chức vụ của đơn vị đang chọn + chức vụ dùng chung (`orgUnitId` null) — nguồn của ô Chức vụ. */
  positionOptions: PositionOption[] = [];
  /** Cây "Đơn vị" và nút đang chọn — cmm-treeselect giữ cả nút, form chỉ giữ `orgUnitId`. */
  readonly orgUnitNodes = signal<OrgUnitNode[]>([]);
  readonly orgUnitNode = signal<OrgUnitNode | null>(null);
  loading = false;
  loadingOptions = true;
  private positionsLoaded = false;
  private orgUnitsLoaded = false;
  /** Tên chức vụ/đơn vị backend trả kèm user — chế độ Xem vẫn hiện được cả khi mục đó đã hết hiệu lực. */
  private viewNames: Pick<KeycloakUser, 'positionName' | 'orgUnitName'> = { positionName: '', orgUnitName: '' };

  readonly form = this.fb.group({
    username: [{ value: '', disabled: this.isEdit || this.isView }, [Validators.required, notBlank, utf8MaxBytes(USER_USERNAME_MAX_BYTES)]],
    password: [{ value: '', disabled: this.mode !== 'add' }, this.mode === 'add' ? Validators.required : []],
    fullName: [{ value: '', disabled: this.isView }, [Validators.required, notBlank, utf8MaxBytes(USER_FULL_NAME_MAX_BYTES)]],
    email: [{ value: '', disabled: this.isView }, [Validators.required, Validators.email]],
    positionId: [{ value: null as number | null, disabled: true }, Validators.required],
    orgUnitId: [{ value: null as number | null, disabled: this.isView }, Validators.required],
  });

  ngOnInit(): void {
    this.loadOptions();
    if (this.data.editData) {
      this.patchUser(this.data.editData);
      this.service.getById(this.data.editData.id).subscribe({
        // Chi tiết về muộn mà người dùng đã bắt đầu sửa thì không ghi đè lên chỗ họ vừa nhập/chọn.
        next: (user) => {
          if (!this.form.dirty) {
            this.patchUser(user);
          }
        },
      });
    }
  }

  handleSave(): void {
    if (this.isView || this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }

    const raw = this.form.getRawValue();
    const payload: KeycloakUserRequest = {
      ...(this.data.editData ? { id: this.data.editData.id } : {}),
      username: raw.username ?? '',
      fullName: (raw.fullName ?? '').trim(),
      email: raw.email ?? '',
      positionId: raw.positionId ?? 0,
      orgUnitId: raw.orgUnitId ?? 0,
      ...(this.mode === 'add' ? { password: raw.password ?? '' } : {}),
    };

    this.loading = true;
    const request = this.isEdit ? this.service.update(payload) : this.service.create(payload);
    request.subscribe({
      next: () => {
        this.loading = false;
        this.dialogRef.close({ savedMode: this.mode });
      },
      error: () => {
        this.loading = false;
      },
    });
  }

  handleCancel(): void {
    this.dialogRef.close(null);
  }

  handleOrgUnitSelect(node: OrgUnitNode | null | undefined): void {
    const id = node?.data?.orgUnitId ?? null;
    this.form.patchValue({ orgUnitId: id });
    this.form.controls.orgUnitId.markAsTouched();
    this.form.markAsDirty();
    this.orgUnitNode.set(id == null ? null : (node ?? null));
    this.syncPositionOptions();
  }

  handleOrgUnitClear(): void {
    this.handleOrgUnitSelect(null);
  }

  positionName(): string {
    const positionId = this.form.controls.positionId.value;
    return this.positions.find((position) => position.positionId === positionId)?.name || this.viewNames.positionName || '—';
  }

  orgUnitName(): string {
    return this.orgUnitNode()?.label || this.viewNames.orgUnitName || '—';
  }

  private patchUser(user: Partial<KeycloakUser>): void {
    this.form.patchValue({
      username: user.username ?? '',
      fullName: user.fullName ?? '',
      email: user.email ?? '',
      positionId: user.positionId ?? null,
    });
    this.viewNames = { positionName: user.positionName ?? '', orgUnitName: user.orgUnitName ?? '' };
    this.syncOrgUnit(user.orgUnitId ?? null);
    this.syncPositionOptions();
  }

  /** Hiện lại đơn vị đã lưu trên cây — cây có thể về sau dữ liệu user nên gọi ở cả hai chỗ. */
  private syncOrgUnit(orgUnitId: number | null): void {
    this.form.patchValue({ orgUnitId }, { emitEvent: false });
    const nodes = this.orgUnitNodes();
    expandOrgUnitPath(nodes, orgUnitId);
    const node = findOrgUnitNode(nodes, orgUnitId);
    this.orgUnitNode.set(node);
    // Đơn vị đã hết hiệu lực không có trên cây: ô trống mà form vẫn hợp lệ thì Lưu sẽ bị backend chặn
    // không rõ lý do — xoá hẳn để hiện lỗi "chọn đơn vị". Chế độ Xem giữ nguyên, tên lấy từ viewNames.
    if (!this.isView && this.orgUnitsLoaded && orgUnitId != null && !node) {
      this.form.patchValue({ orgUnitId: null }, { emitEvent: false });
      this.form.controls.orgUnitId.markAsTouched();
    }
  }

  /**
   * Ô Chức vụ đi theo Đơn vị: chỉ mở khi đã chọn đơn vị, chỉ liệt kê chức vụ của đơn vị đó cùng chức vụ
   * dùng chung (`orgUnitId` null). Chức vụ đang chọn không còn trong danh sách (đổi đơn vị, hoặc chức vụ đã
   * hết hiệu lực) thì xoá chọn để hiện lỗi bắt buộc — để nguyên thì Lưu bị backend chặn mà ô vẫn trông hợp lệ.
   */
  private syncPositionOptions(): void {
    const orgUnitId = this.form.controls.orgUnitId.value;
    this.positionOptions =
      orgUnitId == null ? [] : this.positions.filter((p) => p.orgUnitId == null || p.orgUnitId === orgUnitId);
    if (this.isView) {
      return;
    }
    const control = this.form.controls.positionId;
    if (orgUnitId == null) {
      control.disable({ emitEvent: false });
    } else {
      control.enable({ emitEvent: false });
    }
    const positionId = control.value;
    if (this.positionsLoaded && positionId != null && !this.positionOptions.some((p) => p.positionId === positionId)) {
      control.patchValue(null, { emitEvent: false });
      if (orgUnitId != null) {
        control.markAsTouched();
      }
    }
  }

  /** Hai danh sách nạp độc lập — một bên lỗi thì bên kia vẫn dùng được. */
  private loadOptions(): void {
    let pending = 2;
    const done = (): void => {
      pending -= 1;
      this.loadingOptions = pending > 0;
    };
    this.service.getPositions().subscribe({
      next: (rows) => {
        this.positions = rows ?? [];
        this.positionsLoaded = true;
        this.syncPositionOptions();
        done();
      },
      error: done,
    });
    this.service.getOrgUnits().subscribe({
      next: (rows) => {
        this.orgUnitNodes.set(buildOrgUnitTree(rows));
        this.orgUnitsLoaded = true;
        this.syncOrgUnit(this.form.controls.orgUnitId.value);
        this.syncPositionOptions();
        done();
      },
      error: done,
    });
  }
}
