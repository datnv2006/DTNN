// [VENDORED tu base code doi tac] src/app/utils/check-domain-isValid.ts @ commit 2bf9f1e, copy 2026-08-21
// KHONG sua tay o day. Doi tac sua ban goc -> so bang:
//   git diff 2bf9f1e -- src/app/utils/check-domain-isValid.ts
export function CheckDomainisValid(domain: string): boolean {
  // Kiểm tra nếu domain là localhost hoặc một địa chỉ IP hợp lệ
  const replacedDomain = domain.replaceAll('.', '').replaceAll(':', '');
  const isIpAddress = /^\d+$/.test(replacedDomain);
  if (domain === 'localhost' || isIpAddress) {
    return false;
  }
  return true;
}
