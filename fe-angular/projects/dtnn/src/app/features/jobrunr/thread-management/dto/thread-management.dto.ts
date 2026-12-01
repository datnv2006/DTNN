/** Cờ 0/1 backend có thể trả dạng số hoặc chuỗi. */
export type ThreadFlagValue = number | string | null;

export interface ThreadProcess {
  id?: string | null;
  uuid?: string | null;
  name?: string | null;
  scheduleType?: string | null;
  scheduleValue?: string | null;
  className?: string | null;
  autoStart?: ThreadFlagValue;
  status?: ThreadFlagValue;
  shedLock?: ThreadFlagValue;
  lockAtLeast?: string | null;
  lockAtMost?: string | null;
  createdTime?: string | null;
  createdUser?: string | null;
  updatedTime?: string | null;
  updatedUser?: string | null;
  description?: string | null;
  groupId?: string | null;
  params?: unknown;
  parentId?: string | null;
  code?: string | null;
  appId?: string | null;
  serviceHost?: string | null;
  children?: ThreadProcess[];
  type?: string | null;
  stt?: number;
}

export interface ThreadGroupNode extends ThreadProcess {
  id: string;
  name: string;
  children: ThreadGroupNode[];
}

export interface ThreadManagementFormValue {
  id?: string | null;
  name: string;
  appId?: string | null;
  groupId?: string | null;
  scheduleType: string;
  scheduleValue: string;
  status: string;
  shedLock: string;
  lockAtLeast?: string | null;
  lockAtMost?: string | null;
  autoStart: string;
  className: string;
  description?: string | null;
  params: string;
}

export type ThreadManagementDialogMode = 'create' | 'edit' | 'view';
export type ThreadGroupDialogMode = 'create' | 'edit';

export interface ThreadGroupSaveRequest {
  mode: ThreadGroupDialogMode;
  node: ThreadGroupNode;
  name: string;
}

export interface ThreadProcessDialogData {
  mode: ThreadManagementDialogMode;
  editData?: ThreadProcess;
  activeApps: ThreadProcess[];
  groupTree: ThreadGroupNode[];
}

export interface ThreadGroupDialogData {
  mode: ThreadGroupDialogMode;
  editData?: ThreadGroupNode;
  parentId?: string | null;
}

export interface ThreadManagementDialogResult {
  savedMode: 'create' | 'edit';
}
