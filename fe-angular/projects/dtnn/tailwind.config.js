/** @type {import('tailwindcss').Config} */
import PrimeUI from 'tailwindcss-primeui';

/*
 * Tailwind config RIÊNG của app DTNN. Angular tìm `tailwind.config.js` từ project root trước, rồi
 * mới lên workspace root — nên file này thắng `../../tailwind.config.js` cho project `dtnn`.
 *
 * Vì sao cần file riêng: config gốc khai `content: ["./src/**"]`, KHÔNG phủ `projects/`. Dùng nó
 * thì Tailwind purge sạch mọi class trong template của app này — màn hình mở được nhưng mất hết
 * layout, và KHÔNG có lỗi nào. Muốn sửa ở config gốc thì phải thêm 1 dòng vào file đối tác gửi
 * (mỗi lần copy base là mất); khai riêng ở đây thì không.
 *
 * CHỈ cần `projects/dtnn/**`: mọi component app này dùng đã nằm trong project, không còn
 * template nào nằm ở `src/`.
 *
 * Phần `theme` chép từ `../../tailwind.config.js`. Cố ý KHÔNG `require()` file đó: nó viết lai
 * `import` (ESM) với `module.exports` (CJS), nạp chéo dễ vỡ tuỳ loader. Đối tác đổi theme thì
 * đồng bộ tay — đánh đổi lấy việc không phải sửa file của họ.
 */
module.exports = {
  content: ['./projects/dtnn/**/*.{html,ts}'],
  /*
   * Khoi `theme` DONG BO NGUYEN VAN tu repo-cdtnn-web-common/tailwind.config.js ban 11/09
   * (base-fe-angular 809fc5e), 2026-09-12 — de 3 app nay nhin giong het app cua doi tac.
   *
   * Ban truoc chi chep phan `colors` cu + fontSize, THIEU:
   *   - thang `primary` (do CDTNN) va `surface` (slate) -> `bg-primary`, `text-primary`,
   *     `border-surface-*` khong co lop nao duoc sinh ra, im lang khong bao loi
   *   - `borderRadius` sm/md/lg/full -> `rounded-sm` ra 2px mac dinh thay vi 6px
   *   - `fontFamily.sans` = Inter -> chu toan app khac han doi tac
   *
   * Doi tac doi theme thi dong bo tay lai khoi nay.
   */
  theme: {
    extend: {
      colors: {
        primary: {
          // [DTNN] 24/09: mọi bậc trỏ token preset (fallback = hex cũ) — class `text-primary-600`,
          // `bg-surface-50`… biên dịch cố định nên trước đây KHÔNG theo theme `dtnn_v1`.
          50: 'var(--p-primary-50, #FDE8E9)',
          100: 'var(--p-primary-100, #FBC4C6)',
          200: 'var(--p-primary-200, #F79DA2)',
          300: 'var(--p-primary-300, #F58286)',
          400: 'var(--p-primary-400, #EE4C52)',
          500: 'var(--p-primary-500, #E1252C)',
          600: 'var(--p-primary-600, #CB2127)', // CDTNN Brand Red
          700: 'var(--p-primary-700, #9F161A)',
          800: 'var(--p-primary-800, #7A0F13)',
          900: 'var(--p-primary-900, #55080A)',
          950: 'var(--p-primary-950, #380406)',
          // [DTNN] Trỏ token preset thay vì mã cứng: `text-primary`/`bg-primary` nằm ở layer
          // `tailwind-utilities` (sau `primeng`) nên core không ghi đè được. Preset `dtnn` có
          // `--p-primary-color` = {primary.600} = #CB2127 ⇒ giữ nguyên; `dtnn_v1` ra #db0719.
          DEFAULT: 'var(--p-primary-color, #CB2127)',
        },
        surface: {
          0: 'var(--p-surface-0, #FFFFFF)',
          50: 'var(--p-surface-50, #F8FAFC)',
          100: 'var(--p-surface-100, #F1F5F9)',
          200: 'var(--p-surface-200, #E2E8F0)',
          300: 'var(--p-surface-300, #CBD5E1)',
          400: 'var(--p-surface-400, #94A3B8)',
          500: 'var(--p-surface-500, #64748B)',
          600: 'var(--p-surface-600, #475569)',
          700: 'var(--p-surface-700, #334155)',
          800: 'var(--p-surface-800, #1E293B)',
          900: 'var(--p-surface-900, #1A1D20)',
          950: 'var(--p-surface-950, #0F172A)',
        },
        'gray-950': '#0C111D',
        'gray-700': '#344054',
        'black-base': '#000B17',
        'secondary-700': '#0090B3',
        'secondary-800': '#00738F',
        'white-4d': '#FFFFFF4D',
        'gray-100': '#98A2B3',
      },
      borderRadius: {
        'sm': '6px',
        'md': '8px',
        'lg': '16px',
        'full': '99999px',
      },
      fontSize: {
        'custom-36': '36px',
        'custom-20': '20px',
        'custom-18': '18px',
        'custom-16': '16px',
        'custom-14': '14px',
        'custom-12': '12px'
      },
      fontFamily: {
        sans: ['Inter', '-apple-system', 'BlinkMacSystemFont', 'Segoe UI', 'Roboto', 'sans-serif'],
        'inter': ['Inter', 'sans-serif'],
        'Roboto': ['Roboto', 'sans-serif'],
      }
    },
  },
  plugins: [PrimeUI],
};
