export interface IDashboard {
  total?: number;
  active?: number;
  inactive?: number;
  jobStats?: IJobStats;
}

export interface IJobStats {
  total?: number;
  scheduled?: number;
  enqueued?: number;
  processing?: number;
  failed?: number;
  succeeded?: number;
  allTimeSucceeded?: number;
  deleted?: number;
  recurringJobs?: number;
  backgroundJobServers?: number;
}

export interface IActiveSearch {
  threadId?: string;
  jobId?: string;
  jobName?: string;
  state?: string;
}

export interface IActive {
  id?: string;
  version?: string | number;
  jobSignature?: string;
  jobName?: string;
  labels?: string[];
  jobDetails?: IJobDetails;
  jobHistory?: IJobHistory[];
  jobStates?: IJobHistory[];
  metadata?: Record<string, ILogLine | undefined>;
  recurringJobId?: string;
  nextRun?: string;
  state?: string;
  createdAt?: string;
  scheduledTime?: string;
  stt?: number;
}

export interface IJobDetails {
  className?: string;
  methodName?: string;
  jobParameters?: IJobParameters[];
  cacheable?: boolean;
  recurringJobId?: string;
  jobParameterTypes?: string[];
  jobParameterValues?: string[];
}

export interface IJobParameters {
  className?: string;
  actualClassName?: string;
  object?: string;
  notDeserializable?: boolean;
}

export interface IJobHistory {
  state?: string;
  name?: string;
  createdAt?: string;
  enqueuedAt?: string;
  scheduledAt?: string;
  recurringJobId?: string;
  reason?: string;
  serverId?: string;
  serverName?: string;
  updatedAt?: string;
  latencyDuration?: string | number;
  processDuration?: string | number;
  detail?: Record<string, ILogLine | undefined>;
  message?: string;
  exceptionType?: string;
  exceptionMessage?: string;
  exceptionCauseType?: string;
  exceptionCauseMessage?: string;
  stackTrace?: string;
  doNotRetry?: string | boolean;
  exception?: unknown;
}

export interface ILogLine {
  logLines?: ILogLineArray[];
}

export interface ILogLineArray {
  level?: 'INFO' | 'WARN' | 'ERROR';
  logInstant: string;
  logMessage?: string;
}

export interface IProcess {
  id: string;
  name: string;
  code?: string;
  type?: 'APP' | 'GROUP' | 'THREAD';
  status?: number | string;
  parentId?: string;
  groupId?: string;
  appId?: string;
  serviceHost?: string;
  nextRun?: string;
  children?: IProcess[];
  level?: number;
}

export interface ISchedulingEntity {
  threadId: string;
  when: string;
  url?: string;
}

export interface IAddHostRequest {
  name: string;
  code?: string;
  status: number;
  serviceHost: string;
}

export interface IColumnConfig {
  field: string;
  label: string;
  visible: boolean;
  pinned?: 'left' | 'right' | null;
  width?: string;
  sortable?: boolean;
}
