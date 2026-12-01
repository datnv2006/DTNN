import { computed, Injectable, inject, type OnDestroy, signal } from '@angular/core';
import { catchError, EMPTY, Subject, type Subscription, takeUntil, timer } from 'rxjs';
import type {
  SignatureTemplate,
  SignerProfile,
  SimCreateRequest,
  SimSignConfig,
  SimSignDocument,
  SimSignTarget,
  SimTransaction,
} from '../dto/sim-sign.dto';
import { base64ToBytes } from '../utils/sim-sign-base64.util';
import { simErrorCode, simErrorMessage } from '../utils/sim-sign-error.util';
import { newIdempotencyKey } from '../utils/sim-sign-idempotency.util';
import type { PdfRect } from '../utils/sim-sign-geometry';
import { describeEnd, isPendingStatus, isTerminalStatus, pollTransaction } from '../utils/sim-sign-poll';
import { SimSignApiService } from './sim-sign-api.service';

export type SimSignPhase =
  | 'loading'
  | 'ready'
  | 'submitting'
  | 'waiting'
  | 'saving'
  | 'saveFailed'
  | 'documentChanged'
  | 'saved';

/** BE từ chối lưu (409) vì văn bản đã đổi sau khi ký, hoặc bản đã ký không khớp bản hệ thống — phải mở lại từ §8.1. */
export const DOCUMENT_CHANGED_CODES: readonly string[] = ['SIM_DOCUMENT_CHANGED', 'SIM_DOCUMENT_MISMATCH'];

export const NO_PHONE_MESSAGE = 'Tài khoản chưa được khai báo số điện thoại SIM ký số. Liên hệ quản trị hệ thống.';
export const NO_TEMPLATE_MESSAGE = 'Bạn chưa chọn chữ ký số';
/** Thêm sau `expiresAt` trước khi bỏ cuộc hỏi (server tự hết hạn giao dịch; đây chỉ chặn hỏi vô hạn khi mất liên lạc). */
const GIVE_UP_GRACE_MS = 60_000;
const GIVE_UP_FALLBACK_MS = 10 * 60_000;

/** Tham số của một lần bấm "Thực hiện ký". `pin` chỉ có khi `pinOnWeb`; không giữ lại ở bất kỳ trạng thái nào. */
export interface SimSignRequest {
  page: number;
  rect: PdfRect;
  pin?: string;
}

/**
 * Luồng ký SIM của một màn hình (ĐT §9.2): nạp hồ sơ + tài liệu + mẫu mặc định, tạo giao dịch (BE tự lấy PDF), hỏi kết quả, huỷ,
 * lưu bản đã ký. Không biết gì về giao diện — component chỉ đọc signal và gọi `sign()` / `cancelWaiting()` / ….
 * Cung cấp ở cấp component (`providers`) để mỗi màn một luồng và `ngOnDestroy` chạy khi đóng màn.
 */
@Injectable()
export class SimSignFlow implements OnDestroy {
  private readonly api = inject(SimSignApiService);

  readonly profile = signal<SignerProfile | null>(null);
  readonly doc = signal<SimSignDocument | null>(null);
  readonly template = signal<SignatureTemplate | null>(null);
  readonly phase = signal<SimSignPhase>('loading');
  readonly error = signal<string | null>(null);
  readonly transaction = signal<SimTransaction | null>(null);
  readonly docError = signal<string | null>(null);
  readonly checkingCert = signal(false);
  /** Phát khi bản đã ký đã được BE lưu — màn đóng, tải lại dữ liệu. */
  readonly saved$ = new Subject<void>();

  /** Byte PDF chỉ để vẽ (pdf.js) — không bao giờ gửi lên — đổi (signal) cùng lúc `doc` có giá trị. */
  readonly pdfBytes = computed(() => (this.doc() ? this.pdf : null));
  readonly hasPhone = computed(() => this.profile()?.hasPhone === true);
  readonly noPhone = computed(() => this.profile() !== null && !this.hasPhone());
  readonly canSign = computed(() => this.phase() === 'ready' && this.hasPhone() && this.doc() !== null);

  private target!: SimSignTarget;
  private config!: SimSignConfig;
  private pdf: Uint8Array<ArrayBuffer> | null = null;
  private pendingSaveId: string | null = null;
  private pollSub: Subscription | null = null;
  private readonly stop$ = new Subject<void>();
  private destroyed = false;

  get pinOnWeb(): boolean {
    return this.config?.pinOnWeb === true;
  }

