import { inject, Injectable } from '@angular/core';
import { MinistryFacadeBase } from '../shared/ministry.facade';
import { MINISTRY_EXPORT_CONFIG } from './constants/ministry-export.const';
import { MinistryExportService } from './services/ministry-export.service';
import { MinistryExportStore } from './store/ministry-export.store';

@Injectable()
export class MinistryExportFacade extends MinistryFacadeBase {
  constructor() {
    super(inject(MinistryExportService), inject(MinistryExportStore), MINISTRY_EXPORT_CONFIG);
  }
}
