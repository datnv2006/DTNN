## Quick Start

### 1. Import the Module

```typescript
import { ValidationModule } from '@app/components/validation';

@Component({
  standalone: true,
  imports: [ValidationModule]
})
export class MyComponent {}
```

### 2. Basic Validation

```typescript
import { Component } from '@angular/core';
import { FormControl, ReactiveFormsModule, Validators } from '@angular/forms';

@Component({
  selector: 'app-simple-validation',
  standalone: true,
  imports: [ReactiveFormsModule, ValidationModule],
  template: `
    <input 
      [formControl]="email" 
      cmmValidation 
      fieldName="Email"
    />
  `
})
export class SimpleValidationComponent {
  email = new FormControl('', [Validators.required, Validators.email]);
}
```

### 3. Input Restriction

```typescript
@Component({
  template: `
    <input 
      [formControl]="phone" 
      cmmInputRestrict 
      [pattern]="InputPatterns.DIGITS_ONLY"
      [maxLength]="10"
      cmmValidation
      fieldName="Phone Number"
    />
  `
})
export class PhoneInputComponent {
  phone = new FormControl('', Validators.required);
}
```

---

## Validation Directive

### Basic Usage

The `cmmValidation` directive automatically displays validation errors:

```html
<input 
  formControlName="username" 
  cmmValidation 
  fieldName="Username"
/>
```

### Display Modes

Control when validation errors appear:

```html
<!-- Show on touch (default) -->
<input formControlName="email" cmmValidation displayMode="touched" />

<!-- Show on dirty (user modified) -->
<input formControlName="email" cmmValidation displayMode="dirty" />

<!-- Always show -->
<input formControlName="email" cmmValidation displayMode="always" />

<!-- Show only after submit -->
<form (ngSubmit)="onSubmit()">
  <input 
    formControlName="email" 
    cmmValidation 
    displayMode="submit"
    [showValidation]="isSubmitted"
  />
</form>

<!-- Custom control -->
<input 
  formControlName="email" 
  cmmValidation 
  displayMode="custom"
  [showValidation]="customCondition"
/>
```

### Template Reference Variables

Access validation state in templates:

```html
<input 
  formControlName="email" 
  cmmValidation 
  #emailValidation="cmmValidation"
/>

<!-- Check if has error -->
<div *ngIf="emailValidation.hasError">
  ❌ {{ emailValidation.errorMessage }}
</div>

<!-- Check if showing error -->
<div *ngIf="emailValidation.isShowingError">
  Error is visible
</div>

<!-- Access specific errors -->
<div *ngIf="emailValidation.errors?.required">
  This field is required
</div>
<div *ngIf="emailValidation.errors?.email">
  Invalid email format
</div>
```

### Custom Error Messages

Override default messages per field:

```html
<input 
  formControlName="age" 
  cmmValidation 
  fieldName="Age"
  [customMessages]="{
    required: 'Please enter your age',
    min: 'You must be at least {{min}} years old',
    max: 'Age cannot exceed {{max}} years'
  }"
/>
```

### Error Positioning

Control where error messages appear:

```html
<!-- Below input (default) -->
<input cmmValidation errorPosition="bottom" />

<!-- Above input -->
<input cmmValidation errorPosition="top" />

<!-- Custom target element -->
<div class="custom-error-container">
  <input cmmValidation errorInsertTarget=".custom-error-container" />
</div>
```

### Styling Options

```html
<input 
  cmmValidation 
  errorClass="my-custom-error"
  invalidBorderColor="#ff0000"
  validBorderColor="#00ff00"
  [showErrorIcon]="true"
/>
```

---

## Input Restrict Directive

### Pattern Restriction

Prevent invalid characters from being typed:

```html
<!-- Digits only -->
<input cmmInputRestrict [pattern]="InputPatterns.DIGITS_ONLY" />

<!-- Letters only -->
<input cmmInputRestrict [pattern]="InputPatterns.LETTERS_ONLY" />

<!-- Alphanumeric -->
<input cmmInputRestrict [pattern]="InputPatterns.ALPHANUMERIC" />

<!-- Vietnamese characters -->
<input cmmInputRestrict [pattern]="InputPatterns.VIETNAMESE" />

<!-- Custom regex -->
<input cmmInputRestrict [pattern]="/^[A-Z0-9]+$/" />
```

### Max Length

