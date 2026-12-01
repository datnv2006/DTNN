import { Validators } from '@angular/forms';
import { DynamicFormItem, DynamicFieldTypes } from '../../../repo-primeng-wrapper-component/src/app/components/dynamic-form/dynamic-form.types';

/**
 * EXAMPLE 4: All Available Field Types
 * 
 * This example demonstrates ALL supported field types
 * with their specific configurations and use cases.
 * 
 * Use this as a reference for available options.
 */

export const ALL_FIELD_TYPES_FORM: DynamicFormItem[] = [
  /**
   * ==================== TEXT FIELDS ====================
   */
  {
    key: 'textInput',
    type: DynamicFieldTypes.TEXT,
    label: 'Text Input',
    placeholder: 'Enter text',
    hint: 'Standard single-line text input',
    order: 1,
          props: {}

  },

  {
    key: 'emailInput',
    type: DynamicFieldTypes.TEXT,
    label: 'Email Input (Text with Email Validator)',
    placeholder: 'email@example.com',
    validators: [Validators.email],
    hint: 'Text field with email validation',
    order: 2,
          props: {}

  },

  /**
   * PASSWORD FIELD
   * Special text field with:
   * - Hidden characters (dots/asterisks)
   * - Show/hide toggle button
   * - Secure input mode
   */
  {
    key: 'password',
    type: DynamicFieldTypes.PASSWORD,
    label: 'Password',
    placeholder: 'Enter password',
    isRequired: true,
    validators: [Validators.minLength(8)],
    hint: 'Password with visibility toggle',
    order: 3,
          props: {}

  },

  /**
   * NUMBER FIELD
   * Numeric input with:
   * - Number validation
   * - Min/max constraints
   * - Increment/decrement controls
   */
//   {
//     key: 'age',
//     type: DynamicFieldTypes.NUMBER,
//     label: 'Age',
//     placeholder: '18',
//     validators: [
//       Validators.min(18),
//       Validators.max(100)
//     ],
//     hint: 'Number between 18 and 100',
//     order: 4,
//           props: {}

//   },

  /**
   * TEXTAREA FIELD
   * Multi-line text input:
   * - Configurable rows (height)
   * - Auto-resize option
   * - Character count
   */
  {
    key: 'description',
    type: DynamicFieldTypes.TEXTAREA,
    label: 'Description',
    placeholder: 'Enter detailed description...',
    validators: [Validators.maxLength(500)],
    props: {
      rows: 5,           // Initial height
      autoResize: true   // Grows with content
    },
    hint: 'Multi-line text (max 500 chars)',
    order: 5
  },

  /**
   * ==================== CHECKBOX & SWITCH ====================
   */

  /**
   * CHECKBOX FIELD
   * Boolean input (true/false):
   * - Checked/unchecked states
   * - Good for: agreements, opt-ins, yes/no questions
   */
  {
    key: 'agreeToTerms',
    type: DynamicFieldTypes.CHECKBOX,
    label: 'I agree to the Terms and Conditions',
    value: false,
    isRequired: true,
    validators: [Validators.requiredTrue], // Must be checked
    hint: 'Checkbox for boolean input',
    order: 6,
          props: {}

  },

  /**
   * SWITCH FIELD
   * Toggle switch (true/false):
   * - On/off toggle
   * - Good for: settings, enable/disable features
   * - More modern UI than checkbox
   */
  {
    key: 'notifications',
    type: DynamicFieldTypes.SWITCH,
    label: 'Enable Email Notifications',
    value: true, // Default: ON
    hint: 'Toggle switch for settings',
    order: 7,
          props: {}

  },

  /**
   * ==================== RADIO BUTTONS ====================
   */

  /**
   * RADIO FIELD
   * Single selection from multiple options:
   * - Only one option can be selected
   * - All options visible at once
   * - Good for: 2-5 mutually exclusive choices
   */
  {
    key: 'deliveryMethod',
    type: DynamicFieldTypes.RADIO,
    label: 'Delivery Method',
    options: [
      { label: 'Standard Shipping (5-7 days)', value: 'standard' },
      { label: 'Express Shipping (2-3 days)', value: 'express' },
      { label: 'Overnight (Next day)', value: 'overnight' }
    ],
    value: 'standard', // Default selection
    hint: 'Radio buttons for single choice',
    order: 8,
          props: {}

  },

  /**
   * ==================== SELECT/DROPDOWN ====================
   */

  /**
   * SELECT FIELD (Single)
   * Dropdown with single selection:
   * - Saves space (options hidden until opened)
   * - Good for: 5+ options
   * - Searchable/filterable
   */
  {
    key: 'country',
    type: DynamicFieldTypes.SELECT,
    label: 'Country',
    props: {
      placeholder: 'Select your country',
      options: [
        { label: 'United States', value: 'US' },
        { label: 'Canada', value: 'CA' },
        { label: 'United Kingdom', value: 'UK' },
        { label: 'Germany', value: 'DE' },
        { label: 'France', value: 'FR' }
      ],
      filter: true,      // Enable search/filter
      showClear: true    // Show X button to clear
    },
    hint: 'Single-select dropdown with search',
    order: 9
  },

  /**
   * MULTISELECT FIELD
   * Dropdown with multiple selections:
   * - Select multiple options
   * - Shows selected count/chips
   * - Good for: tags, categories, interests
   */
  {
    key: 'skills',
    type: DynamicFieldTypes.MULTISELECT,
    label: 'Skills',
    props: {
      placeholder: 'Select your skills',
      options: [
        { label: 'JavaScript', value: 'js' },
        { label: 'TypeScript', value: 'ts' },
        { label: 'Angular', value: 'angular' },
        { label: 'React', value: 'react' },
        { label: 'Vue', value: 'vue' },
        { label: 'Node.js', value: 'node' }
      ],
      filter: true,
      showClear: true,
      display: 'chip'    // Show selected as chips
    },
    hint: 'Multi-select dropdown (chips display)',
    order: 10
  },

  /**
   * ==================== DATE FIELDS ====================
   */

  /**
   * DATE FIELD (Single Date)
   * Date picker:
   * - Calendar popup
   * - Optional time selection
   * - Min/max date constraints
   * - Custom format
   */
  {
    key: 'birthDate',
    type: DynamicFieldTypes.DATE,
    label: 'Date of Birth',
    isRequired: true,
    props: {
      showTime: false,           // Date only (no time)
      dateFormat: 'dd/mm/yy',    // Display format
      maxDate: new Date(),        // Cannot select future dates
      yearNavigator: true,        // Year dropdown
      yearRange: '1950:2024'     // Available year range
    },
    hint: 'Single date picker',
    order: 11
  },

  /**
   * DATE WITH TIME
   */
  {
    key: 'appointmentTime',
    type: DynamicFieldTypes.DATE,
    label: 'Appointment Date & Time',
    props: {
      showTime: true,            // Include time selection
      dateFormat: 'dd/mm/yy',
      hourFormat: '24',          // 24-hour format
      minDate: new Date()        // Cannot select past dates
    },
    hint: 'Date picker with time',
    order: 12
  },

  /**
   * DATERANGE FIELD
   * Date range picker (start + end date):
   * - Select a period
   * - Returns array [startDate, endDate]
   * - Good for: bookings, reports, filters
   */
  {
    key: 'vacationDates',
    type: DynamicFieldTypes.DATE,
    label: 'Vacation Period',
    placeholder: 'Select date range',
    props: {
      selectionMode: 'range',    // Range selection mode
      showTime: false,
      dateFormat: 'dd/mm/yy',
      numberOfMonths: 2          // Show 2 months side-by-side
    },
    hint: 'Date range picker (start - end)',
    order: 13
  },

  /**
   * ==================== FILE UPLOAD ====================
   */

  /**
   * FILE FIELD (Single File)
   * File upload:
   * - File type restrictions
   * - Size limits
   * - Preview support
   */
  {
    key: 'resume',
    type: DynamicFieldTypes.FILE,
    label: 'Upload Resume',
    props: {
      accept: '.pdf,.doc,.docx',     // Allowed file types
      maxFileSize: 5242880,          // 5MB in bytes
      multiple: false                 // Single file only
    },
    hint: 'PDF or Word document (max 5MB)',
    order: 14
  },

  /**
   * FILE FIELD (Multiple Files)
   */
  {
    key: 'photos',
    type: DynamicFieldTypes.FILE,
    label: 'Upload Photos',
    props: {
      accept: 'image/*',             // Images only
      maxFileSize: 10485760,         // 10MB per file
      multiple: true                  // Multiple files allowed
    },
    hint: 'Multiple images (max 10MB each)',
    order: 15
  },

  /**
   * ==================== CUSTOM FIELD ====================
   */

  /**
   * CUSTOM FIELD
   * For special use cases:
   * - Provide your own template
   * - Full control over rendering
   * - Access to form control
   */
  {
    key: 'customField',
    type: DynamicFieldTypes.CUSTOM,
    label: 'Custom Component',
    // Provide custom template via formControlTemplate
    // See advanced examples for implementation
    hint: 'Custom field with your own template',
    order: 16,
          props: {}

  }
];