  /** Gọi §7.1 + §8.1 + mẫu mặc định song song; PDF luôn hiện dù hồ sơ chưa có số SIM. */
  init(target: SimSignTarget, config: SimSignConfig): void {
    this.target = target;
    this.config = config;
    this.phase.set('loading');
    let pending = 2;
    const settle = (): void => {
      if (--pending === 0 && this.phase() === 'loading') {
        this.phase.set('ready');
      }
    };
    this.api.profile().pipe(takeUntil(this.stop$)).subscribe({
      next: (p) => {
        this.profile.set(p);
        if (!p.hasPhone) {
          this.error.set(NO_PHONE_MESSAGE);
        }
        settle();
      },
      error: (e) => {
        this.error.set(simErrorMessage(e));
        settle();
      },
    });
    this.api.document(target).pipe(takeUntil(this.stop$)).subscribe({
      next: (d) => {
        try {
          this.pdf = base64ToBytes(d.pdfBase64);
          this.doc.set(d);
        } catch {
          this.docError.set('Không đọc được tài liệu cần ký.');
        }
        settle();
      },
      error: (e) => {
        this.docError.set(simErrorMessage(e));
        settle();
      },
    });
    this.api.templates(0, 1).pipe(takeUntil(this.stop$)).subscribe({
      next: (page) => {
        const first = page.content?.[0];
        if (first?.isDefault && !this.template()) {
          this.template.set(first);
        }
      },
      // Không có mẫu mặc định / lỗi tải: người dùng tự bấm "Chọn chữ ký".
      error: () => undefined,
    });
  }

  chooseTemplate(template: SignatureTemplate | null): void {
    this.template.set(template);
  }

  /** Link "Kiểm tra chứng thư SIM" (ĐT §7.2): server chờ Ban Cơ yếu tới 30 giây. */
  checkCertificate(): void {
    if (this.checkingCert() || !this.hasPhone()) {
      return;
    }
    this.error.set(null);
    this.checkingCert.set(true);
    this.api.checkCertificate().pipe(takeUntil(this.stop$)).subscribe({
      next: (p) => {
        this.checkingCert.set(false);
        this.profile.set(p);
      },
      error: (e) => {
        this.checkingCert.set(false);
        this.error.set(simErrorMessage(e));
      },
    });
  }

  reportError(message: string): void {
    this.error.set(message);
  }

  /** Bước "Thực hiện ký" sau khi người dùng đã xác nhận: tạo giao dịch với khoá Idempotency mới. */
  sign(req: SimSignRequest): void {
    const doc = this.doc();
    const template = this.template();
    if (!this.canSign() || !doc) {
      return;
    }
    if (!template) {
      this.error.set(NO_TEMPLATE_MESSAGE);
      return;
    }
    const request: SimCreateRequest = { page: req.page, rect: req.rect, templateId: template.id };
    this.error.set(null);
    this.phase.set('submitting');
    // KHÔNG takeUntil(stop$): đóng màn lúc yêu cầu còn bay thì BE vẫn có thể đã tạo giao dịch — phải nhận được
    // phản hồi để huỷ (xem `onCreated`), huỷ subscription là để lại giao dịch mồ côi.
    this.api.createTransaction(this.target, request, newIdempotencyKey(), req.pin).subscribe({
      next: (tx) => this.onCreated(tx),
      error: (e) => {
        if (!this.destroyed) {
          this.onCreateError(e, doc);
        }
      },
    });
  }

  /** "Huỷ yêu cầu ký" (ĐT §7.7). 409 (đã kết thúc) thì hỏi lại trạng thái thật. */
  cancelWaiting(): void {
    const tx = this.transaction();
    if (!tx || this.phase() !== 'waiting') {
      return;
    }
    this.stopPolling();
    this.api.cancel(tx.transactionId).pipe(takeUntil(this.stop$)).subscribe({
      next: (t) => this.onEnd(t),
      error: (e) => {
        this.error.set(simErrorMessage(e));
        this.api.transaction(tx.transactionId).pipe(takeUntil(this.stop$)).subscribe({
          next: (t) => (isTerminalStatus(t.status) ? this.onEnd(t) : this.track(t)),
          error: () => this.track(tx),
        });
      },
    });
  }

  /** "Lưu lại bản đã ký" — gọi lại §8.2 với mã đã giữ, không bắt ký lại. */
  retrySave(): void {
    if (this.pendingSaveId) {
      this.save(this.pendingSaveId);
    }
  }

  ngOnDestroy(): void {
    const tx = this.transaction();
    const waiting = this.phase() === 'waiting';
    this.destroyed = true;
    this.stopPolling();
    this.stop$.next();
    this.stop$.complete();
    // Đóng màn khi đang chờ ⇒ huỷ giao dịch (ĐT §7.7). Lỗi huỷ bỏ qua: server tự hết hạn.
    if (waiting && tx) {
      this.cancelOrphan(tx.transactionId);
    }
  }

