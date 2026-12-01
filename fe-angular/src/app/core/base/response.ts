export interface BasePaginationResponse<T> {
  pageNo: number;
  elementPerPage: number;
  totalElements: number;
  totalPages: number;
  elementList: T;
}