```html
<input 
  cmmInputRestrict 
  [maxLength]="10"
  fieldName="Phone Number"
/>
```

### Format on Blur

Auto-format input when user leaves the field:

```html
<!-- Credit card: 1234-5678-9012-3456 -->
<input 
  cmmInputRestrict 
  [formatOnBlur]="InputFormatters.creditCard()"
/>

<!-- Phone: (123) 456-7890 -->
<input 
  cmmInputRestrict 
  [formatOnBlur]="InputFormatters.phoneFormat('(xxx) xxx-xxxx')"
/>

<!-- Vietnamese phone: 0123-456-789 -->
<input 
  cmmInputRestrict 
  [formatOnBlur]="InputFormatters.vietnamesePhone()"
/>

<!-- Date: DD/MM/YYYY -->
<input 
  cmmInputRestrict 
  [formatOnBlur]="InputFormatters.dateFormat('/')"
/>
```

### Transform Input

Transform text as user types:

```html
<!-- Auto-uppercase -->
<input cmmInputRestrict transform="uppercase" />

<!-- Auto-lowercase -->
<input cmmInputRestrict transform="lowercase" />

<!-- Title Case -->
<input cmmInputRestrict transform="capitalize" />
```

### Trim Options

```html
<!-- Trim whitespace on blur -->
<input cmmInputRestrict [trimOnBlur]="true" />

<!-- Allow spaces in pattern -->
<input 
  cmmInputRestrict 
  [pattern]="InputPatterns.LETTERS_ONLY"
  [allowSpaces]="true"
/>
```

### Block Invalid Paste

```html
<input 
  cmmInputRestrict 
  [pattern]="InputPatterns.DIGITS_ONLY"
  [blockInvalidPaste]="true"
/>
```

---

## Advanced Features

### Feature 1: Combine Validation + Restriction

```html
<input 
  [formControl]="emailCtrl"
  cmmInputRestrict
  [pattern]="InputPatterns.EMAIL_CHARS"
  [maxLength]="100"
  cmmValidation
  fieldName="Email Address"
  [customMessages]="{
    required: 'Email is required',
    email: 'Please enter a valid email',
    maxlength: 'Email cannot exceed {{requiredLength}} characters'
  }"
/>
```

### Feature 2: Submit Mode Validation

```typescript
@Component({
  template: `
    <form [formGroup]="form" (ngSubmit)="onSubmit()">
      <input 
        formControlName="username"
        cmmValidation
        displayMode="submit"
        [showValidation]="submitted"
        fieldName="Username"
      />
      
      <input 
        formControlName="password"
        cmmValidation
        displayMode="submit"
        [showValidation]="submitted"
        fieldName="Password"
      />
      
      <button type="submit">Submit</button>
    </form>
  `
})
export class LoginFormComponent {
  submitted = false;
  
  form = new FormGroup({
    username: new FormControl('', Validators.required),
    password: new FormControl('', [Validators.required, Validators.minLength(8)])
  });
  
  onSubmit() {
    this.submitted = true;
    
    if (this.form.valid) {
      // Process form
      console.log(this.form.value);
    }
  }
}
```

### Feature 3: Complex Formatting

```typescript
@Component({
  template: `
    <input 
      [formControl]="creditCard"
      cmmInputRestrict
      [pattern]="InputPatterns.DIGITS_ONLY"
      [maxLength]="16"
      [formatOnBlur]="formatCreditCard"
      cmmValidation
      fieldName="Credit Card"
      [customMessages]="{
        required: 'Credit card number is required',
        minlength: 'Credit card must be 16 digits'
      }"
    />
  `
})
export class PaymentComponent {
  creditCard = new FormControl('', [
    Validators.required,
    Validators.minLength(16)
  ]);
  
  formatCreditCard = InputFormatters.creditCard('-');
}
```

### Feature 4: Suppress Error for Radio Groups

```html
<div class="radio-group">
  @for(option of options; track option.value; let isLast = $last) {
    <cmm-radiobutton 
      formControlName="gender"
      [name]="gender"
      [value]="option.value"
      cmmValidation
      [suppressError]="!isLast"
      errorInsertTarget=".radio-error-target"
    />
    <label>{{ option.label }}</label>
  }
</div>
<div class="radio-error-target"></div>
```

### Feature 5: Custom Validator