/**
 * ==================== FIELD TYPE SUMMARY ====================
 * 
 * TEXT        - Single-line text input
 * PASSWORD    - Hidden text with show/hide toggle
 * NUMBER      - Numeric input with validation
 * TEXTAREA    - Multi-line text input
 * CHECKBOX    - Boolean checkbox (agreements, opt-ins)
 * SWITCH      - Boolean toggle (settings, features)
 * RADIO       - Single choice from visible options
 * SELECT      - Single choice from dropdown
 * MULTISELECT - Multiple choices from dropdown
 * DATE        - Single date (with optional time)
 * FILE        - File upload (single or multiple)
 * CUSTOM      - Your own custom component
 * 
 * ==================== CHOOSING THE RIGHT FIELD ====================
 * 
 * For text:
 * - Short answer → TEXT
 * - Long answer → TEXTAREA
 * - Secret/password → PASSWORD
 * 
 * For numbers:
 * - Always use NUMBER (not TEXT)
 * 
 * For yes/no:
 * - Agreement/terms → CHECKBOX
 * - Settings/features → SWITCH
 * 
 * For choices:
 * - 2-5 options visible → RADIO
 * - 5+ options → SELECT
 * - Multiple selections → MULTISELECT
 * 
 * For dates:
 * - Single date → DATE
 * 
 * For files:
 * - Use FILE with appropriate props
 */
