/**
 * Ambient declarations cho 2 package properties-panel của bpmn.io — chúng KHÔNG ship TS types.
 *
 * `bpmn-js` v18 tự có types nên KHÔNG khai ở đây: khai lại sẽ che mất type thật và biến
 * `BpmnModeler`, `is`, `getBusinessObject` thành `any` một cách vô ích.
 *
 * Chỉ khai đúng những export mà code trong `features/workflow/designer/bpmn/**` thực sự import —
 * thêm export mới thì phải khai thêm ở đây, nếu không `tsc` báo TS2305 (không có member).
 *
 * Kiểu để `any` vì đây là component **preact** của properties-panel: chữ ký thật phụ thuộc runtime
 * của bpmn-js (`useService` tra DI container theo chuỗi), không mô tả tĩnh được cho có ích.
 */

declare module 'bpmn-js-properties-panel' {
  /** Module didi cắm panel thuộc tính vào modeler. */
  export const BpmnPropertiesPanelModule: any;
  /** Module didi cấp các group thuộc tính BPMN chuẩn. */
  export const BpmnPropertiesProviderModule: any;
  /** Hook preact tra service trong DI container của bpmn-js (vd 'modeling', 'bpmnFactory'). */
  export const useService: (type: string, strict?: boolean) => any;
}

declare module '@bpmn-io/properties-panel' {
  // --- Entry components ---
  export const TextFieldEntry: (props: any) => any;
  export const TextAreaEntry: (props: any) => any;
  export const CheckboxEntry: (props: any) => any;
  export const SelectEntry: (props: any) => any;

  // --- Group components ---
  export const Group: (props: any) => any;
  export const ListGroup: (props: any) => any;

  // --- Cờ "đã sửa" (hiện dấu chấm xanh cạnh nhãn entry) ---
  export const isTextFieldEntryEdited: (node: any) => boolean;
  export const isTextAreaEntryEdited: (node: any) => boolean;
  export const isCheckboxEntryEdited: (node: any) => boolean;
  export const isSelectEntryEdited: (node: any) => boolean;
}
