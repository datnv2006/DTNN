import { Pipe, PipeTransform } from '@angular/core';
import { DomSanitizer, SafeResourceUrl } from '@angular/platform-browser';

/**
 * Pipe để sanitize URL cho iframe (blob URL của PDF).
 * Angular bảo vệ khỏi XSS nên chỉ bypass cho blob URL tin cậy, URL khác trả null.
 */
@Pipe({
  name: 'sanitizeUrl',
  standalone: true,
})
export class SanitizeUrlPipe implements PipeTransform {
  constructor(private readonly sanitizer: DomSanitizer) {}

  transform(url: string | null): SafeResourceUrl | null {
    // Chỉ tin blob: do chính app tạo từ file BE trả về
    if (!url?.startsWith('blob:')) {
      return null;
    }
    return this.sanitizer.bypassSecurityTrustResourceUrl(url); // NOSONAR typescript:S6268 - chỉ blob: app tự tạo, URL khác trả null ở trên
  }
}
