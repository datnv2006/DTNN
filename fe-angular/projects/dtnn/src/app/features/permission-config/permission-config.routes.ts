import type { Routes } from '@angular/router';
import { PermissionAssignmentFacade } from './permission-assignment.facade';
import { PermissionRuleFacade } from './permission-rule.facade';
import { PermissionAssignmentService } from './services/permission-assignment.service';
import { PermissionRuleService } from './services/permission-rule.service';
import { PermissionAssignmentStore } from './store/permission-assignment.store';
import { PermissionRuleStore } from './store/permission-rule.store';

export const PERMISSION_CONFIG_ROUTES: Routes = [
  {
    path: 'rule',
    loadComponent: () =>
      import('./pages/rule-list/rule-list.component').then((m) => m.PermissionRuleListComponent),
    providers: [PermissionRuleStore, PermissionRuleFacade, PermissionRuleService],
  },
  {
    path: 'assignment',
    loadComponent: () =>
      import('./pages/assignment-list/assignment-list.component').then((m) => m.PermissionAssignmentListComponent),
    providers: [PermissionAssignmentStore, PermissionAssignmentFacade, PermissionAssignmentService],
  },
  {
    path: '',
    redirectTo: 'rule',
    pathMatch: 'full',
  },
];
