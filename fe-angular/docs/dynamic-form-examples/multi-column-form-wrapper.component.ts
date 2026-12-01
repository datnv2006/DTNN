import { Component, signal } from '@angular/core';
import { Validators } from '@angular/forms';
import { CommonModule } from '@angular/common';
import { CmmDynamicFormModule } from '../../../repo-primeng-wrapper-component/src/app/components/dynamic-form/dynamic-form.module';
import { DynamicFormItem, DynamicFieldTypes } from '../../../repo-primeng-wrapper-component/src/app/components/dynamic-form/dynamic-form.types';
import { LoginFormExample } from './00-login-form';

/**
 * Multi-Column Form Wrapper Component
 *
 * This component demonstrates lazy loading dropdowns in a dynamic form.
 * It uses signals to manage state and update the form configuration reactively.
 */
@Component({
  selector: 'app-multi-column-form-wrapper',
  standalone: true,
  imports: [CommonModule, CmmDynamicFormModule],
  template: `
    <div class="p-8 max-w-6xl mx-auto">
      <h1 class="text-3xl font-bold mb-8">
        Dynamic Form - Multi-Column with Lazy Loading
      </h1>

      <cmm-dynamic-form #df [config]="loginForm" />

      <div class="mt-6 flex gap-4">
        <button
          (click)="handleSubmit(df.form())"
          class="px-6 py-3 bg-blue-600 text-white rounded-lg hover:bg-blue-700 transition-colors font-medium"
        >
          Submit Form
        </button>

        <button
          (click)="handleReset(df.form())"
          class="px-6 py-3 bg-gray-600 text-white rounded-lg hover:bg-gray-700 transition-colors font-medium"
        >
          Reset Form
        </button>
      </div>

      @if (debugInfo()) {
      <div class="mt-6 p-4 bg-gray-100 rounded-lg">
        <h3 class="font-semibold mb-2">Debug Info:</h3>
        <pre class="text-xs">{{ debugInfo() }}</pre>
        <pre class="text-xs">{{
          df.form().get('countryLazy')?.touched &&
            df.form().get('countryLazy')?.invalid
        }}</pre>
        <pre class="text-xs">{{
          df.form().get('skillsLazy')?.touched &&
            df.form().get('skillsLazy')?.invalid
        }}</pre>
        <pre class="text-xs">{{
          df.form().get('countryLazy')?.errors | json
        }}</pre>
        <pre class="text-xs">{{
          df.form().get('skillsLazy')?.errors | json
        }}</pre>
      </div>
      }
    </div>
  `,
  styles: [
    `
      :host {
        display: block;
      }
    `,
  ],
})
export class MultiColumnFormWrapperComponent {
  loginForm = LoginFormExample
  debugInfo = signal<string>('');

  // Country dropdown state
  private countryItems = signal<any[]>(
    Array.from({ length: 20 }, (_, i) => ({
      label: `Country ${i + 1}`,
      value: `country-${i + 1}`,
      code: `C${String(i + 1).padStart(4, '0')}`,
    }))
  );

  // Skills dropdown state
  private skillItems = signal<any[]>(
    Array.from({ length: 15 }, (_, i) => ({
      label: `Skill ${i + 1}`,
      value: `skill-${i + 1}`,
      active: false,
    }))
  );

