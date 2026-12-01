import { Injectable } from '@angular/core';
import { MinistryStore } from '../../shared/ministry.store';

/** Provider khai ở route `nhap-hang-bo-nganh` — không `providedIn: 'root'` (Rule §3). */
@Injectable()
export class MinistryImportStore extends MinistryStore {}
