import {
  AbstractControl,
  ValidationErrors,
  ValidatorFn,
  Validators,
} from '@angular/forms';
import { DynamicFormItem, DynamicFieldTypes } from '../../../repo-primeng-wrapper-component/src/app/components/dynamic-form/dynamic-form.types';

/**
 * EXAMPLE 5: Validation Patterns
 *
 * This example demonstrates:
 * - Built-in validators
 * - Custom validators
 * - Async validators
 * - Cross-field validation
 * - Pattern validation (regex)
 * - Conditional validation
 *
 * Learn how to validate user input effectively.
 */

/**
 * ==================== CUSTOM VALIDATORS ====================
 *
 * Create reusable validation functions
 */

/**
 * Custom Validator: Match Password
 *
 * Validates that two password fields match.
 * Used for password confirmation.
 *
 * @param passwordFieldKey - The key of the password field to match
 * @returns ValidatorFn
 */
function matchPasswordValidator(passwordFieldKey: string): ValidatorFn {
  return (control: AbstractControl): ValidationErrors | null => {
    // Get the password field value from parent form
    const password = control.parent?.get(passwordFieldKey)?.value;
    const confirmPassword = control.value;

    // If passwords don't match, return error
    if (password && confirmPassword && password !== confirmPassword) {
      return { passwordMismatch: true };
    }

    return null; // Valid
  };
}

/**
 * Custom Validator: Phone Number
 *
 * Validates phone number format
 * Accepts: +1 (555) 123-4567 or 555-123-4567
 */
function phoneValidator(): ValidatorFn {
  return (control: AbstractControl): ValidationErrors | null => {
    if (!control.value) return null; // Allow empty (use required separately)

    const phoneRegex = /^(\+\d{1,3}\s?)?\(?\d{3}\)?[\s.-]?\d{3}[\s.-]?\d{4}$/;
    const valid = phoneRegex.test(control.value);

    return valid ? null : { invalidPhone: true };
  };
}

/**
 * Custom Validator: Strong Password
 *
 * Validates password strength:
 * - Minimum 8 characters
 * - At least one uppercase letter
 * - At least one lowercase letter
 * - At least one number
 * - At least one special character
 */