```typescript
import { AbstractControl, ValidationErrors, ValidatorFn } from '@angular/forms';

// Custom validator function
function strongPasswordValidator(): ValidatorFn {
  return (control: AbstractControl): ValidationErrors | null => {
    const value = control.value;
    
    if (!value) return null;
    
    const hasUpperCase = /[A-Z]/.test(value);
    const hasLowerCase = /[a-z]/.test(value);
    const hasNumeric = /[0-9]/.test(value);
    const hasSpecialChar = /[!@#$%^&*]/.test(value);
    
    const valid = hasUpperCase && hasLowerCase && hasNumeric && hasSpecialChar;
    
    return valid ? null : {
      strongPassword: {
        message: 'Password must contain uppercase, lowercase, number, and special character'
      }
    };
  };
}

@Component({
  template: `
    <input 
      type="password"
      [formControl]="password"
      cmmValidation
      fieldName="Password"
      [customMessages]="{
        strongPassword: 'Password must include: uppercase, lowercase, number, and special character (!@#$%^&*)'
      }"
    />
  `
})
export class StrongPasswordComponent {
  password = new FormControl('', [
    Validators.required,
    Validators.minLength(8),
    strongPasswordValidator()
  ]);
}
```

---

## Pre-built Patterns & Formatters

### Input Patterns

```typescript
import { InputPatterns } from '@app/components/validation';

// Available patterns:
InputPatterns.DIGITS_ONLY          // 0-9
InputPatterns.LETTERS_ONLY         // a-z, A-Z
InputPatterns.ALPHANUMERIC         // a-z, A-Z, 0-9
InputPatterns.ALPHANUMERIC_DASH    // a-z, A-Z, 0-9, _, -
InputPatterns.DECIMAL              // 0-9 and .
InputPatterns.INTEGER              // -?[0-9]+
InputPatterns.VIETNAMESE           // Vietnamese with diacritics
InputPatterns.VIETNAMESE_ALPHANUMERIC
InputPatterns.EMAIL_CHARS          // Email valid characters
InputPatterns.URL_SAFE             // URL-safe characters
InputPatterns.HEX_COLOR            // Hex color codes
InputPatterns.CREDIT_CARD          // Card number (digits + spaces)
InputPatterns.PHONE_NUMBER         // Phone (digits, +, -, spaces)
```

### Input Formatters

```typescript
import { InputFormatters } from '@app/components/validation';

// Credit card: 1234-5678-9012-3456
InputFormatters.creditCard()
InputFormatters.creditCard(' ')  // Custom separator

// Phone formatting
InputFormatters.phoneFormat('(xxx) xxx-xxxx')
InputFormatters.phoneFormat('xxx-xxx-xxxx')
InputFormatters.vietnamesePhone()

// Date formatting
InputFormatters.dateFormat('/')   // DD/MM/YYYY
InputFormatters.dateFormat('-')   // DD-MM-YYYY

// Time formatting
InputFormatters.timeFormat()      // HH:MM

// Currency
InputFormatters.currency()        // 1,234,567.89
InputFormatters.currency('₫')     // 1.234.567₫

// Uppercase/lowercase
InputFormatters.uppercase()
InputFormatters.lowercase()
InputFormatters.capitalize()

// Remove spaces
InputFormatters.removeSpaces()

// Custom formatter
const customFormatter = (value: string) => {
  return value.toUpperCase().replace(/\s/g, '-');
};
```

---

## Custom Validation Messages

### Application-Wide Messages

Use providers to set messages for entire app:

```typescript
// app.config.ts
import { ApplicationConfig } from '@angular/core';
import { provideValidationMessages } from '@app/components/validation';

export const appConfig: ApplicationConfig = {
  providers: [
    provideValidationMessages({
      required: 'This field is required',
      email: '{{fieldName}} must be a valid email',
      minlength: '{{fieldName}} must be at least {{requiredLength}} characters',
      maxlength: '{{fieldName}} cannot exceed {{requiredLength}} characters',
      min: '{{fieldName}} must be at least {{min}}',
      max: '{{fieldName}} cannot exceed {{max}}',
      pattern: '{{fieldName}} has invalid format',
      
      // Custom validators
      strongPassword: 'Password must include uppercase, lowercase, number, and special character'
    })
  ]
};
```

### Using TranslateService (i18n)

