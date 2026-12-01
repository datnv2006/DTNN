import { Component, signal } from '@angular/core';
import { PaginatorProps, TableProps, CDTNNPaginatorModule, CDTNNPaginatorState, CDTNNTableModule } from '@cdtnn-core/ui';

@Component({
  selector: 'app-table',
  imports: [CDTNNTableModule, CDTNNPaginatorModule],
  templateUrl: './table.component.html',
})
export class TableComponent {
  //  get currentPage + recordPerPage from paginator event to call api
  paginationConfig = signal<PaginatorProps>({
    totalRecords: 200,
    rowsPerPageOptions: [
      { label: '10 bản ghi', value: 10 },
      { label: '20 bản ghi', value: 20 },
      { label: '50 bản ghi', value: 50 },
      { label: '100 bản ghi', value: 100 },
    ],
    currentPage: 1,
    recordPerPage: 10,
  });

  handlePageChange(event: CDTNNPaginatorState) {
    console.log(event);
  }

  dataSources = signal(
    Array.from({ length: 20 }, (_, i) => ({
      id: i + 1,
      name: `Name ${i + 1}`,
      age: (crypto.getRandomValues(new Uint32Array(1))[0] % 60) + 18,
    }))
  );
  columns = signal([
    [
      {
        field: 'id',
        header: 'ID',
        index: 1,
        minWidth: '50px',
        maxWidth: '100px',
      },
      {
        field: 'name',
        header: 'Name',
        index: 2,
        minWidth: '150px',
        maxWidth: '300px',
      },
      {
        field: 'age',
        isShowSort: false,
        header: 'Age',
        index: 3,
        minWidth: '50px',
        maxWidth: '100px',
      },
    ],
  ]);
  tableProps = signal<TableProps>({
    isShowOrder: false,
    isShowCheckBox: true,
    isSortColumn: true,
    colOrderName: 'TT.',
    rowHover: true,
    scrollHeight: 'calc(100vh - 300px)',
    scrollable: true,
    showLoader: true,
    loading: false,
    styleClass: 'min-h-[200px]', // custom min height for table when loading data
  });
}
