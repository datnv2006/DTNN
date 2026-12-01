import {
  AbstractControl,
  ValidationErrors,
  ValidatorFn,
  Validators,
} from '@angular/forms';
import { DynamicFormItem, DynamicFieldTypes } from '../../../repo-primeng-wrapper-component/src/app/components/dynamic-form/dynamic-form.types';

/**
 * EXAMPLE 6: Group-Level Validation
 *
 * This example demonstrates:
 * - validatorsGroup: Validators that run on the entire form
 * - asyncValidatorsGroup: Async validators for the entire form
 * - Cross-field validation at form level
 * - Complex business rules validation
 *
 * Group validators are applied to the FormGroup itself, allowing you to
 * validate relationships between multiple fields.
 */

/**
 * ==================== GROUP VALIDATORS ====================
 *
 * These validators run on the entire form, not individual fields.
 */

/**
 * Group Validator: Start Date Before End Date
 *
 * Validates that startDate is before endDate at the form level.
 * This is a form-level validator that checks two fields together.
 */
function dateRangeValidator(): ValidatorFn {
  return (formGroup: AbstractControl): ValidationErrors | null => {
    const startDate = formGroup.get('startDate')?.value;
    const endDate = formGroup.get('endDate')?.value;

    if (!startDate || !endDate) {
      return null; // Don't validate if either date is missing
    }

    const start = new Date(startDate);
    const end = new Date(endDate);

    if (start >= end) {
      return {
        dateRange: {
          message: 'Start date must be before end date',
        },
      };
    }

    return null;
  };
}

/**
 * Group Validator: At Least One Contact Method
 *
 * Ensures user provides at least one way to contact them.
 */
function atLeastOneContactValidator(): ValidatorFn {
  return (formGroup: AbstractControl): ValidationErrors | null => {
    const email = formGroup.get('email')?.value;
    const phone = formGroup.get('phone')?.value;
    const alternateEmail = formGroup.get('alternateEmail')?.value;

    const hasContact = email || phone || alternateEmail;

    if (!hasContact) {
      return {
        atLeastOneContact: {
          message: 'Please provide at least one contact method',
        },
      };
    }

    return null;
  };
}

/**
 * Group Validator: Password Confirmation
 *
 * Validates that password and confirmPassword match.
 * This is done at form level to mark both fields as invalid.
 */
function passwordMatchValidator(): ValidatorFn {
  return (formGroup: AbstractControl): ValidationErrors | null => {
    const password = formGroup.get('password')?.value;
    const confirmPassword = formGroup.get('confirmPassword')?.value;

    if (!password || !confirmPassword) {
      return null;
    }

    if (password !== confirmPassword) {
      // Mark confirm password field with error
      const confirmControl = formGroup.get('confirmPassword');
      confirmControl?.setErrors({ ...confirmControl.errors, passwordMismatch: true });
      
      return {
        passwordMatch: {
          message: 'Passwords do not match',
        },
      };
    } else {
      // Clear the error if passwords match
      const confirmControl = formGroup.get('confirmPassword');
      if (confirmControl?.hasError('passwordMismatch')) {
        const errors = { ...confirmControl.errors };
        delete errors['passwordMismatch'];
        confirmControl?.setErrors(Object.keys(errors).length ? errors : null);
      }
    }

    return null;
  };
}

/**
 * Group Validator: Budget Range
 *
 * Validates that minBudget < maxBudget and both are reasonable values.
 */
function budgetRangeValidator(): ValidatorFn {
  return (formGroup: AbstractControl): ValidationErrors | null => {
    const minBudget = formGroup.get('minBudget')?.value;
    const maxBudget = formGroup.get('maxBudget')?.value;

    if (!minBudget || !maxBudget) {
      return null;
    }

    const errors: ValidationErrors = {};

    if (minBudget >= maxBudget) {
      errors['budgetRange'] = {
        message: 'Minimum budget must be less than maximum budget',
      };
    }

    if (maxBudget - minBudget < 1000) {
      errors['budgetSpread'] = {
        message: 'Budget range should be at least $1,000',
      };
    }

    return Object.keys(errors).length > 0 ? errors : null;
  };
}

/**
 * ==================== ASYNC GROUP VALIDATOR ====================
 *
 * Example of async validation at form level
 */

/**
 * Async Group Validator: Check Project Availability
 *
 * Simulates checking if a project with this name and owner already exists.
 */
