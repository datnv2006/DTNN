export const THREAD_MANAGEMENT_STATUS = {
  active: '1',
  inactive: '0',
} as const;

export const THREAD_MANAGEMENT_SCHEDULE_TYPES = [
  { value: 'DURATION', label: 'threadManagement.scheduleType.duration' },
  { value: 'CRON', label: 'threadManagement.scheduleType.cron' },
  { value: 'DELAY', label: 'threadManagement.scheduleType.delay' },
] as const;

export const THREAD_MANAGEMENT_PAGE_SIZE_OPTIONS: number[] = [10, 20, 50, 100];

export const THREAD_MANAGEMENT_REQUEST_ID = {
  groupTree: 'jobrunr.thread-management.group-tree',
  activeApps: 'jobrunr.thread-management.active-apps',
  processList: 'jobrunr.thread-management.process-list',
  groupSave: 'jobrunr.thread-management.group-save',
  groupDelete: 'jobrunr.thread-management.group-delete',
  processCreate: 'jobrunr.thread-management.process-create',
  processUpdate: 'jobrunr.thread-management.process-update',
  processDelete: 'jobrunr.thread-management.process-delete',
} as const;