  /** Mở lại ký từ §8.1 sau `SIM_DOCUMENT_CHANGED` / `SIM_DOCUMENT_MISMATCH`: nạp lại hồ sơ + tài liệu mới, giữ mẫu đang chọn. */
  reloadDocument(): void {
    if (this.phase() !== 'documentChanged') {
      return;
    }
    this.pendingSaveId = null;
    this.pdf = null;
    this.doc.set(null);
    this.docError.set(null);
    this.transaction.set(null);
    this.error.set(null);
    this.init(this.target, this.config);
  }

  /** Huỷ không gắn với `stop$` (chạy được cả khi màn đã đóng). Lỗi bỏ qua: server tự hết hạn giao dịch. */
  private cancelOrphan(transactionId: string): void {
    this.api.cancel(transactionId).subscribe({ error: () => undefined });
  }

  private onCreated(tx: SimTransaction): void {
    if (this.destroyed) {
      // Màn đã đóng trước khi phản hồi về: giao dịch mồ côi ⇒ huỷ ngay, tuyệt đối không lưu.
      if (!isTerminalStatus(tx.status)) {
        this.cancelOrphan(tx.transactionId);
      }
      return;
    }
    this.track(tx);
  }

  private onCreateError(e: unknown, doc: SimSignDocument): void {
    if (simErrorCode(e) !== 'SIGN_ALREADY_PENDING') {
      this.fail(simErrorMessage(e));
      return;
    }
    // Có giao dịch đang chờ của CHÍNH MÌNH (vd tải lại trang giữa chừng) ⇒ theo dõi tiếp; không thì hiện `detail`.
    this.api
      .findTransactions(doc.sourceSystem, doc.sourceRef)
      .pipe(
        catchError(() => EMPTY),
        takeUntil(this.stop$),
      )
      .subscribe({
        next: (list) => {
          const mine = list.find((t) => isPendingStatus(t.status));
          if (mine) {
            this.track(mine);
          } else {
            this.fail(simErrorMessage(e));
          }
        },
        complete: () => {
          if (!this.destroyed && this.phase() === 'submitting') {
            this.fail(simErrorMessage(e));
          }
        },
      });
  }

  private track(tx: SimTransaction): void {
    this.transaction.set(tx);
    if (describeEnd(tx)) {
      this.onEnd(tx);
      return;
    }
    this.phase.set('waiting');
    this.stopPolling();
    const expires = tx.expiresAt ? Date.parse(tx.expiresAt) : Number.NaN;
    const giveUpIn = Number.isNaN(expires) ? GIVE_UP_FALLBACK_MS : Math.max(0, expires - Date.now()) + GIVE_UP_GRACE_MS;
    this.pollSub = pollTransaction(() => this.api.transaction(tx.transactionId))
      .pipe(takeUntil(this.stop$), takeUntil(timer(giveUpIn)))
      .subscribe({
        next: (t) => {
          this.transaction.set(t);
          if (describeEnd(t)) {
            this.onEnd(t);
          }
        },
        complete: () => {
          if (!this.destroyed && this.phase() === 'waiting') {
            this.fail('Quá thời gian chờ nhập PIN trên điện thoại.');
          }
        },
      });
  }

  private onEnd(tx: SimTransaction): void {
    this.stopPolling();
    const end = describeEnd(tx);
    if (end?.kind === 'completed') {
      this.save(tx.transactionId);
    } else if (end) {
      this.fail(end.message);
    }
  }

  private save(transactionId: string): void {
    this.pendingSaveId = transactionId;
    this.error.set(null);
    this.phase.set('saving');
    this.api.save(this.target, transactionId).pipe(takeUntil(this.stop$)).subscribe({
      next: () => {
        this.pendingSaveId = null;
        this.phase.set('saved');
        this.saved$.next();
      },
      error: (e) => {
        this.error.set(simErrorMessage(e));
        if (DOCUMENT_CHANGED_CODES.includes(simErrorCode(e) ?? '')) {
          // Bản đã ký thuộc phiên bản văn bản cũ: lưu lại vô ích ⇒ bỏ mã giao dịch, chỉ cho mở lại tài liệu.
          this.pendingSaveId = null;
          this.phase.set('documentChanged');
        } else {
          this.phase.set('saveFailed');
        }
      },
    });
  }

  private fail(message: string): void {
    this.error.set(message);
    this.transaction.set(null);
    this.phase.set('ready');
  }

  private stopPolling(): void {
    this.pollSub?.unsubscribe();
    this.pollSub = null;
  }
}
