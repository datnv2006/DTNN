import { Injectable } from '@angular/core';
import { MinistryStore } from '../../shared/ministry.store';

/** Provider khai ở route `xuat-hang-bo-nganh` — không `providedIn: 'root'` (Rule §3). */
@Injectable()
export class MinistryExportStore extends MinistryStore {}
