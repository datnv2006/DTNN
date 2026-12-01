export function CheckDomainisValid(domain: string): boolean {
  // Kiểm tra nếu domain là localhost hoặc một địa chỉ IP hợp lệ
  const replacedDomain = domain.replaceAll('.', '').replaceAll(':', '');
  const isIpAddress = /^\d+$/.test(replacedDomain);
  if (domain === 'localhost' || isIpAddress) {
    return false;
  }
  return true;
}
