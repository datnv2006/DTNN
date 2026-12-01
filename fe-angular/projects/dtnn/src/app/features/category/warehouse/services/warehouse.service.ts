import { HttpContext, HttpResponse } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { HttpApiService } from '@cdtnn-core/common';
import { apiDtnn } from '@core/api.dtnn.const';
import { AppHttpApiService } from '@core/http-api.service';
import { Observable } from 'rxjs';

import { WAREHOUSE_REQUEST_ID } from '../constants/warehouse.const';

import type {
    Warehouse,
    WarehousePageResponse,
    WarehouseRequest,
    WarehouseSearchParams,
    WarehouseTreeNode,
    WarehouseAttachment,
    WarehouseImportResult,
    WarehouseLevel,
} from '../dto/warehouse.dto';

/**
 * Tầng giao tiếp HTTP của tính năng Danh mục kho.
 *
 * Service chỉ chịu trách nhiệm:
 * - Tạo request đúng URL.
 * - Tạo body đúng định dạng backend.
 * - Khai báo kiểu response.
 *
 * Service không chịu trách nhiệm:
 * - Hiển thị toast.
 * - Quản lý node đang chọn.
 * - Mở form hoặc dialog.
 * - Quyết định chế độ xem/thêm/sửa.
 */
@Injectable({
    providedIn: 'root',
})
export class WarehouseService {
    /**
     * Lớp HTTP dùng chung của project.
     *
     * AppHttpApiService tự bóc trường `data`
     * trong response của backend.
     */
    private readonly http = inject(AppHttpApiService);

    /**
 * Lấy toàn bộ cây danh mục kho.
 *
 * Frontend gọi:
 * GET /category/api/warehouse/tree
 *
 * Backend xử lý:
 * WarehouseController.getTree()
 *
 * @returns Danh sách các node gốc; node con nằm trong children.
 */
    getTree(): Observable<WarehouseTreeNode[]> {
        return this.http.get<WarehouseTreeNode[]>(
            null,
            apiDtnn.warehouse.tree,
            {
                context: new HttpContext().set(
                    HttpApiService.REQUEST_ID,
                    WAREHOUSE_REQUEST_ID.tree,
                ),
            },
        );
    }

    /**
     * Lấy thông tin đầy đủ của node được chọn.
     *
     * Ví dụ id = 15:
     * /category/api/warehouse/{id}
     * chuyển thành:
     * /category/api/warehouse/15
     *
     * @param id ID của node được chọn trên cây.
     */
    getById(id: number): Observable<Warehouse> {
        return this.http.get<Warehouse>(
            null,
            apiDtnn.warehouse.detail,
            {
                context: new HttpContext().set(
                    HttpApiService.REQUEST_ID,
                    WAREHOUSE_REQUEST_ID.detail,
                ),

                // Dùng để thay `{id}` trong URL.
                id,
            },
        );
    }

    /**
     * Tìm kiếm danh mục kho dưới dạng danh sách phân trang.
     *
     * API này phù hợp với tìm kiếm phía server.
     * Với cây nhỏ, frontend cũng có thể lọc cây cục bộ.
     */
    search(
        params: WarehouseSearchParams,
    ): Observable<WarehousePageResponse> {
        const body = {
            filter: {
                code: this.trim(params.code),
                name: this.trim(params.name),
                whLevel: params.whLevel,
                status: params.status,
                keyword: this.trim(params.keyword),
            },

            /**
             * Backend Warehouse nhận page bắt đầu từ 1.
             */
            pagination: {
                page: params.page,
                size: params.pageSize,
            },

            /**
             * Nếu không có sortField thì gửi danh sách rỗng.
             * Backend sẽ dùng thứ tự mặc định sortOrder, id.
             */
            sorts: params.sortField
                ? [
                    {
                        field: params.sortField,
                        direction: (
                            params.sortDirection || 'ASC'
                        ).toUpperCase(),
                    },
                ]
                : [],
        };

        return this.http.post<
            WarehousePageResponse,
            typeof body
        >(
            null,
            body,
            apiDtnn.warehouse.search,
            {
                context: new HttpContext().set(
                    HttpApiService.REQUEST_ID,
                    WAREHOUSE_REQUEST_ID.search,
                ),
            },
        );
    }

    /**
 * Loại bỏ khoảng trắng đầu/cuối.
 *
 * Nếu người dùng chỉ nhập khoảng trắng,
 * method trả undefined để backend bỏ qua điều kiện đó.
 */
    private trim(
        value?: string | null,
    ): string | undefined {
        const trimmed = value?.trim();
        return trimmed || undefined;
    }


    /**
     * Tạo node kho mới.
     *
     * Backend sẽ:
     * - Kiểm tra mã không trùng.
     * - Kiểm tra cấp cha–con.
     * - Gán người tạo và thời gian tạo.
     */
    create(
        data: WarehouseRequest,
    ): Observable<Warehouse> {
        return this.http.post<
            Warehouse,
            WarehouseRequest
        >(
            null,
            data,
            apiDtnn.warehouse.create,
            {
                context: new HttpContext().set(
                    HttpApiService.REQUEST_ID,
                    WAREHOUSE_REQUEST_ID.create,
                ),
            },
        );
    }


