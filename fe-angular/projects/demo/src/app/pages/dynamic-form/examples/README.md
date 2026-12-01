# Dynamic Form Examples

Complete examples demonstrating all features of the Dynamic Form component.

## 📚 Examples Overview

### 01 - Simple Contact Form
**File:** `01-simple-contact-form.ts`

**What you'll learn:**
- Basic field types (text, textarea, select, checkbox)
- Required field validation
- Email validation
- Simple single-column layout

**Perfect for:** Getting started, understanding the basics

---

### 02 - Multi-Column Layout
**File:** `02-multi-column-layout.ts`

**What you'll learn:**
- Grouping fields into rows
- 2, 3, and 4 column layouts
- Group labels (section headers)
- Field ordering within groups
- Custom column spanning

**Perfect for:** Creating professional multi-section forms

---

### 03 - Conditional Fields
**File:** `03-conditional-fields.ts`

**What you'll learn:**
- `visibleWhen`: Dynamic field visibility
- `disabledWhen`: Conditional field enabling
- Complex multi-condition logic
- Nested conditionals
- Reactive form behavior

**Perfect for:** Forms that change based on user input

---

### 04 - All Field Types
**File:** `04-all-field-types.ts`

**What you'll learn:**
- Every available field type:
  - TEXT, PASSWORD, NUMBER
  - TEXTAREA
  - CHECKBOX, SWITCH, RADIO
  - SELECT, MULTISELECT
  - DATE, DATERANGE
  - FILE, CUSTOM
- Field-specific props
- When to use each type

**Perfect for:** Reference guide for all field options

---

### 05 - Validation Patterns
**File:** `05-validation-patterns.ts`

**What you'll learn:**
- Built-in validators
- Custom validators
- Async validators (server-side)
- Pattern validation (regex)
- Cross-field validation
- Password matching
- Phone number validation
- Age validation

**Perfect for:** Ensuring data quality and security

---

### 06 - Group-Level Validation
**File:** `06-group-validation.ts`

**What you'll learn:**
- `validatorsGroup`: Form-level validators
- `asyncValidatorsGroup`: Async form-level validators
- Cross-field validation at form level
- Date range validation (start < end)
- Password matching validation
- "At least one required" patterns
- Budget range validation
- Multiple group validators

**Perfect for:** Complex business rules that span multiple fields

---

## 🚀 Quick Start

### Using an Example

```typescript
// Import the example config
import { SIMPLE_CONTACT_FORM } from './examples/01-simple-contact-form';

// In your component
@Component({
  template: `
    <cmm-dynamic-form 
      #dynamicForm
      [config]="formConfig()" 
    />
    <button (click)="onSubmit()">Submit</button>
  `
})
export class MyFormComponent {
  @ViewChild('dynamicForm') formRef!: CmmDynamicFormComponent;
  
  formConfig = signal(SIMPLE_CONTACT_FORM);
  
  onSubmit() {
    const form = this.formRef.facade.form();
    if (form.valid) {
      console.log('Form Value:', form.value);
      // Handle submission
    }
  }
}
```

---

## 📖 Learning Path

**Recommended order:**

1. **Start here:** `01-simple-contact-form.ts`
   - Understand basic structure
   - Learn field configuration

2. **Next:** `02-multi-column-layout.ts`
   - Master layout options
   - Create professional designs

3. **Then:** `03-conditional-fields.ts`
   - Add dynamic behavior
   - Create reactive forms

4. **Reference:** `04-all-field-types.ts`
   - Explore all options
   - Find the right field type

5. **Advanced:** `05-validation-patterns.ts`
   - Ensure data quality
   - Create custom validators

6. **Expert:** `06-group-validation.ts`
   - Form-level validation
   - Complex business rules

---

## 💡 Common Patterns

### Pattern 1: Two-Column Layout
```typescript
{
  key: 'firstName',
  type: DynamicFieldTypes.TEXT,
  label: 'First Name',
  group: 'name',        // Same group
  groupCols: 2,         // 2 columns
  order: 1
},
{
  key: 'lastName',
  type: DynamicFieldTypes.TEXT,
  label: 'Last Name',
  group: 'name',        // Same group
  groupCols: 2,
  order: 2
}
```

### Pattern 2: Conditional Visibility
```typescript
{
  key: 'isCompany',
  type: DynamicFieldTypes.CHECKBOX,
  label: 'I am a company',
  value: false
},
{
  key: 'companyName',
  type: DynamicFieldTypes.TEXT,
  label: 'Company Name',
  visibleWhen: (formValue) => formValue.isCompany === true
}
```

### Pattern 3: Required with Validation
```typescript
{
  key: 'email',
  type: DynamicFieldTypes.TEXT,
  label: 'Email',
  isRequired: true,                    // Required
  validators: [Validators.email],      // Email format
  hint: 'We will send confirmation'    // Help text
}
```

---

## 🎯 Best Practices

### ✅ DO
- Use meaningful field keys (`firstName`, not `field1`)
- Set `order` property for consistent layout
- Group related fields together
- Add `hint` text for complex fields
- Use appropriate field types
- Keep validators simple and focused

### ❌ DON'T
- Mix unrelated fields in same group
- Forget to set `groupCols` in multi-column groups
- Use TEXT for numbers (use NUMBER instead)
- Create overly complex conditional logic
- Hardcode values (use constants/enums)

---

## 🔧 Customization

### Custom Validator
```typescript
function myCustomValidator(): ValidatorFn {
  return (control: AbstractControl): ValidationErrors | null => {
    // Your validation logic
    return valid ? null : { customError: true };
  };
}

// Use in config
{
  key: 'field',
  validators: [myCustomValidator()]
}
```

### Custom CSS Classes
```typescript
{
  key: 'specialField',
  type: DynamicFieldTypes.TEXT,
  label: 'Special Field',
  classes: {
    control: 'custom-input',
    label: 'custom-label',
    wrapper: 'custom-wrapper'
  }
}
```

---

## 🐛 Troubleshooting

### Form not displaying?
- Check that config is not empty
- Verify DynamicFormModule is imported
- Ensure all required fields have values

### Validation not working?
- Check validator syntax
- Use `isRequired: true` for required fields
- Mark fields as touched: `control.markAsTouched()`

### Layout issues?
- Verify all fields in group have same `groupCols`
- Check that `colSpan` values don't exceed `groupCols`
- Inspect with browser DevTools

### Conditional fields not showing?
- Log form value in `visibleWhen`
- Check for typos in field keys
- Verify condition logic is correct

---

## 📚 Additional Resources

- [Main Documentation](../README.md)
- [Architecture Review](../ARCHITECTURE_REVIEW.md)
- [Complete API Reference](../guided.md)
- [Migration Guide](../MIGRATION.md)

---

## 🤝 Contributing

Found an issue or have a suggestion? 
Create examples showing your use case to help others!

---

**Happy form building!** 🎉
