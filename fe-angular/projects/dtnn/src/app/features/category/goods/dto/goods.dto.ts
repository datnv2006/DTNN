export type GSCOPE = 'TCDT' | 'BO_NGANH' | null;
export type ATTRIBUTE_DATA_TYPE = 'NUMBER' | 'TEXT' | 'DATE' | 'BOOL' | 'DROPDOWN' | 'MULTISELECT' | 'CHECKLIST';
export type GoodsFormMode = 'view' | 'create' | 'edit' | 'categoryView';

export interface GoodsCategoryTreeNode { 
    id: number; 
    code: string; 
    name: string; 
    description?: string | null; 
    ministryCode?: string | null; 
    ministryName?: string | null; 
    ministryCodes?: string[]; 
    status: number; 
    goodsList: GoodsTreeNode[]; 
}

export interface GoodsTreeNode { 
    id: number; 
    code: string; 
    name: string; 
    scope?: GSCOPE; 
    goodsCategoryId?: number; 
    sortOrder?: number | null; 
    status?: number | null; 
    manageSerial: number;
    parentId: number | null;
    children: GoodsTreeNode[];
}

export interface GoodsChildDto {
    id: number;
    code: string;
    name: string;
    uom: string | null;
    storageDuration: number | null;
    preservationMethod: string | null;
    manageSerial: number;
    status: number;
}

export interface Goods { 
    id: number; 
    code: string; 
    name: string; 
    description: string | null; 
    goodsCategoryId: number;
    parentId: number | null;
    symbol: string | null; 
    uom: string | null; 
    managingLevel: string | null; 
    regulationTypeId: number | null; 
    insuranceGroup: string | null; 
    scope: GSCOPE; 
    sortOrder: number | null; 
    status: number; 
    attributes: GoodsAttributeAssign[]; 
    attachments?: GoodsAttachmentItem[]; 
    createdBy?: string | null; 
    createdAt?: string | null; 
    updatedBy?: string | null; 
    updatedAt?: string | null;
    manageSerial: number;
    riceType?: string | null;
    brokenRate?: string | number;
    preservationMethod?: string | null;
    storageDuration?: number | null;
}

export interface GoodsSubmitPayload { 
    id?: number; 
    code: string; 
    name: string; 
    description?: string | null; 
    goodsCategoryId: number; 
    parentId?: number | null;
    symbol?: string | null; 
    uom?: string | null; 
    managingLevel?: string | null; 
    regulationTypeId?: number | null; 
    insuranceGroup?: string | null; 
    scope?: GSCOPE; 
    sortOrder?: number | null; 
    status?: number; 
    attributes?: GoodsAttrAssignPayload[]; 
    attachments?: GoodsAttachmentItem[]; 
    manageSerial?: number;
    riceType?: string | null;
    brokenRate?: string | number | null;
    preservationMethod?: string | null;
    storageDuration?: number | null;
}

export interface GoodsAttachmentItem { 
    id?: number | string; 
    linkId?: number; 
    documentId?: number; 
    fileId?: number;
    content: string; 
    fileName: string; 
    fileUrl?: string; 
    file?: File; 
}

export interface GoodsAttrAssignPayload { 
    id: number | null; 
    goodsId: number; 
    attributeId: number; 
    valueId: number | null; 
    attrValue: string | null; 
    sortOrder: number; 
}

export interface GoodsAttribute { 
    id: number; 
    code: string; 
    name: string; 
    dataType: ATTRIBUTE_DATA_TYPE; 
    measureUnit: string | null; 
    goodsCategoryId: number | null; 
    description: string | null; 
    isRequired: number; 
    isSystem: number; 
    status: number;
    manageSerial: number;
    goodsId: number | null;
}

export interface GoodsAttributeValue { 
    id: number; 
    code: string; 
    attributeId: number; 
    label: string; 
    sortOrder: number; 
    status: number; 
}

export interface RegulationType { 
    id: number; 
    code: string; 
    attributeId: number; 
    label: string; 
    symbol: string;
    sortOrder: number; 
    status: number; 
}

export interface GoodsAttributeAssign { 
    id: number; 
    goodsId: number; 
    attributeId: number; 
    attributeName: string; 
    attributeCode: string; 
    attributeDataType: ATTRIBUTE_DATA_TYPE; 
    valueId: number | null; 
    valueLabel: string | null; 
    attrValue: string | null; 
    sortOrder: number; 
}