  // Form configuration with lazy loading
  formConfig = signal<DynamicFormItem[]>([
    // Account Information
    {
      key: 'username',
      type: DynamicFieldTypes.TEXT,
      label: 'Username',
      placeholder: 'Choose username',
      isRequired: true,
      group: 'account',
      groupLabel: 'Account Information',
      order: 1,
      classes: {
        wrapper: 'flex flex-col gap-2 flex-1',
        label: 'text-sm font-semibold text-gray-700',
        control:
          'w-full px-4 py-3 border border-gray-300 rounded-lg focus:ring-2 focus:ring-purple-500',
      },
      validators: [Validators.required],
      props: {},
    },
    {
      key: 'email',
      type: DynamicFieldTypes.TEXT,
      label: 'Email',
      placeholder: 'your@email.com',
      isRequired: true,
      validators: [Validators.email],
      group: 'account',
      order: 2,
      classes: {
        wrapper: 'flex flex-col gap-2 flex-1',
        label: 'text-sm font-semibold text-gray-700',
        control:
          'w-full px-4 py-3 border border-gray-300 rounded-lg focus:ring-2 focus:ring-purple-500',
      },
      props: {},
    },

    // Lazy Loading Dropdowns
    {
      key: 'countryLazy',
      type: DynamicFieldTypes.SELECT_LAZY,
      label: 'Country (Lazy Select)',
      group: 'lazyDropdowns',
      groupLabel: 'Lazy Loading Dropdowns',
      isRequired: true,
      order: 3,
      classes: {
        wrapper: 'flex flex-col gap-2 flex-1',
        label: 'text-sm font-semibold text-gray-700',
        control: 'w-full',
      },
      validators: [Validators.required],
      props: {
        items: this.countryItems(),
        totalItems: 1000,
        itemPerPage: 20,
        itemHeight: 40,
        placeholder: 'Select a country (1000 available - scroll to load)',
        filter: true,
        showClear: true,
        maxLengthFilter: 50,
        appendOnly: true,
        isLoading: false,

        handleLazyItemClick: (item: any) => {
          console.log('✅ Selected country:', item);
        },

        handleLazyFilter: (filterValue: string) => {
          console.log('🔍 Filter country:', filterValue);

          // Update signal with filtered results
          this.countryItems.set(
            Array.from({ length: 20 }, (_, i) => ({
              label: `${filterValue} Country ${i + 1}`,
              value: `filtered-${i + 1}`,
              code: `FC${i + 1}`,
            }))
          );

          // Update form config to trigger change detection
          this.updateFormConfig();
          this.debugInfo.set(
            `Filtered countries to: ${this.countryItems().length} items`
          );
        },

        handleLazyLoadMore: (event: any) => {
          const currentLength = this.countryItems().length;
          console.log('📥 Load more countries - Current:', currentLength);
          if (this.countryItems()?.length === 1000) {
            return; // No need to filter if all items are loaded and no filter applied
          }
          // Generate new items
          const newItems = Array.from({ length: 20 }, (_, i) => ({
            label: `Country ${currentLength + i + 1}`,
            value: `country-${currentLength + i + 1}`,
            code: `C${String(currentLength + i + 1).padStart(4, '0')}`,
          }));

          // Update signal by appending new items
          this.countryItems.update((items) => [...items, ...newItems]);

          // Update form config to trigger change detection
          this.updateFormConfig('countryLazy');
          this.debugInfo.set(
            `Loaded more! Total: ${this.countryItems().length}/1000`
          );
        },
      },
    },
    {
      key: 'skillsLazy',
      type: DynamicFieldTypes.MULTISELECT_LAZY,
      label: 'Skills (Lazy Multi-select)',
      group: 'lazyDropdowns',
      order: 4,
      isRequired: true,
      classes: {
        wrapper: 'flex flex-col gap-2 flex-1',
        label: 'text-sm font-semibold text-gray-700',
        control: 'w-full',
      },
      validators: [Validators.required],
      props: {
        items: this.skillItems(),
        totalItems: 500,
        itemPerPage: 15,
        itemHeight: 40,
        placeholder: 'Select skills (500 available - scroll to load)',
        filter: true,
        showCheckAll: false,
        checkAll: false,
        hasApplyLazyLoad: true,
        maxLength: 50,
        isLoading: false,

        handleCheckboxItemClick: (selectedItems: any[]) => {
          console.log('✅ Selected skills:', selectedItems?.length, 'items');
        },

        handleCheckAll: (checkAll: boolean) => {
          console.log('☑️ Check all skills:', checkAll);
        },

        handleCheckboxFilter: (filterValue: string) => {
          console.log('🔍 Filter skills:', filterValue);

          // Update signal with filtered results
          this.skillItems.set(
            Array.from({ length: 15 }, (_, i) => ({
              label: `${filterValue} Skill ${i + 1}`,
              value: `filtered-skill-${i + 1}`,
              active: false,
            }))
          );

          // Update form config to trigger change detection
          this.updateFormConfig('skillsLazy');
          this.debugInfo.set(
            `Filtered skills to: ${this.skillItems().length} items`
          );
        },

        handleLazyLoadMore: (event: any) => {
          const currentLength = this.skillItems().length;
          console.log('📥 Load more skills - Current:', currentLength);

          // Guard: Stop loading if all items are loaded
          if (this.skillItems()?.length >= 500) {
            console.log('⛔ All skills loaded!');
            return;
          }

          // Generate new items
          const newItems = Array.from({ length: 15 }, (_, i) => ({
            label: `Skill ${currentLength + i + 1}`,
            value: `skill-${currentLength + i + 1}`,
            active: false,
          }));

          // Update signal by appending new items
          this.skillItems.update((items) => [...items, ...newItems]);

          // Update form config to trigger change detection
          this.updateFormConfig('skillsLazy');
          this.debugInfo.set(
            `Loaded more! Total: ${this.skillItems().length}/500`
          );
        },
      },
    },

    // Additional fields...
    {
      key: 'comments',
      type: DynamicFieldTypes.TEXTAREA,
      label: 'Additional Comments',
      placeholder: 'Enter any additional information...',
      group: 'comments',
      groupLabel: 'Additional Information',
      order: 5,
      classes: {
        wrapper: 'flex flex-col gap-2 w-full',
        label: 'text-sm font-semibold text-gray-700',
        control:
          'w-full px-4 py-3 border border-gray-300 rounded-lg focus:ring-2 focus:ring-purple-500 min-h-[120px]',
      },
      props: {
        rows: 4,
        maxLength: 500,
      },
    },
  ]);

