import { ChangeDetectionStrategy, Component, computed, input, output, signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { FormControl, ReactiveFormsModule } from '@angular/forms';
import { CmmSearchInputComponent, CmmTreeComponent } from '@cdtnn-core/ui';
import { TranslatePipe } from '@ngx-translate/core';
import type { TreeNode } from 'primeng/api';
import type { TreeNodeCollapseEvent, TreeNodeExpandEvent, TreeNodeSelectEvent } from 'primeng/tree';
import { stripVietnameseAccents } from '@utils/vietnamese-filter.util';
import type { PreservationCriteriaTreeNode, PreservationCriteriaTreePick } from '../../dto/preservation-criteria.dto';

/**
 * Cây Loại hàng → Tên hàng bên trái danh sách (chi_tieu_so_bq.md, prototype `chi-tieu-so-bq-tree.js`).
 * 2 cấp, không có nút "Tất cả loại hàng". Dựng bằng `cmm-tree` của core: bấm nhãn ⇒ phát `pick`; bấm mũi tên ⇒ chỉ mở/thu nhánh.
 * Ô tìm gần đúng (bỏ dấu): có từ khóa ⇒ chỉ hiện Loại hàng / Tên hàng khớp và tự mở nhánh có kết quả.
 */
@Component({
    selector: 'dtnn-preservation-criteria-tree',
    standalone: true,
    imports: [ReactiveFormsModule, TranslatePipe, CmmSearchInputComponent, CmmTreeComponent],
    templateUrl: './preservation-criteria-tree.component.html',
    styleUrl: './preservation-criteria-tree.component.scss',
    changeDetection: ChangeDetectionStrategy.OnPush,
})
export class PreservationCriteriaTreeComponent {
    readonly nodes = input.required<PreservationCriteriaTreeNode[]>();
    readonly selected = input<PreservationCriteriaTreePick>({ loaiHang: null, tenHang: null });
    readonly pick = output<PreservationCriteriaTreePick>();

    readonly searchCtrl = new FormControl('', { nonNullable: true });
    private readonly keyword = toSignal(this.searchCtrl.valueChanges, { initialValue: '' });
    private readonly open = signal<ReadonlySet<string>>(new Set());

    readonly searching = computed(() => this.normalize(this.keyword()).length > 0);

    /** Danh sách hiển thị sau khi lọc theo từ khóa; `expanded` = nhánh đang mở. */
    readonly view = computed(() => {
        const q = this.normalize(this.keyword());
        return this.nodes().flatMap((node) => {
            const loaiHit = !q || this.normalize(node.name).includes(q);
            // Loại khớp ⇒ hiện đủ Tên hàng con; chỉ có con khớp ⇒ hiện các con khớp; không khớp gì ⇒ ẩn loại.
            const goods = !q || loaiHit ? node.goods : node.goods.filter((g) => this.normalize(g).includes(q));
            if (q && !loaiHit && goods.length === 0) {
                return [];
            }
            return [{ name: node.name, goods, expanded: q ? goods.length > 0 : this.open().has(node.name) }];
        });
    });

    /** Cây cho `cmm-tree`: mỗi node mang `data` = lựa chọn sẽ phát ra khi bấm. Dựng lại mỗi khi lọc / mở nhánh / đổi lựa chọn. */
    readonly treeNodes = computed<TreeNode<PreservationCriteriaTreePick>[]>(() =>
        this.view().map((node) => ({
            key: `L|${node.name}`,
            label: node.name,
            data: { loaiHang: node.name, tenHang: null },
            expanded: node.expanded,
            leaf: node.goods.length === 0,
            children: node.goods.map((goods) => ({
                key: `T|${node.name}|${goods}`,
                label: goods,
                leaf: true,
                data: { loaiHang: node.name, tenHang: goods },
            })),
        })),
    );

    /** Node đang chọn — PHẢI lấy từ `treeNodes()` hiện tại (cùng tham chiếu) thì cây mới tô dấu chọn. */
    readonly selection = computed<TreeNode<PreservationCriteriaTreePick> | null>(() => {
        const s = this.selected();
        for (const node of this.treeNodes()) {
            if (node.data?.loaiHang !== s.loaiHang) {
                continue;
            }
            if (!s.tenHang) {
                return node;
            }
            return node.children?.find((child) => child.data?.tenHang === s.tenHang) ?? null;
        }
        return null;
    });

    onNodeSelect(event: TreeNodeSelectEvent): void {
        const pick = event.node.data as PreservationCriteriaTreePick | undefined;
        if (pick) {
            this.pick.emit({ loaiHang: pick.loaiHang, tenHang: pick.tenHang });
        }
    }

    /** Mở / thu nhánh Loại hàng (cấp 1). Đang tìm kiếm thì nhánh tự mở theo kết quả, không ghi nhớ. */
    onNodeToggle(event: TreeNodeExpandEvent | TreeNodeCollapseEvent): void {
        const name = (event.node.data as PreservationCriteriaTreePick | undefined)?.loaiHang;
        if (name && !event.node.data?.tenHang && !this.searching()) {
            this.setOpen(name, event.node.expanded === true);
        }
    }

    /** Ctrl/Cmd + bấm vào nút đang chọn làm cây tự bỏ chọn; dựng lại node để dấu chọn quay về đúng lựa chọn hiện tại. */
    retainSelection(): void {
        this.open.update((current) => new Set(current));
    }

    private setOpen(name: string, expanded: boolean): void {
        this.open.update((current) => {
            const next = new Set(current);
            if (expanded) {
                next.add(name);
            } else {
                next.delete(name);
            }
            return next;
        });
    }

    private normalize(value: string | null | undefined): string {
        return stripVietnameseAccents(value ?? '');
    }
}