function checkProjectAvailability(): ValidatorFn {
  return (formGroup: AbstractControl): ValidationErrors | null => {
    const projectName = formGroup.get('projectName')?.value;
    const ownerEmail = formGroup.get('ownerEmail')?.value;

    if (!projectName || !ownerEmail) {
      return null;
    }

    // This would be an async validator in real use
    // For demo purposes, we'll do sync validation
    const exists = projectName.toLowerCase() === 'existing-project' && 
                   ownerEmail === 'owner@example.com';

    if (exists) {
      return {
        projectExists: {
          message: 'A project with this name already exists for this owner',
        },
      };
    }

    return null;
  };
}

/**
 * ==================== FORM CONFIGURATION ====================
 */

/**
 * Example 1: Date Range Form with Group Validation
 */
export const DATE_RANGE_FORM: DynamicFormItem[] = [
  {
    key: 'startDate',
    type: DynamicFieldTypes.DATE,
    label: 'Start Date',
    isRequired: true,
    validators: [Validators.required],
    props: {},
  },
  {
    key: 'endDate',
    type: DynamicFieldTypes.DATE,
    label: 'End Date',
    isRequired: true,
    validators: [Validators.required],
    props: {},
  },
  {
    key: 'description',
    type: DynamicFieldTypes.TEXTAREA,
    label: 'Description',
    props: {},
    
    /**
     * GROUP-LEVEL VALIDATORS
     * 
     * These validators are applied to the entire FormGroup.
     * They can access all form values and validate relationships.
     */
    validatorsGroup: [dateRangeValidator()],
  },
];

/**
 * Example 2: Contact Information with Multiple Options
 */
export const CONTACT_FORM_WITH_GROUP_VALIDATION: DynamicFormItem[] = [
  {
    key: 'name',
    type: DynamicFieldTypes.TEXT,
    label: 'Full Name',
    isRequired: true,
    validators: [Validators.required],
    props: {},
  },
  {
    key: 'email',
    type: DynamicFieldTypes.TEXT,
    label: 'Primary Email',
    placeholder: 'your@email.com',
    validators: [Validators.email],
    props: {},
  },
  {
    key: 'alternateEmail',
    type: DynamicFieldTypes.TEXT,
    label: 'Alternate Email',
    placeholder: 'alternate@email.com',
    validators: [Validators.email],
    props: {},
  },
  {
    key: 'phone',
    type: DynamicFieldTypes.TEXT,
    label: 'Phone Number',
    placeholder: '555-123-4567',
    props: {},
  },
  {
    key: 'notes',
    type: DynamicFieldTypes.TEXTAREA,
    label: 'Additional Notes',
    props: {},
    
    /**
     * GROUP VALIDATOR: At least one contact method required
     */
    validatorsGroup: [atLeastOneContactValidator()],
  },
];

/**
 * Example 3: Registration Form with Password Matching
 */
export const REGISTRATION_FORM_WITH_PASSWORD_MATCH: DynamicFormItem[] = [
  {
    key: 'username',
    type: DynamicFieldTypes.TEXT,
    label: 'Username',
    isRequired: true,
    validators: [Validators.required, Validators.minLength(3)],
    props: {},
  },
  {
    key: 'email',
    type: DynamicFieldTypes.TEXT,
    label: 'Email',
    isRequired: true,
    validators: [Validators.required, Validators.email],
    props: {},
  },
  {
    key: 'password',
    type: DynamicFieldTypes.PASSWORD,
    label: 'Password',
    isRequired: true,
    validators: [Validators.required, Validators.minLength(8)],
    props: {},
  },
  {
    key: 'confirmPassword',
    type: DynamicFieldTypes.PASSWORD,
    label: 'Confirm Password',
    isRequired: true,
    validators: [Validators.required],
    props: {},
  },
  {
    key: 'acceptTerms',
    type: DynamicFieldTypes.CHECKBOX,
    label: 'I accept the terms and conditions',
    isRequired: true,
    validators: [Validators.requiredTrue],
    props: {},
    
    /**
     * GROUP VALIDATOR: Password match validation
     */
    validatorsGroup: [passwordMatchValidator()],
  },
];

/**
 * Example 4: Budget Range Form
 */
export const BUDGET_FORM: DynamicFormItem[] = [
  {
    key: 'projectName',
    type: DynamicFieldTypes.TEXT,
    label: 'Project Name',
    isRequired: true,
    validators: [Validators.required],
    props: {},
  },
  {
    key: 'minBudget',
    type: DynamicFieldTypes.TEXT, // Use NUMBER in real app
    label: 'Minimum Budget ($)',
    isRequired: true,
    validators: [Validators.required],
    props: {},
  },
  {
    key: 'maxBudget',
    type: DynamicFieldTypes.TEXT, // Use NUMBER in real app
    label: 'Maximum Budget ($)',
    isRequired: true,
    validators: [Validators.required],
    props: {},
  },
  {
    key: 'currency',
    type: DynamicFieldTypes.SELECT,
    label: 'Currency',
    options: [
      { label: 'US Dollar (USD)', value: 'USD' },
      { label: 'Euro (EUR)', value: 'EUR' },
      { label: 'British Pound (GBP)', value: 'GBP' },
    ],
    value: 'USD',
    props: {},
    
    /**
     * GROUP VALIDATOR: Budget range validation
     */
    validatorsGroup: [budgetRangeValidator()],
  },
];

