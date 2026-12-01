import type { IColumnConfig } from '../dto/monitoring.dto';

export const MONITORING_REQUEST_ID = {
  dashboard: 'jobrunr.monitor.dashboard',
  queryJob: 'jobrunr.monitor.query-job',
  findRecurringJobs: 'jobrunr.monitor.find-recurring-jobs',
  getTree: 'jobrunr.monitor.get-tree',
  getAllProcess: 'jobrunr.monitor.get-all-process',
  getActiveApps: 'jobrunr.monitor.get-active-apps',
  saveApp: 'jobrunr.monitor.save-app',
  deleteJob: 'jobrunr.job.delete',
  deleteAllJob: 'jobrunr.job.delete-all',
  recurringJob: 'jobrunr.job.recurring',
  recurringAllJob: 'jobrunr.job.recurring-all',
  enqueueingJob: 'jobrunr.job.enqueueing',
  enqueueingAllJob: 'jobrunr.job.enqueueing-all',
  schedulingJob: 'jobrunr.job.scheduling',
};

export const MONITORING_API = {
  dashboard: '/jobrunr/api/monitor/dashboard',
  queryJob: '/jobrunr/api/monitor/query-job',
  findRecurringJobs: '/jobrunr/api/monitor/find-recurring-jobs',
  getTree: '/jobrunr/api/thread-management/group/get-tree',
  getAllProcess: '/jobrunr/api/thread-management/get-by-group-id',
  getActiveApps: '/jobrunr/api/thread-management/app/get-active',
  saveApp: '/jobrunr/api/thread-management/app/save',
  deleteJob: '/jobrunr/api/job/{id}',
  deleteAllJob: '/jobrunr/api/job/delete-all-job/{id}',
  recurringJob: '/jobrunr/api/job/recurring/{id}',
  recurringAllJob: '/jobrunr/api/job/recurring-all/{id}',
  enqueueingJob: '/jobrunr/api/job/enqueueing/{id}',
  enqueueingAllJob: '/jobrunr/api/job/enqueueing-all/{id}',
  schedulingJob: '/jobrunr/api/job/scheduling/{id}',
};

export const DEFAULT_HISTORY_COLUMNS: IColumnConfig[] = [
  { field: 'stt', label: 'monitoring.history.column.stt', visible: true, pinned: 'left', width: '60px' },
  { field: 'id', label: 'monitoring.history.column.jobId', visible: true, pinned: null, width: '160px', sortable: true },
  { field: 'jobName', label: 'monitoring.history.column.jobName', visible: true, pinned: null, width: '180px', sortable: true },
  { field: 'createdAt', label: 'monitoring.history.column.createdAt', visible: true, pinned: null, width: '150px', sortable: true },
  { field: 'scheduledTime', label: 'monitoring.history.column.scheduledTime', visible: true, pinned: null, width: '150px', sortable: true },
  { field: 'state', label: 'monitoring.history.column.status', visible: true, pinned: null, width: '120px' },
  { field: 'actions', label: 'monitoring.history.column.actions', visible: true, pinned: 'right', width: '100px' },
];

