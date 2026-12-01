import { Injectable, computed, signal } from '@angular/core';
import { QualityListStore } from '../../shared/store/quality-list.store';
import type {
  DocRegisterOptions,
  DocRegisterRecord,
  DocRegisterTree,
  DocRegisterTreeSelection,
} from '../dto/doc-register.dto';
import { DOC_REGISTER_TREE_ALL } from '../utils/doc-register.util';

/**
 * State màn Quản lý chứng thư.
 *
 * Thêm so với lớp nền (danh sách + phân trang + sắp xếp): cây Loại hàng / Tên hàng kèm nút đang chọn, và trọn bộ nguồn
 * combobox nạp một lần dùng chung cho lọc nâng cao lẫn popup Thêm/Sửa.
 */
@Injectable()
export class DocRegisterStore extends QualityListStore<DocRegisterRecord> {
  private readonly tree = signal<DocRegisterTree | null>(null);
  private readonly treeLoading = signal(false);
  private readonly treeSelection = signal<DocRegisterTreeSelection>(DOC_REGISTER_TREE_ALL);
  private readonly options = signal<DocRegisterOptions | null>(null);

  getTree = computed(() => this.tree());
  getTreeLoading = computed(() => this.treeLoading());
  getTreeSelection = computed(() => this.treeSelection());
  getOptions = computed(() => this.options());

  setTree(tree: DocRegisterTree | null): void {
    this.tree.set(tree);
  }

  setTreeLoading(loading: boolean): void {
    this.treeLoading.set(loading);
  }

  setTreeSelection(selection: DocRegisterTreeSelection): void {
    this.treeSelection.set(selection);
  }

  setOptions(options: DocRegisterOptions | null): void {
    this.options.set(options);
  }

  override reset(): void {
    super.reset();
    this.tree.set(null);
    this.treeLoading.set(false);
    this.treeSelection.set(DOC_REGISTER_TREE_ALL);
    this.options.set(null);
  }
}
