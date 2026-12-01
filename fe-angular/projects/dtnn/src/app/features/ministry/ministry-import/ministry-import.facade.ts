import { inject, Injectable } from '@angular/core';
import { MinistryFacadeBase } from '../shared/ministry.facade';
import { MINISTRY_IMPORT_CONFIG } from './constants/ministry-import.const';
import { MinistryImportService } from './services/ministry-import.service';
import { MinistryImportStore } from './store/ministry-import.store';

@Injectable()
export class MinistryImportFacade extends MinistryFacadeBase {
  constructor() {
    super(inject(MinistryImportService), inject(MinistryImportStore), MINISTRY_IMPORT_CONFIG);
  }
}
