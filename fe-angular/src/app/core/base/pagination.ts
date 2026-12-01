// Pagination interface to define pagination parameters
export interface Pagination {
  page: number;
  pageSize: number;
}

export class PaginationConstants {
  static readonly DEFAULT_PAGE = 1;
  static readonly DEFAULT_PAGE_SIZE = 10;
}

//  for event page change (internal use)
export type PaginateEvents = {
  page: number;
  rows: number;
};
