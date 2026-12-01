import { Routes } from '@angular/router';

export const routes: Routes = [
    {
        path: 'table',
        loadComponent: () => import('./pages/table/table.component').then(m => m.TableComponent)
    },
    {
        path: 'dialog',
        loadComponent: () => import('./pages/dialog/dialog.component').then(m => m.DialogComponent)
    },
    {
        path: 'dynanmic-form',
        loadComponent: () => import('./pages/dynamic-form/dynamic-form.component').then(m => m.DynamicFormComponent)
    },
    {
        path: 'typography',
        loadComponent: () => import('./pages/typography/typography.component').then(m => m.TypographyComponent)
    },
     {
        path: 'charts',
        loadComponent: () => import('./pages/charts/charts.component').then(m => m.ChartsComponent)
    },
    {
        path: 'toast',
        loadComponent: () => import('./pages/toast-demo/toast-demo.component').then(m => m.ToastDemoComponent)
    },
    {
        path: '',
        redirectTo: '/table',
        pathMatch: 'full'
    }
];
