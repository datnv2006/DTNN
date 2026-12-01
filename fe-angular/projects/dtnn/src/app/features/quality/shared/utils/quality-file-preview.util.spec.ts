import { fileExtension, previewKindOf, previewMimeOf } from './quality-file-preview.util';

describe('Xem trước tệp đính kèm — phân loại theo đuôi tệp', () => {
  it('lấy đuôi tệp không phân biệt hoa/thường; tên không có đuôi hoặc trống thì rỗng', () => {
    expect(fileExtension('Chung-thu.PDF')).toBe('pdf');
    expect(fileExtension('ban.quet.cuoi.JPG')).toBe('jpg');
    expect(fileExtension('khong-co-duoi')).toBe('');
    expect(fileExtension('  ')).toBe('');
    expect(fileExtension(null)).toBe('');
    expect(fileExtension(undefined)).toBe('');
  });

  it('PDF xem bằng khung PDF; png/jpg/jpeg xem bằng thẻ ảnh; Word/Excel và đuôi lạ chỉ hiện thông tin + Tải xuống', () => {
    expect(previewKindOf('a.pdf')).toBe('pdf');
    expect(previewKindOf('A.PDF')).toBe('pdf');
    expect(previewKindOf('a.png')).toBe('image');
    expect(previewKindOf('a.JPG')).toBe('image');
    expect(previewKindOf('a.jpeg')).toBe('image');
    expect(previewKindOf('a.docx')).toBe('other');
    expect(previewKindOf('a.xlsx')).toBe('other');
    expect(previewKindOf('khong-co-duoi')).toBe('other');
    expect(previewKindOf(null)).toBe('other');
  });

  it('gán lại MIME theo đuôi vì backend trả octet-stream cho mọi tệp: pdf → application/pdf, ảnh → image/*, còn lại không gán', () => {
    expect(previewMimeOf('a.pdf')).toBe('application/pdf');
    expect(previewMimeOf('a.png')).toBe('image/png');
    expect(previewMimeOf('a.jpg')).toBe('image/jpeg');
    expect(previewMimeOf('a.JPEG')).toBe('image/jpeg');
    expect(previewMimeOf('a.docx')).toBeNull();
    expect(previewMimeOf('khong-co-duoi')).toBeNull();
  });
});
