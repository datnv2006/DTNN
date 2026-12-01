import type { PDFDocumentProxy } from 'pdfjs-dist';

type PdfJs = typeof import('pdfjs-dist');

let loading: Promise<PdfJs> | null = null;

/** Thư mục asset pdf.js (khai trong angular.json): worker + cmaps + font chuẩn + wasm + icc, cùng origin, chạy offline. */
const ASSET_DIR = 'assets/pdfjs/';

const assetUrl = (name: string): string => new URL(ASSET_DIR + name, document.baseURI).toString();

/** Nạp pdf.js theo yêu cầu (chunk riêng, không vào bundle ban đầu) và trỏ worker `.mjs` về asset cùng origin. */
export function loadPdfJs(): Promise<PdfJs> {
  if (!loading) {
    loading = import('pdfjs-dist').then((lib) => {
      lib.GlobalWorkerOptions.workerSrc = assetUrl('pdf.worker.min.mjs');
      return lib;
    });
    loading.catch(() => {
      loading = null; // lần sau thử lại thay vì giữ lỗi
    });
  }
  return loading;
}

/** Mở PDF từ byte. pdf.js CHUYỂN quyền sở hữu buffer sang worker (làm nó rỗng) ⇒ luôn đưa bản sao. */
export async function openPdf(bytes: Uint8Array<ArrayBuffer>): Promise<PDFDocumentProxy> {
  const lib = await loadPdfJs();
  return lib.getDocument({
    data: bytes.slice(),
    cMapUrl: assetUrl('cmaps/'),
    cMapPacked: true,
    standardFontDataUrl: assetUrl('standard_fonts/'),
    wasmUrl: assetUrl('wasm/'),
    iccUrl: assetUrl('iccs/'),
  }).promise;
}