    /**
 * Cập nhật node đang tồn tại.
 *
 * Khi gọi method này, data.id phải có giá trị.
 */
    update(
        data: WarehouseRequest,
    ): Observable<Warehouse> {
        return this.http.put<
            Warehouse,
            WarehouseRequest
        >(
            null,
            data,
            apiDtnn.warehouse.update,
            {
                context: new HttpContext().set(
                    HttpApiService.REQUEST_ID,
                    WAREHOUSE_REQUEST_ID.update,
                ),
            },
        );
    }




    /**
 * Xóa một node theo ID.
 *
 * Chú ý:
 * - Tài liệu yêu cầu xóa mềm.
 * - Backend chuyển STATUS về 0 và giữ lại bản ghi.
 */
    delete(id: number): Observable<void> {
        return this.http.delete<void>(
            null,
            apiDtnn.warehouse.delete,
            {
                context: new HttpContext().set(
                    HttpApiService.REQUEST_ID,
                    WAREHOUSE_REQUEST_ID.delete,
                ),

                // Thay `{id}` trong URL.
                id,
            },
        );
    }

    getAttachments(id: number): Observable<WarehouseAttachment[]> {
        return this.http.get<WarehouseAttachment[]>(null, apiDtnn.warehouse.attachments, {
            id,
            context: new HttpContext().set(HttpApiService.REQUEST_ID, WAREHOUSE_REQUEST_ID.attachmentList),
        });
    }

    uploadAttachments(id: number, files: File[]): Observable<WarehouseAttachment[]> {
        const body = new FormData();
        files.forEach((file) => {
            body.append('files', file, file.name);
        });
        return this.http.post<WarehouseAttachment[], FormData>(null, body, apiDtnn.warehouse.attachments, {
            id,
            context: new HttpContext().set(HttpApiService.REQUEST_ID, WAREHOUSE_REQUEST_ID.attachmentUpload),
        });
    }

    downloadAttachment(id: number): Observable<HttpResponse<Blob>> {
        return this.http.get<HttpResponse<Blob>>(null, apiDtnn.warehouse.attachmentDownload, {
            id,
            responseType: 'blob',
            observe: 'response',
            context: new HttpContext().set(HttpApiService.REQUEST_ID, WAREHOUSE_REQUEST_ID.attachmentDownload),
        });
    }


    deleteAttachment(id: number): Observable<void> {
        return this.http.delete<void>(null, apiDtnn.warehouse.attachmentDelete, {
            id,
            context: new HttpContext().set(HttpApiService.REQUEST_ID, WAREHOUSE_REQUEST_ID.attachmentDelete),
        });
    }

    downloadImportTemplate(level: WarehouseLevel): Observable<HttpResponse<Blob>> {
        return this.http.get<HttpResponse<Blob>>(null, apiDtnn.warehouse.importTemplate, {
            params: { level },
            responseType: 'blob',
            observe: 'response',
            context: new HttpContext().set(HttpApiService.REQUEST_ID, WAREHOUSE_REQUEST_ID.importTemplate),
        });
    }

    importFile(level: WarehouseLevel, file: File, apply: boolean): Observable<WarehouseImportResult> {
        const body = new FormData();
        body.append('file', file, file.name);
        return this.http.post<WarehouseImportResult, FormData>(null, body, apiDtnn.warehouse.importFile, {
            params: { level, apply: String(apply) },
            context: new HttpContext().set(HttpApiService.REQUEST_ID,
                apply ? WAREHOUSE_REQUEST_ID.importApply : WAREHOUSE_REQUEST_ID.importPreview),
        });
    }

    exportFile(keyword: string, showInactive: boolean): Observable<HttpResponse<Blob>> {
        return this.http.get<HttpResponse<Blob>>(null, apiDtnn.warehouse.exportFile, {
            params: { keyword: keyword.trim(), showInactive: String(showInactive) },
            responseType: 'blob',
            observe: 'response',
            context: new HttpContext().set(HttpApiService.REQUEST_ID, WAREHOUSE_REQUEST_ID.export),
        });
    }

    /**
     * Lấy danh sách danh mục dùng chung từ bảng AP_DOMAIN theo TYPE và trạng thái hoạt động (STATUS = 1).
     */
    getApDomainsByType(type: string): Observable<Array<{ code: string; name: string; value?: string }>> {
        return this.http.get<Array<{ code: string; name: string; value?: string }>>(null, apiDtnn.apDomain.byTypeActive, {
            type,
        });
    }
}

/**
 * Chuyển chuỗi Base64 thành Blob và kích hoạt tải file về máy người dùng.
 */
export function downloadBase64File(
    base64Data: string,
    fileName: string,
    mimeType = 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet',
): void {
    if (!base64Data) {
        return;
    }
    const byteCharacters = atob(base64Data);
    const byteNumbers = new Array(byteCharacters.length);
    for (let i = 0; i < byteCharacters.length; i++) {
        byteNumbers[i] = byteCharacters.codePointAt(i) ?? 0;
    }
    const byteArray = new Uint8Array(byteNumbers);
    const blob = new Blob([byteArray], { type: mimeType });
    const url = URL.createObjectURL(blob);
    const link = document.createElement('a');
    link.href = url;
    link.download = fileName;
    link.click();
    URL.revokeObjectURL(url);
}