/**
 * Example 5: Multiple Group Validators
 */
export const COMPLEX_FORM_WITH_MULTIPLE_GROUP_VALIDATORS: DynamicFormItem[] = [
  {
    key: 'projectName',
    type: DynamicFieldTypes.TEXT,
    label: 'Project Name',
    isRequired: true,
    validators: [Validators.required],
    group: 'project',
    groupLabel: 'Project Information',
    props: {},
  },
  {
    key: 'ownerEmail',
    type: DynamicFieldTypes.TEXT,
    label: 'Owner Email',
    isRequired: true,
    validators: [Validators.required, Validators.email],
    group: 'project',
    props: {},
  },
  {
    key: 'startDate',
    type: DynamicFieldTypes.DATE,
    label: 'Start Date',
    isRequired: true,
    validators: [Validators.required],
    group: 'dates',
    groupLabel: 'Project Timeline',
    props: {},
  },
  {
    key: 'endDate',
    type: DynamicFieldTypes.DATE,
    label: 'End Date',
    isRequired: true,
    validators: [Validators.required],
    group: 'dates',
    props: {},
  },
  {
    key: 'minBudget',
    type: DynamicFieldTypes.TEXT,
    label: 'Min Budget',
    isRequired: true,
    validators: [Validators.required],
    group: 'budget',
    groupLabel: 'Budget Range',
    props: {},
  },
  {
    key: 'maxBudget',
    type: DynamicFieldTypes.TEXT,
    label: 'Max Budget',
    isRequired: true,
    validators: [Validators.required],
    group: 'budget',
    props: {},
  },
  {
    key: 'description',
    type: DynamicFieldTypes.TEXTAREA,
    label: 'Project Description',
    props: {},
    
    /**
     * MULTIPLE GROUP VALIDATORS
     * 
     * You can apply multiple validators to validate different aspects
     * of the form at the group level.
     */
    validatorsGroup: [
      dateRangeValidator(),          // Validates startDate < endDate
      budgetRangeValidator(),        // Validates minBudget < maxBudget
      checkProjectAvailability(),    // Validates project uniqueness
    ],
  },
];

/**
 * ==================== HOW TO USE ====================
 *
 * In your component:
 *
 * ```typescript
 * import { DATE_RANGE_FORM } from './examples/06-group-validation';
 *
 * @Component({
 *   template: `
 *     <cmm-dynamic-form 
 *       #dynamicForm
 *       [config]="formConfig()" 
 *     />
 *     
 *     <!-- Show form-level errors -->
 *     <div *ngIf="dynamicForm.form.errors" class="error">
 *       <div *ngFor="let error of dynamicForm.form.errors | keyvalue">
 *         {{ error.value.message }}
 *       </div>
 *     </div>
 *
 *     <button (click)="onSubmit()" [disabled]="!dynamicForm.form.valid">
 *       Submit
 *     </button>
 *   `
 * })
 * export class MyComponent {
 *   formConfig = signal(DATE_RANGE_FORM);
 *
 *   onSubmit() {
 *     if (this.dynamicForm.form.valid) {
 *       console.log(this.dynamicForm.form.value);
 *     }
 *   }
 * }
 * ```
 */

/**
 * ==================== KEY DIFFERENCES ====================
 *
 * FIELD-LEVEL VALIDATORS (validators):
 * - Applied to individual FormControls
 * - Validate single field values
 * - Examples: required, email, minLength
 *
 * GROUP-LEVEL VALIDATORS (validatorsGroup):
 * - Applied to the entire FormGroup
 * - Can access all form fields
 * - Validate relationships between fields
 * - Examples: password match, date range, at least one required
 *
 * PLACEMENT:
 * - Add validatorsGroup to ANY field in your config array
 * - The validator will be applied to the entire form
 * - Multiple fields can have validatorsGroup (they'll all be collected)
 *
 * ASYNC VALIDATORS:
 * - asyncValidatorsGroup: Same as validatorsGroup but async
 * - Useful for server-side validation
 * - Example: Check if username/email combination exists
 */