```typescript
// Translation files
// en.json
{
  "VALIDATION": {
    "required": "This field is required",
    "email": "{{fieldName}} must be a valid email",
    "minlength": "{{fieldName}} must be at least {{requiredLength}} characters"
  }
}

// vi.json
{
  "VALIDATION": {
    "required": "Trường này là bắt buộc",
    "email": "{{fieldName}} phải là email hợp lệ",
    "minlength": "{{fieldName}} phải có ít nhất {{requiredLength}} ký tự"
  }
}

// Component - messages automatically change when language changes!
@Component({
  template: `
    <input 
      formControlName="email"
      cmmValidation
      fieldName="Email"
    />
  `
})
export class MyComponent {
  constructor(private translate: TranslateService) {
    translate.use('en'); // or 'vi'
  }
}
```

### Message Placeholders

Available placeholders in messages:

- `{{fieldName}}` - Field name from directive input
- `{{requiredLength}}` - For minlength/maxlength
- `{{actualLength}}` - Current length
- `{{min}}` - For min validator
- `{{max}}` - For max validator
- `{{pattern}}` - For pattern validator
- `{{0}}`, `{{1}}`, `{{2}}` - Indexed placeholders

---

## PrimeNG Integration

The directive **auto-detects** PrimeNG components and applies validation styles correctly:

### Automatic Detection

```html
<!-- Auto-detected - no extra config needed -->
<p-dropdown formControlName="country" cmmValidation />
<p-calendar formControlName="date" cmmValidation />
<p-multiSelect formControlName="skills" cmmValidation />
<cmm-select formControlName="status" cmmValidation />
```

### Supported PrimeNG Components

- ✅ p-dropdown / p-select / cmm-select
- ✅ p-calendar / cmm-datepicker
- ✅ p-inputNumber
- ✅ p-multiSelect / cmm-multiselect
- ✅ p-autoComplete
- ✅ p-chips
- ✅ p-inputMask
- ✅ p-password / cmm-password
- ✅ p-inputTextarea / cmm-textarea
- ✅ p-checkbox / cmm-checkbox
- ✅ p-radioButton / cmm-radiobutton
- ✅ p-inputSwitch / cmm-toggleswitch

### Manual Override (if needed)

```html
<p-dropdown 
  formControlName="country" 
  cmmValidation 
  primengComponent="dropdown"
/>
```

### Custom Wrapper Selector

For custom components:

```html
<my-custom-input 
  formControlName="field"
  cmmValidation
  wrapperSelector=".custom-input-wrapper"
/>
```

---

## Complete Examples

### Example 1: Registration Form

```typescript
import { Component } from '@angular/core';
import { FormBuilder, Validators } from '@angular/forms';
import { ValidationModule, InputPatterns, InputFormatters } from '@app/components/validation';

@Component({
  selector: 'app-registration-form',
  standalone: true,
  imports: [ReactiveFormsModule, ValidationModule],
  template: `
    <form [formGroup]="form" (ngSubmit)="onSubmit()">
      <!-- Username -->
      <input 
        formControlName="username"
        cmmInputRestrict
        [pattern]="InputPatterns.ALPHANUMERIC_DASH"
        [maxLength]="20"
        transform="lowercase"
        cmmValidation
        fieldName="Username"
      />
      
      <!-- Email -->
      <input 
        formControlName="email"
        cmmInputRestrict
        [pattern]="InputPatterns.EMAIL_CHARS"
        cmmValidation
        fieldName="Email"
      />
      
      <!-- Phone -->
      <input 
        formControlName="phone"
        cmmInputRestrict
        [pattern]="InputPatterns.DIGITS_ONLY"
        [maxLength]="10"
        [formatOnBlur]="vietnamesePhone"
        cmmValidation
        fieldName="Phone Number"
      />
      
      <!-- Password -->
      <input 
        type="password"
        formControlName="password"
        cmmValidation
        fieldName="Password"
        [customMessages]="{
          required: 'Password is required',
          minlength: 'Password must be at least 8 characters'
        }"
      />
      
      <button type="submit">Register</button>
    </form>
  `
})
export class RegistrationFormComponent {
  InputPatterns = InputPatterns;
  vietnamesePhone = InputFormatters.vietnamesePhone();
  
  form = this.fb.group({
    username: ['', [Validators.required, Validators.minLength(3)]],
    email: ['', [Validators.required, Validators.email]],
    phone: ['', [Validators.required, Validators.minLength(10)]],
    password: ['', [Validators.required, Validators.minLength(8)]]
  });
  
  constructor(private fb: FormBuilder) {}
  
  onSubmit() {
    if (this.form.valid) {
      console.log('Form submitted:', this.form.value);
    }
  }
}
```