function strongPasswordValidator(): ValidatorFn {
  return (control: AbstractControl): ValidationErrors | null => {
    if (!control.value) return null;

    const password = control.value;
    const errors: ValidationErrors = {};

    if (password.length < 8) {
      errors['minLength'] = true;
    }
    if (!/[A-Z]/.test(password)) {
      errors['requiresUppercase'] = true;
    }
    if (!/[a-z]/.test(password)) {
      errors['requiresLowercase'] = true;
    }
    if (!/\d/.test(password)) {
      errors['requiresNumber'] = true;
    }
    if (!/[!@#$%^&*(),.?":{}|<>]/.test(password)) {
      errors['requiresSpecial'] = true;
    }

    return Object.keys(errors).length > 0 ? errors : null;
  };
}

/**
 * Custom Validator: Age Restriction
 *
 * Validates that user is at least minimum age
 */
function minimumAgeValidator(minAge: number): ValidatorFn {
  return (control: AbstractControl): ValidationErrors | null => {
    if (!control.value) return null;

    const birthDate = new Date(control.value);
    const today = new Date();
    let age = today.getFullYear() - birthDate.getFullYear();
    const monthDiff = today.getMonth() - birthDate.getMonth();

    if (
      monthDiff < 0 ||
      (monthDiff === 0 && today.getDate() < birthDate.getDate())
    ) {
      age--;
    }

    return age >= minAge
      ? null
      : { minimumAge: { required: minAge, actual: age } };
  };
}

/**
 * ==================== FORM CONFIGURATION ====================
 */

export const VALIDATION_PATTERNS_FORM: DynamicFormItem[] = [
  /**
   * ==================== BUILT-IN VALIDATORS ====================
   */

  /**
   * REQUIRED VALIDATOR
   * Most basic validator - field must have a value
   */
  {
    key: 'fullName',
    type: DynamicFieldTypes.TEXT,
    label: 'Full Name',
    placeholder: 'John Doe',
    isRequired: true, // Adds Validators.required automatically
    hint: 'Required field (cannot be empty)',
    order: 1,
    props: {},
    classes: {
      wrapper: 'flex flex-col gap-2',
      label: 'text-sm font-semibold text-gray-700',
      control: 'w-full px-4 py-3 border border-gray-300 rounded-lg focus:ring-2 focus:ring-red-500 focus:border-transparent transition-all duration-200 hover:border-gray-400'
    }
  },

  /**
   * EMAIL VALIDATOR
   * Built-in email format validation
   */
  {
    key: 'email',
    type: DynamicFieldTypes.TEXT,
    label: 'Email Address',
    placeholder: 'user@example.com',
    isRequired: true,
    validators: [Validators.email], // Email format validation
    hint: 'Must be valid email format',
    order: 2,
    props: {},
    classes: {
      wrapper: 'flex flex-col gap-2',
      label: 'text-sm font-semibold text-gray-700',
      control: 'w-full px-4 py-3 border border-gray-300 rounded-lg focus:ring-2 focus:ring-red-500 focus:border-transparent transition-all duration-200 hover:border-gray-400'
    }
  },

  /**
   * MIN/MAX LENGTH VALIDATORS
   * Control string length
   */
  {
    key: 'username',
    type: DynamicFieldTypes.TEXT,
    label: 'Username',
    placeholder: 'johndoe',
    isRequired: true,
    validators: [
      Validators.minLength(3), // Minimum 3 characters
      Validators.maxLength(20), // Maximum 20 characters
    ],
    hint: '3-20 characters',
    order: 3,
    props: {},
    classes: {
      wrapper: 'flex flex-col gap-2',
      label: 'text-sm font-semibold text-gray-700',
      control: 'w-full px-4 py-3 border border-gray-300 rounded-lg focus:ring-2 focus:ring-red-500 focus:border-transparent transition-all duration-200 hover:border-gray-400'
    }
  },

  /**
   * ==================== PATTERN VALIDATORS (REGEX) ====================
   */

  /**
   * PATTERN: Alphanumeric only
   * Only letters and numbers, no spaces or special characters
   */
  {
    key: 'alphanumeric',
    type: DynamicFieldTypes.TEXT,
    label: 'Alphanumeric Code',
    placeholder: 'ABC123',
    validators: [Validators.pattern(/^[a-zA-Z0-9]+$/)],
    hint: 'Only letters and numbers (no spaces)',
    order: 4,
    props: {},
    classes: {
      wrapper: 'flex flex-col gap-2',
      label: 'text-sm font-semibold text-gray-700',
      control: 'w-full px-4 py-3 border border-gray-300 rounded-lg focus:ring-2 focus:ring-red-500 focus:border-transparent transition-all duration-200 hover:border-gray-400'
    }
  },

  /**
   * PATTERN: ZIP Code
   * US ZIP code format: 12345 or 12345-6789
   */
  {
    key: 'zipCode',
    type: DynamicFieldTypes.TEXT,
    label: 'ZIP Code',
    placeholder: '12345',
    validators: [Validators.pattern(/^\d{5}(-\d{4})?$/)],
    hint: 'Format: 12345 or 12345-6789',
    order: 5,
    props: {},
    classes: {
      wrapper: 'flex flex-col gap-2',
      label: 'text-sm font-semibold text-gray-700',
      control: 'w-full px-4 py-3 border border-gray-300 rounded-lg focus:ring-2 focus:ring-red-500 focus:border-transparent transition-all duration-200 hover:border-gray-400'
    }
  },

  /**
   * PATTERN: Credit Card
   * Credit card number (16 digits, optional spaces/dashes)
   */
  {
    key: 'creditCard',
    type: DynamicFieldTypes.TEXT,
    label: 'Credit Card Number',
    placeholder: '1234 5678 9012 3456',
    validators: [Validators.pattern(/^(\d{4}[\s-]?){3}\d{4}$/)],
    hint: '16-digit card number',
    order: 6,
    props: {},
    classes: {
      wrapper: 'flex flex-col gap-2',
      label: 'text-sm font-semibold text-gray-700',
      control: 'w-full px-4 py-3 border border-gray-300 rounded-lg focus:ring-2 focus:ring-red-500 focus:border-transparent transition-all duration-200 hover:border-gray-400'
    }
  },

  /**
   * ==================== CUSTOM VALIDATORS ====================
   */

  /**
   * CUSTOM: Phone Validator
   * Uses custom phoneValidator function
   */
  {
    key: 'phone',
    type: DynamicFieldTypes.TEXT,
    label: 'Phone Number',
    placeholder: '+1 (555) 123-4567',
    validators: [phoneValidator()],
    hint: 'Format: +1 (555) 123-4567',
    order: 7,
    props: {},
    classes: {
      wrapper: 'flex flex-col gap-2',
      label: 'text-sm font-semibold text-gray-700',
      control: 'w-full px-4 py-3 border border-gray-300 rounded-lg focus:ring-2 focus:ring-red-500 focus:border-transparent transition-all duration-200 hover:border-gray-400'
    }
  },

  /**
   * CUSTOM: Strong Password
   * Uses multiple criteria validation
   */
  {
    key: 'password',
    type: DynamicFieldTypes.PASSWORD,
    label: 'Password',
    placeholder: 'Enter strong password',
    isRequired: true,
    validators: [strongPasswordValidator()],
    hint: 'Min 8 chars, uppercase, lowercase, number, special char',
    order: 8,
    props: {},
    classes: {
      wrapper: 'flex flex-col gap-2',
      label: 'text-sm font-semibold text-gray-700',
      control: 'w-full px-4 py-3 border border-gray-300 rounded-lg focus:ring-2 focus:ring-red-500 focus:border-transparent transition-all duration-200 hover:border-gray-400'
    }
  },

  /**
   * CROSS-FIELD VALIDATION
   * Password confirmation must match password
   */
  {
    key: 'confirmPassword',
    type: DynamicFieldTypes.PASSWORD,
    label: 'Confirm Password',
    placeholder: 'Re-enter password',
    isRequired: true,
    validators: [
      matchPasswordValidator('password'), // Custom validator
    ],
    hint: 'Must match password above',
    order: 9,
    props: {},
    classes: {
      wrapper: 'flex flex-col gap-2',
      label: 'text-sm font-semibold text-gray-700',
      control: 'w-full px-4 py-3 border border-gray-300 rounded-lg focus:ring-2 focus:ring-red-500 focus:border-transparent transition-all duration-200 hover:border-gray-400'
    }
  },

  /**
   * ==================== NUMBER VALIDATORS ====================
   */

  /**
   * MIN/MAX VALUE VALIDATORS
   * For numeric inputs
   */
//   {
//     key: 'age',
//     type: DynamicFieldTypes.NUMBER,
//     label: 'Age',
//     placeholder: '25',
//     isRequired: true,
//     validators: [
//       Validators.min(18), // Minimum value
//       Validators.max(100), // Maximum value
//     ],
//     hint: 'Must be between 18 and 100',
//     order: 10,
//     props: {},
//   },

  /**
   * CUSTOM: Minimum Age from Date
   * Validates age from date of birth
   */
  {
    key: 'dateOfBirth',
    type: DynamicFieldTypes.DATE,
    label: 'Date of Birth',
    isRequired: true,
    validators: [
      minimumAgeValidator(18), // Custom age validator
    ],
    props: {
      showTime: false,
      maxDate: new Date(),
    },
    hint: 'Must be at least 18 years old',
    order: 11,
    classes: {
      wrapper: 'flex flex-col gap-2',
      label: 'text-sm font-semibold text-gray-700',
      control: 'w-full px-4 py-3 border border-gray-300 rounded-lg focus:ring-2 focus:ring-red-500 focus:border-transparent transition-all duration-200'
    }
  },

  /**
   * ==================== CHECKBOX VALIDATORS ====================
   */

  /**
   * REQUIRED TRUE
   * Checkbox must be checked (for terms/agreements)
   */
  {
    key: 'agreeToTerms',
    type: DynamicFieldTypes.CHECKBOX,
    label: 'I agree to the Terms and Conditions',
    value: false,
    isRequired: true,
    validators: [
      Validators.requiredTrue, // Must be true (checked)
    ],
    hint: 'You must agree to continue',
    order: 12,
    props: {},
    classes: {
      wrapper: 'flex items-center gap-3 p-4 bg-red-50 rounded-lg border border-red-100 hover:bg-red-100 transition-all duration-200',
      label: 'text-sm font-medium text-gray-700 cursor-pointer',
      control: 'w-5 h-5 text-red-600 border-red-300 rounded focus:ring-2 focus:ring-red-500 focus:ring-offset-2 cursor-pointer'
    }
  },

  /**
   * ==================== SELECT/MULTISELECT VALIDATORS ====================
   */

  /**
   * REQUIRED SELECT
   * Must select an option
   */
  {
    key: 'country',
    type: DynamicFieldTypes.SELECT,
    label: 'Country',
    isRequired: true,
    props: {
      placeholder: 'Select your country',
      options: [
        { label: 'United States', value: 'US' },
        { label: 'Canada', value: 'CA' },
        { label: 'United Kingdom', value: 'UK' },
      ]
    },
    hint: 'Must select a country',
    order: 13,
    classes: {
      wrapper: 'flex flex-col gap-2',
      label: 'text-sm font-semibold text-gray-700',
      control: 'w-full px-4 py-3 border border-gray-300 rounded-lg focus:ring-2 focus:ring-red-500 focus:border-transparent transition-all duration-200'
    }
  },

  /**
   * MULTISELECT: Custom array length validation
   */
  {
    key: 'skills',
    type: DynamicFieldTypes.MULTISELECT,
    label: 'Skills (Select 2-5)',
    props: {
      placeholder: 'Select your skills',
      options: [
        { label: 'JavaScript', value: 'js' },
        { label: 'TypeScript', value: 'ts' },
        { label: 'Angular', value: 'angular' },
        { label: 'React', value: 'react' },
      ]
    },
    validators: [
      // Custom validator for array length
      (control: AbstractControl): ValidationErrors | null => {
        const value = control.value;
        if (!(value && Array.isArray(value))) return null;

        if (value.length < 2) {
          return { minSelection: { min: 2, actual: value.length } };
        }
        if (value.length > 5) {
          return { maxSelection: { max: 5, actual: value.length } };
        }
        return null;
      },
    ],
    hint: 'Select between 2 and 5 skills',
    order: 14,
    classes: {
      wrapper: 'flex flex-col gap-2',
      label: 'text-sm font-semibold text-gray-700',
      control: 'w-full px-4 py-3 border border-gray-300 rounded-lg focus:ring-2 focus:ring-red-500 focus:border-transparent transition-all duration-200'
    }
  },

  /**
   * ==================== FILE VALIDATORS ====================
   */

  /**
   * FILE: Size and type validation
   * Validation happens in the file component props
   */
  {
    key: 'avatar',
    type: DynamicFieldTypes.FILE,
    label: 'Profile Photo',
    isRequired: true,
    props: {
      accept: 'image/jpeg,image/png', // Only JPG and PNG
      maxFileSize: 2097152, // 2MB max
    },
    hint: 'JPG or PNG, max 2MB',
    order: 15,
    classes: {
      wrapper: 'flex flex-col gap-2',
      label: 'text-sm font-semibold text-gray-700',
      control: 'w-full px-4 py-3 border border-gray-300 rounded-lg focus:ring-2 focus:ring-red-500 focus:border-transparent transition-all duration-200'
    }
  },
];

/**
 * ==================== ASYNC VALIDATORS ====================
 *
 * For server-side validation (e.g., checking if username exists)
 *
 * Example async validator:
 *
 * function usernameExistsValidator(userService: UserService): AsyncValidatorFn {
 *   return (control: AbstractControl): Observable<ValidationErrors | null> => {
 *     if (!control.value) return of(null);
 *
 *     return userService.checkUsernameExists(control.value).pipe(
 *       map(exists => exists ? { usernameTaken: true } : null),
 *       catchError(() => of(null))
 *     );
 *   };
 * }
 *
 * Usage in config:
 * {
 *   key: 'username',
 *   type: DynamicFieldTypes.TEXT,
 *   label: 'Username',
 *   asyncValidators: [usernameExistsValidator(userService)]
 * }
 */

/**
 * ==================== VALIDATION SUMMARY ====================
 *
 * Built-in Validators:
 * - Validators.required       → Field must have value
 * - Validators.requiredTrue   → Checkbox must be checked
 * - Validators.email          → Valid email format
 * - Validators.minLength(n)   → Minimum string length
 * - Validators.maxLength(n)   → Maximum string length
 * - Validators.min(n)         → Minimum number value
 * - Validators.max(n)         → Maximum number value
 * - Validators.pattern(regex) → Match regex pattern
 *
 * Custom Validators:
 * - Create ValidatorFn function
 * - Return null for valid
 * - Return { errorKey: true } for invalid
 * - Add to validators array
 *
 * Async Validators:
 * - Create AsyncValidatorFn
 * - Return Observable<ValidationErrors | null>
 * - Add to asyncValidators array
 * - Use for server-side checks
 *
 * Cross-Field Validation:
 * - Access parent form via control.parent
 * - Compare multiple field values
 * - Return appropriate error object
 *
 * Tips:
 * - Combine multiple validators in array
 * - Keep validators pure (no side effects)
 * - Provide clear error messages
 * - Test edge cases (null, empty, whitespace)
 */
