/** Một người chọn được để ký thay — cán bộ có quyền Tác động ở kho của chứng từ hoặc kho cấp trên (BE `RoleScopeDao.Editor`). */
export interface SignerEditor {
  username: string;
  fullName: string | null;
  positionName: string | null;
  signRole: string | null;
  warehouseId: number | null;
  warehouseName: string | null;
}

/** Một bước ký của quy trình (BE `SignerPlanService.StepPlan`). */
export interface SignerStepPlan {
  stepKey: string;
  stepName: string;
  signRole: string | null;
  scopeLevel: string | null;
  /** `false` = bước Người lập, không đổi được. */
  editable: boolean;
  /** Người ký mặc định: theo vai, hoặc người tick "Người ký" ở bảng thành phần. `null` = vai nhiều người giữ / không tìm ra. */
  defaultUsername: string | null;
  defaultName: string | null;
  defaultCandidates: string[];
  /** Người đã chọn ký thay ở lần lưu trước (dòng MANUAL riêng chứng từ). */
  chosenUsername: string | null;
  chosenName: string | null;
  /** Bước không tìm ra ai theo cấu hình — vẫn chọn tay được. */
  error: string | null;
}

/** `GET /business-minutes/{id}/signer-plan`. */
export interface SignerPlan {
  steps: SignerStepPlan[];
  editors: SignerEditor[];
}

/**
 * Nguồn dữ liệu của popup "Người ký". Mặc định popup gọi API chứng từ động (`business-minutes`); màn khác có
 * cùng khuôn BE (vd Sổ theo dõi bảo quản) truyền nguồn riêng qua `data.source`.
 */
export interface SignerPlanSource {
  plan(id: number): import('rxjs').Observable<SignerPlan>;
  /** `stepKey → username`; để trống hoặc trùng người mặc định = bỏ chọn. */
  save(id: number, signers: Record<string, string>): import('rxjs').Observable<SignerPlan>;
}