### Example 2: Payment Form

```typescript
@Component({
  template: `
    <form [formGroup]="paymentForm">
      <!-- Card Number -->
      <input 
        formControlName="cardNumber"
        cmmInputRestrict
        [pattern]="InputPatterns.DIGITS_ONLY"
        [maxLength]="16"
        [formatOnBlur]="formatCard"
        cmmValidation
        fieldName="Card Number"
        placeholder="1234 5678 9012 3456"
      />
      
      <!-- Expiry Date -->
      <input 
        formControlName="expiry"
        cmmInputRestrict
        [pattern]="InputPatterns.DIGITS_ONLY"
        [maxLength]="4"
        [formatOnBlur]="formatExpiry"
        cmmValidation
        fieldName="Expiry Date"
        placeholder="MM/YY"
      />
      
      <!-- CVV -->
      <input 
        type="password"
        formControlName="cvv"
        cmmInputRestrict
        [pattern]="InputPatterns.DIGITS_ONLY"
        [maxLength]="3"
        cmmValidation
        fieldName="CVV"
      />
      
      <!-- Amount -->
      <input 
        formControlName="amount"
        cmmInputRestrict
        [pattern]="InputPatterns.DECIMAL"
        [formatOnBlur]="formatCurrency"
        cmmValidation
        fieldName="Amount"
      />
    </form>
  `
})
export class PaymentFormComponent {
  InputPatterns = InputPatterns;
  
  formatCard = InputFormatters.creditCard(' ');
  formatCurrency = InputFormatters.currency('$');
  formatExpiry = (value: string) => {
    const cleaned = value.replace(/\D/g, '');
    if (cleaned.length >= 2) {
      return `${cleaned.slice(0, 2)}/${cleaned.slice(2, 4)}`;
    }
    return cleaned;
  };
  
  paymentForm = this.fb.group({
    cardNumber: ['', [Validators.required, Validators.minLength(16)]],
    expiry: ['', [Validators.required, Validators.minLength(4)]],
    cvv: ['', [Validators.required, Validators.minLength(3)]],
    amount: ['', [Validators.required, Validators.min(1)]]
  });
  
  constructor(private fb: FormBuilder) {}
}
```

### Example 3: PrimeNG Form

```typescript
@Component({
  template: `
    <form [formGroup]="form">
      <!-- Dropdown -->
      <cmm-select 
        formControlName="country"
        cmmValidation
        fieldName="Country"
        [props]="{
          options: countries,
          placeholder: 'Select country'
        }"
      />
      
      <!-- Date Picker -->
      <cmm-datepicker 
        formControlName="birthDate"
        cmmValidation
        fieldName="Birth Date"
        [props]="{
          dateFormat: 'dd/mm/yy',
          showIcon: true
        }"
      />
      
      <!-- Multi-Select -->
      <cmm-multiselect 
        formControlName="skills"
        cmmValidation
        fieldName="Skills"
        [props]="{
          options: skillOptions,
          placeholder: 'Select your skills'
        }"
      />
      
      <!-- Checkbox -->
      <cmm-checkbox 
        formControlName="agreeToTerms"
        cmmValidation
        fieldName="Terms Agreement"
        [binary]="true"
      />
      <label>I agree to terms and conditions</label>
    </form>
  `
})
export class PrimeNGFormComponent {
  countries = [
    { label: 'Vietnam', value: 'VN' },
    { label: 'USA', value: 'US' },
    { label: 'UK', value: 'GB' }
  ];
  
  skillOptions = [
    { label: 'Angular', value: 'angular' },
    { label: 'React', value: 'react' },
    { label: 'Vue', value: 'vue' }
  ];
  
  form = this.fb.group({
    country: ['', Validators.required],
    birthDate: ['', Validators.required],
    skills: [[], Validators.required],
    agreeToTerms: [false, Validators.requiredTrue]
  });
  
  constructor(private fb: FormBuilder) {}
}
```

---

## API Reference

### Validation Directive (`cmmValidation`)

