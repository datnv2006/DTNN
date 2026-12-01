import { Validators } from '@angular/forms';
import { DynamicFormItem, DynamicFieldTypes } from '@cdtnn-core/ui';

/**
 * EXAMPLE 3: Conditional Fields (Dynamic Visibility)
 * 
 * This example demonstrates:
 * - visibleWhen: Show/hide fields based on form values
 * - disabledWhen: Enable/disable fields based on conditions
 * - Reactive form behavior without manual code
 * 
 * Key Concepts:
 * - visibleWhen: Function that receives current form values
 * - disabledWhen: Function that receives current form values
 * - Both functions return boolean (true = visible/disabled)
 * - Automatically re-evaluated when form changes
 */

export const CONDITIONAL_FIELDS_FORM: DynamicFormItem[] = [
  /**
   * MASTER FIELD: Controls visibility of other fields
   * 
   * This checkbox determines if company-related fields appear
   */
  {
    key: 'isCompany',
    type: DynamicFieldTypes.CHECKBOX,
    label: 'I am registering on behalf of a company',
    value: false, // Default: not checked
    group: 'registration',
    groupLabel: 'Registration Type',
    order: 1,
    props: {},
    classes: {
      wrapper: 'mb-6 flex items-center gap-3 p-4 bg-green-50 rounded-lg border border-green-100 hover:bg-green-100 transition-colors duration-200',
      label: 'text-sm font-medium text-gray-700 cursor-pointer'
    }
  },

  /**
   * CONDITIONAL FIELD 1: Company Name
   * 
   * visibleWhen receives the ENTIRE form value object
   * The field only appears when isCompany is true
   * 
   * Pattern: visibleWhen: (formValue) => formValue.fieldName === condition
   */
  {
    key: 'companyName',
    type: DynamicFieldTypes.TEXT,
    label: 'Company Name',
    placeholder: 'ACME Corporation',
    isRequired: true,
    validators: [Validators.required],
    group: 'company',
    groupLabel: 'Company Information',
    
    // VISIBILITY CONDITION
    visibleWhen: (formValue) => {
      // formValue contains all current form values
      // This field only shows when isCompany checkbox is true
      return formValue.isCompany === true;
    },
    order: 2,
    props: {},
    classes: {
      wrapper: 'flex flex-col gap-2',
      label: 'text-sm font-semibold text-gray-700',
      control: 'w-full px-4 py-3 border border-gray-300 rounded-lg focus:ring-2 focus:ring-green-500 focus:border-transparent transition-all duration-200'
    }
  },

  /**
   * CONDITIONAL FIELD 2: Tax ID
   * 
   * Same condition - appears/disappears with company name
   */
  {
    key: 'taxId',
    type: DynamicFieldTypes.TEXT,
    label: 'Tax ID',
    placeholder: 'XX-XXXXXXX',
    validators: [Validators.pattern(/^\d{2}-\d{7}$/)],
    group: 'company',
    
    visibleWhen: (formValue) => formValue.isCompany === true,
    order: 3,
    props: {},
    classes: {
      wrapper: 'flex flex-col gap-2',
      label: 'text-sm font-semibold text-gray-700',
      control: 'w-full px-4 py-3 border border-gray-300 rounded-lg focus:ring-2 focus:ring-green-500 focus:border-transparent transition-all duration-200'
    }
  },

  /**
   * CONDITIONAL FIELD 3: Company Size
   * 
   * Another field in the same conditional block
   */
  {
    key: 'companySize',
    type: DynamicFieldTypes.SELECT,
    label: 'Company Size',
    group: 'company',
    visibleWhen: (formValue) => formValue.isCompany === true,
    order: 4,
    props: {
      options: [
        { label: '1-10 employees', value: 'small' },
        { label: '11-50 employees', value: 'medium' },
        { label: '51-200 employees', value: 'large' },
        { label: '200+ employees', value: 'enterprise' }
      ],
      placeholder: 'Select company size'
    },
    classes: {
      wrapper: 'flex flex-col gap-2',
      label: 'text-sm font-semibold text-gray-700',
      control: 'w-full'
    }
  },

  /**
   * NESTED CONDITIONS: Multiple levels
   * 
   * This field only shows when:
   * 1. User is registering as company (isCompany = true)
   * 2. AND company size is large or enterprise
   * 
   * Shows how to combine multiple conditions
   */
//   {
//     key: 'numberOfOffices',
//     type: DynamicFieldTypes.NUMBER,
//     label: 'Number of Offices',
//     placeholder: '5',
//     validators: [Validators.min(1)],
//     group: 'company',
//     
//     // COMPLEX CONDITION (multiple checks)
//     visibleWhen: (formValue) => {
//       const isCompany = formValue.isCompany === true;
//       const isLargeCompany = ['large', 'enterprise'].includes(formValue.companySize);
//       return isCompany && isLargeCompany;
//     },
//     order: 5,
//           props: {}

//   },

  /**
   * MASTER FIELD 2: Shipping preference
   */
  {
    key: 'sameAsBilling',
    type: DynamicFieldTypes.CHECKBOX,
    label: 'Shipping address same as billing address',
    value: false,
    group: 'shipping',
    groupLabel: 'Shipping Information',
    order: 6,
    props: {},
    classes: {
      wrapper: 'mb-6 flex items-center gap-3 p-4 bg-green-50 rounded-lg border border-green-100 hover:bg-green-100 transition-colors duration-200',
      label: 'text-sm font-medium text-gray-700 cursor-pointer'
    }
  },

  /**
   * DISABLED WHEN: Different from visibleWhen
   * 
   * Field is always visible but becomes disabled/readonly
   * Useful when you want to show the field but prevent editing
   * 
   * disabledWhen: Function that returns true when field should be disabled
   */
  {
    key: 'shippingAddress',
    type: DynamicFieldTypes.TEXT,
    label: 'Shipping Address',
    placeholder: '456 Oak Avenue',
    group: 'shipping',
    
    // DISABLED CONDITION
    disabledWhen: (formValue) => {
      // When checkbox is true, this field becomes read-only
      return formValue.sameAsBilling === true;
    },
    order: 7,
    props: {},
    classes: {
      wrapper: 'flex flex-col gap-2',
      label: 'text-sm font-semibold text-gray-700',
      control: 'w-full px-4 py-3 border border-gray-300 rounded-lg focus:ring-2 focus:ring-green-500 focus:border-transparent transition-all duration-200 disabled:bg-gray-100 disabled:cursor-not-allowed'
    }
  },

  {
    key: 'shippingCity',
    type: DynamicFieldTypes.TEXT,
    label: 'Shipping City',
    group: 'shipping',
    
    disabledWhen: (formValue) => formValue.sameAsBilling === true,
    order: 8,
    props: {},
    classes: {
      wrapper: 'flex flex-col gap-2',
      label: 'text-sm font-semibold text-gray-700',
      control: 'w-full px-4 py-3 border border-gray-300 rounded-lg focus:ring-2 focus:ring-green-500 focus:border-transparent transition-all duration-200 disabled:bg-gray-100 disabled:cursor-not-allowed'
    }
  },

  /**
   * CONDITION BASED ON SELECT VALUE
   * 
   * Shows different fields based on dropdown selection
   */
  {
    key: 'accountType',
    type: DynamicFieldTypes.SELECT,
    label: 'Account Type',
    value: 'personal',
    group: 'account',
    groupLabel: 'Account Settings',
    order: 9,
    props: {
      options: [
        { label: 'Personal', value: 'personal' },
        { label: 'Business', value: 'business' },
        { label: 'Non-Profit', value: 'nonprofit' }
      ],
      placeholder: 'Select account type'
    },
    classes: {
      wrapper: 'flex flex-col gap-2',
      label: 'text-sm font-semibold text-gray-700',
      control: 'w-full'
    }
  },

  /**
   * CONDITIONAL ON SELECT: Personal fields
   */
  {
    key: 'socialSecurity',
    type: DynamicFieldTypes.TEXT,
    label: 'Social Security Number',
    placeholder: 'XXX-XX-XXXX',
    group: 'account',
    
    visibleWhen: (formValue) => formValue.accountType === 'personal',
    order: 10,
    props: {},
    classes: {
      wrapper: 'flex flex-col gap-2',
      label: 'text-sm font-semibold text-gray-700',
      control: 'w-full px-4 py-3 border border-gray-300 rounded-lg focus:ring-2 focus:ring-green-500 focus:border-transparent transition-all duration-200'
    }
  },

  /**
   * CONDITIONAL ON SELECT: Business fields
   */
  {
    key: 'ein',
    type: DynamicFieldTypes.TEXT,
    label: 'EIN (Employer Identification Number)',
    placeholder: 'XX-XXXXXXX',
    group: 'account',
    
    visibleWhen: (formValue) => formValue.accountType === 'business',
    order: 11,
    props: {},
    classes: {
      wrapper: 'flex flex-col gap-2',
      label: 'text-sm font-semibold text-gray-700',
      control: 'w-full px-4 py-3 border border-gray-300 rounded-lg focus:ring-2 focus:ring-green-500 focus:border-transparent transition-all duration-200'
    }
  },

  /**
   * CONDITIONAL ON SELECT: Non-profit fields
   */
  {
    key: 'charityNumber',
    type: DynamicFieldTypes.TEXT,
    label: 'Charity Registration Number',
    group: 'account',
    
    visibleWhen: (formValue) => formValue.accountType === 'nonprofit',
    order: 12,
    props: {},
    classes: {
      wrapper: 'flex flex-col gap-2',
      label: 'text-sm font-semibold text-gray-700',
      control: 'w-full px-4 py-3 border border-gray-300 rounded-lg focus:ring-2 focus:ring-green-500 focus:border-transparent transition-all duration-200'
    }
  }
];

/**
 * HOW CONDITIONAL LOGIC WORKS:
 * 
 * 1. User interacts with form (checks checkbox, selects option)
 * 2. Form value changes
 * 3. Facade automatically re-evaluates all visibleWhen/disabledWhen functions
 * 4. Fields show/hide or enable/disable automatically
 * 5. No manual code needed!
 * 
 * BENEFITS:
 * - Declarative: Just describe the condition
 * - Reactive: Automatically updates
 * - Clean: No template logic
 * - Testable: Pure functions
 * 
 * TIPS:
 * - Keep conditions simple and readable
 * - Use descriptive variable names in conditions
 * - Consider creating helper functions for complex conditions
 * - Test edge cases (undefined values, null, etc.)
 * 
 * EXAMPLE HELPER FUNCTION:
 * 
 * const isLargeCompany = (formValue: any) => {
 *   return formValue.isCompany && ['large', 'enterprise'].includes(formValue.companySize);
 * };
 * 
 * Then use in config:
 * visibleWhen: isLargeCompany
 */
