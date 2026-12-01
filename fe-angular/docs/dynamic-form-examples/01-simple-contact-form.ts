import { Validators } from '@angular/forms';
import { DynamicFormItem, DynamicFieldTypes } from '../../../repo-primeng-wrapper-component/src/app/components/dynamic-form/dynamic-form.types';

/**
 * EXAMPLE 1: Simple Contact Form
 * 
 * This example demonstrates:
 * - Basic field types (text, textarea, select, checkbox)
 * - Required field validation
 * - Email validation
 * - Simple layout (single column)
 * 
 * Use this as a starting point to understand the Dynamic Form structure.
 */

export const SIMPLE_CONTACT_FORM: DynamicFormItem[] = [
  /**
   * TEXT FIELD
   * 
   * Basic text input with:
   * - key: unique identifier for the form control
   * - type: field type from DynamicFieldTypes
   * - label: displayed above the field
   * - placeholder: hint text inside the field
   * - isRequired: adds required validator and visual indicator
   */
  {
    key: 'name',
    type: DynamicFieldTypes.TEXT,
    label: 'Your Name',
    placeholder: 'John Doe',
    isRequired: true,
    order: 1, // Controls display order (lower numbers appear first)
    props: {},
    classes: {
      wrapper: 'mb-6 flex-1',
      label: 'block text-sm font-semibold text-gray-700 mb-2',
      control: 'w-full px-4 py-3 border border-gray-300 rounded-lg focus:ring-2 focus:ring-blue-500 focus:border-transparent transition-all duration-200'
    }
  },

  /**
   * EMAIL FIELD WITH CUSTOM VALIDATOR
   * 
   * Text field with email validation:
   * - validators: array of Angular validators
   * - Validators.email checks for valid email format
   * - Multiple validators can be combined
   */
  {
    key: 'email',
    type: DynamicFieldTypes.TEXT,
    label: 'Email Address',
    placeholder: 'john@example.com',
    isRequired: true,
    validators: [Validators.email], // Validates email format
    order: 2,
    props: {},
    classes: {
      wrapper: 'mb-6 flex-1',
      label: 'block text-sm font-semibold text-gray-700 mb-2',
      control: 'w-full px-4 py-3 border border-gray-300 rounded-lg focus:ring-2 focus:ring-blue-500 focus:border-transparent transition-all duration-200'
    }
  },

  /**
   * SELECT/DROPDOWN FIELD
   * 
   * Dropdown with predefined options:
   * - options: array of { label, value } objects
   * - label: what user sees
   * - value: what gets stored in form
   */
  {
    key: 'subject',
    type: DynamicFieldTypes.SELECT,
    label: 'Subject',
    isRequired: true,
    order: 3,
    props: {
      placeholder: 'Please select a subject',
      options: [
        { label: 'General Inquiry', value: 'general' },
        { label: 'Technical Support', value: 'support' },
        { label: 'Sales Question', value: 'sales' },
        { label: 'Feedback', value: 'feedback' }
      ],
      styleClass: 'w-full'
    },
    classes: {
      wrapper: 'mb-6 flex-1',
      label: 'block text-sm font-semibold text-gray-700 mb-2',
      control: 'w-full'
    }
  },

  /**
   * TEXTAREA FIELD
   * 
   * Multi-line text input:
   * - props: field-specific configuration
   * - rows: number of visible text lines
   * - maxLength validator limits character count
   */
  {
    key: 'message',
    type: DynamicFieldTypes.TEXTAREA,
    label: 'Message',
    placeholder: 'Type your message here...',
    isRequired: true,
    validators: [Validators.maxLength(500)],
    props: {
      rows: 5 // Height of textarea
    },
    hint: 'Maximum 500 characters', // Help text shown below field
    order: 4,
    classes: {
      wrapper: 'mb-6 flex-1 w-full',
      label: 'block text-sm font-semibold text-gray-700 mb-2',
      control: 'w-full px-4 py-3 border border-gray-300 rounded-lg focus:ring-2 focus:ring-blue-500 focus:border-transparent transition-all duration-200 resize-none'
    }
  },

  /**
   * CHECKBOX FIELD
   * 
   * Boolean checkbox:
   * - value: default/initial value
   * - false by default (user must check to opt-in)
   */
  {
    key: 'subscribe',
    type: DynamicFieldTypes.CHECKBOX,
    label: 'Subscribe to our newsletter',
    value: false, // Initial value
    order: 5,
    props: {},
    classes: {
      wrapper: 'mb-6 flex flex-1 w-full justify-between items-center gap-3 p-4 bg-blue-50 rounded-lg border border-blue-100 hover:bg-blue-100 transition-colors duration-200',
      label: 'text-sm font-medium text-gray-700 cursor-pointer'
    }
  }
];

/**
 * HOW TO USE THIS CONFIG:
 * 
 * In your component:
 * 
 * @Component({
 *   template: `
 *     <cmm-dynamic-form [config]="formConfig" />
 *   `
 * })
 * export class ContactFormComponent {
 *   formConfig = signal(SIMPLE_CONTACT_FORM);
 * }
 * 
 * The form will automatically:
 * 1. Create FormControls for each field
 * 2. Apply validators
 * 3. Render appropriate input components
 * 4. Show validation errors
 * 5. Handle user input
 */
