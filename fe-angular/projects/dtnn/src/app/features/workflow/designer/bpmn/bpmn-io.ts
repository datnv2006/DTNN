import { saveAs } from 'file-saver';

/** Xuất BPMN XML (đã format) từ modeler. */
export async function exportXml(modeler: any): Promise<string> {
    const { xml } = await modeler.saveXML({ format: true });
    return xml as string;
}

/** Lấy process id (dùng làm processKey) từ definitions hiện tại. */
export function getProcessKey(modeler: any): string {
    try {
        const defs = modeler.getDefinitions();
        const proc = defs?.rootElements?.find((e: any) => e.$type === 'bpmn:Process');
        return proc?.id ?? 'Process_1';
    } catch {
        return 'Process_1';
    }
}

/** Import XML vào modeler rồi fit viewport. */
export async function importXml(modeler: any, xml: string): Promise<void> {
    await modeler.importXML(xml);
    modeler.get('canvas').zoom('fit-viewport', 'auto');
}

/** Tải file .bpmn về máy (tiện ích thiết kế cục bộ, không cần BE). */
export function downloadBpmn(xml: string, name: string): void {
    const blob = new Blob([xml], { type: 'application/bpmn20-xml;charset=UTF-8' });
    saveAs(blob, `${name || 'process'}.bpmn`);
}

/** Đọc nội dung text từ file người dùng chọn. */
export function readFileText(file: File): Promise<string> {
    return file.text();
}