| Input | Type | Default | Description |
|-------|------|---------|-------------|
| `fieldName` | `string` | `'Trường này'` | Display name of field in error messages |
| `customMessages` | `{[key: string]: string}` | `undefined` | Custom error messages for this field |
| `errorPosition` | `'top' \| 'bottom'` | `'bottom'` | Position of error message |
| `showErrorIcon` | `boolean` | `true` | Show error icon |
| `errorClass` | `string` | `'form-control-error'` | CSS class for error state |
| `displayMode` | `ValidationDisplayMode` | `'touched'` | When to show errors |
| `showValidation` | `boolean` | `undefined` | Manual control for showing validation |
| `suppressError` | `boolean` | `false` | Hide error message (keep styles) |
| `errorInsertTarget` | `HTMLElement \| string` | `undefined` | Custom error insertion point |
| `primengComponent` | `string` | `undefined` | PrimeNG component type (auto-detected) |
| `wrapperSelector` | `string` | `undefined` | Custom wrapper selector |
| `errorContainer` | `string` | `undefined` | Error container selector |
| `invalidBorderColor` | `string` | `'#dc3545'` | Border color for invalid state |
| `validBorderColor` | `string` | `'#28a745'` | Border color for valid state |

**Template Reference Exports:**
- `hasError: boolean` - True if control has errors
- `isShowingError: boolean` - True if error is currently displayed
- `errorMessage: string` - Current error message
- `errors: ValidationErrors | null` - Raw validation errors
- `control: AbstractControl` - Form control instance

### Input Restrict Directive (`cmmInputRestrict`)

| Input | Type | Default | Description |
|-------|------|---------|-------------|
| `pattern` | `RegExp` | `undefined` | Regex pattern to restrict input |
| `maxLength` | `number` | `undefined` | Maximum input length |
| `formatOnBlur` | `(value: string) => string` | `undefined` | Format function on blur |
| `transform` | `'uppercase' \| 'lowercase' \| 'capitalize'` | `undefined` | Text transformation |
| `trimOnBlur` | `boolean` | `false` | Trim whitespace on blur |
| `allowSpaces` | `boolean` | `false` | Allow spaces in pattern |
| `customValidator` | `(value: string) => boolean` | `undefined` | Custom validation function |
| `blockInvalidPaste` | `boolean` | `false` | Block paste if invalid |

---

## Best Practices

### 1. ✅ Always Set Field Names

```typescript
// ❌ Bad - uses default "Trường này"
<input formControlName="email" cmmValidation />

// ✅ Good
<input formControlName="email" cmmValidation fieldName="Email Address" />
```

### 2. ✅ Combine Validation + Restriction

```html
<input 
  formControlName="phone"
  cmmInputRestrict [pattern]="InputPatterns.DIGITS_ONLY"
  cmmValidation fieldName="Phone"
/>
```

### 3. ✅ Use Pre-built Patterns

```typescript
// ❌ Bad - writing regex yourself
<input cmmInputRestrict pattern="/^[0-9]+$/" />

// ✅ Good - use pre-built
<input cmmInputRestrict [pattern]="InputPatterns.DIGITS_ONLY" />
```

### 4. ✅ Format User Input

```html
<input 
  cmmInputRestrict
  [formatOnBlur]="InputFormatters.vietnamesePhone()"
/>
```

### 5. ✅ Use Submit Mode for Forms

```typescript
<form (ngSubmit)="onSubmit()">
  <input 
    cmmValidation 
    displayMode="submit"
    [showValidation]="submitted"
  />
</form>
```

### 6. ✅ Provide Custom Messages

```html
<input 
  cmmValidation
  [customMessages]="{
    required: 'This field cannot be empty',
    email: 'Please enter a valid email address'
  }"
/>
```

### 7. ✅ Use i18n for Multi-language

```typescript
// Set up in app.config.ts
provideValidationMessages({
  required: (translateService) => 
    translateService.instant('VALIDATION.required'),
  email: (translateService) => 
    translateService.instant('VALIDATION.email')
})
```

### 8. ✅ Suppress Errors for Radio Groups

```html
<div class="radio-group">
  @for(option of options; track option; let isLast = $last) {
    <input 
      type="radio" 
      cmmValidation 
      [suppressError]="!isLast"
    />
  }
</div>
```

### 9. ✅ Handle PrimeNG Components

```html
<!-- No extra config needed - auto-detected! -->
<p-dropdown formControlName="country" cmmValidation />
```

### 10. ✅ Use Template References

```html
<input cmmValidation #field="cmmValidation" />

<button [disabled]="field.hasError">Submit</button>
```