  /**
   * Update form config to trigger change detection
   * This is crucial for Angular to detect the updated items arrays
   */
  private updateFormConfig(keyChanged?: string) {
    const currentConfig = this.formConfig();

    // Find and update the country dropdown config
    let countryFieldIndex = currentConfig.findIndex(f => f.key === 'countryLazy');
    if (countryFieldIndex !== -1) {
      console.log("FIned");
      
      currentConfig[countryFieldIndex] = {
        ...currentConfig[countryFieldIndex],
        props: {
          ...currentConfig[countryFieldIndex].props,
          items: this.countryItems(),
        }
      };
    }
    
    // Find and update the skills dropdown config
    let skillsFieldIndex = currentConfig.findIndex(f => f.key === 'skillsLazy');
    if (skillsFieldIndex !== -1) {
      console.log("FIned");
      
      currentConfig[skillsFieldIndex] = {
        
        ...currentConfig[skillsFieldIndex],
        props: {
          ...currentConfig[skillsFieldIndex].props,
        items: this.skillItems(),
        }
      };
    }
    
    // Trigger change detection by creating new array reference
    this.formConfig.update(() => [...currentConfig]);
  }

  handleSubmit(form: any) {
    console.log('📋 Form submitted:', form.value);

    if (form.valid) {
      this.debugInfo.set(
        `Form is VALID\n${JSON.stringify(form.value, null, 2)}`
      );
    } else {
      form.markAllAsTouched();
      this.debugInfo.set('Form is INVALID - Please check all required fields');
    }
  }

  handleReset(form: any) {

    // Reset items to initial state
    this.countryItems.set(
      Array.from({ length: 20 }, (_, i) => ({
        label: `Country ${i + 1}`,
        value: `country-${i + 1}`,
        code: `C${String(i + 1).padStart(4, '0')}`,
      }))
    );

    this.skillItems.set(
      Array.from({ length: 15 }, (_, i) => ({
        label: `Skill ${i + 1}`,
        value: `skill-${i + 1}`,
        active: false,
      }))
    );
      form.reset();

    // this.updateFormConfig();
    this.debugInfo.set('Form reset to initial state');
  }
}
