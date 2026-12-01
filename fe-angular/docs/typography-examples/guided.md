# Typography Library - Complete Guide

## Table of Contents
1. [Overview](#overview)
2. [Quick Start](#quick-start)
3. [Basic Typography](#basic-typography)
4. [Headings](#headings)
5. [Text & Paragraphs](#text--paragraphs)
6. [Advanced Features](#advanced-features)
7. [Utility Classes](#utility-classes)
8. [Configuration](#configuration)
9. [Complete Examples](#complete-examples)
10. [API Reference](#api-reference)
11. [Best Practices](#best-practices)

---

## Overview

The Typography Library provides a comprehensive, semantic typography system for Angular 19+ with **auto-injected styles**, **dark mode support**, and powerful features like copyable text, editable content, and smart ellipsis.


---

## Quick Start

### 1. Import the Module

```typescript
import { CmmTypepographyModule } from '@app/components/typography';

@Component({
  standalone: true,
  imports: [CmmTypepographyModule]
})
export class MyComponent {}
```

### 2. Use Headings

```html
<h1 cmmHeading>Main Title</h1>
<h2 cmmHeading type="secondary">Subtitle</h2>
<h3 cmmHeading>Section Title</h3>
```

### 3. Use Text & Paragraphs

```html
<p cmmParagraph>This is a paragraph with proper styling.</p>
<span cmmText type="muted">Secondary information</span>
```

---

## Basic Typography

### Type Variants

All typography directives support color/semantic variants:

```html
<!-- Default (black/dark) -->
<h2 cmmHeading type="default">Default Heading</h2>

<!-- Secondary (medium gray) -->
<h2 cmmHeading type="secondary">Secondary Heading</h2>

<!-- Muted (light gray, smaller) -->
<p cmmParagraph type="muted">Less important text</p>

<!-- Success (green) -->
<span cmmText type="success">✓ Success message</span>

<!-- Warning (yellow/orange) -->
<span cmmText type="warning">⚠ Warning message</span>

<!-- Danger (red) -->
<span cmmText type="danger">✕ Error message</span>

<!-- Form Required (with asterisk) -->
<label cmmTypography type="form-required">Email</label>
```

### Disabled State

```html
<h2 cmmHeading [disabled]="true">Disabled Heading</h2>
<p cmmParagraph [disabled]="true">Disabled text</p>
```

---

## Headings

### Basic Usage

```html
<h1 cmmHeading>Heading Level 1</h1>
<h2 cmmHeading>Heading Level 2</h2>
<h3 cmmHeading>Heading Level 3</h3>
<h4 cmmHeading>Heading Level 4</h4>
<h5 cmmHeading>Heading Level 5</h5>
<h6 cmmHeading>Heading Level 6</h6>
```

**Default sizes:**
  Please check appInitializer to check sizes.
  
- H1: 32px (28px on mobile)
- H2: 28px (24px on mobile)
- H3: 24px (20px on mobile)
- H4: 20px (18px on mobile)
- H5: 18px (16px on mobile)
- H6: 16px (14px on mobile)

### Custom Font Size

```html
<h1 cmmHeading fontSize="40px">Custom Size Heading</h1>
<h2 cmmHeading [fontSize]="dynamicSize">Dynamic Size</h2>
```

### Font Weight

```html
<h2 cmmHeading weight="normal">Normal Weight (400)</h2>
<h2 cmmHeading weight="medium">Medium Weight (500)</h2>
<h2 cmmHeading weight="semibold">Semibold Weight (600) - Default</h2>
<h2 cmmHeading weight="bold">Bold Weight (700)</h2>
```

### Heading with Type Variants

```html
<h1 cmmHeading type="default">Primary Heading</h1>
<h2 cmmHeading type="secondary">Secondary Heading</h2>
<h3 cmmHeading type="success">Success Heading</h3>
<h3 cmmHeading type="warning">Warning Heading</h3>
<h3 cmmHeading type="danger">Error Heading</h3>
```

---

## Text & Paragraphs

### Paragraphs

```html
<!-- Standard paragraph -->
<p cmmParagraph>
  This is a paragraph with proper line height, spacing, and margins.
</p>

<!-- Muted paragraph -->
<p cmmParagraph type="muted">
  Less important information in smaller, lighter text.
</p>

<!-- Colored paragraphs -->
<p cmmParagraph type="success">Success paragraph</p>
<p cmmParagraph type="warning">Warning paragraph</p>
<p cmmParagraph type="danger">Error paragraph</p>
```

### Inline Text (Span)

```html
<!-- Default inline text -->
<span cmmText>Normal inline text</span>

<!-- Sized text -->
<span cmmText size="small">Small text (14px)</span>
<span cmmText size="base">Base text (16px)</span>
<span cmmText size="large">Large text (18px)</span>

<!-- Custom size -->
<span cmmText fontSize="20px">Custom size text</span>

<!-- Colored inline text -->
<span cmmText type="secondary">Secondary text</span>
<span cmmText type="muted">Muted text</span>
<span cmmText type="success">Success text</span>
<span cmmText type="warning">Warning text</span>
<span cmmText type="danger">Error text</span>
```

---

## Advanced Features

### Feature 1: Copyable Text

Click to copy text to clipboard with visual feedback:

```html
<!-- Basic copyable -->
<span cmmText [copyable]="true">Click to copy this text</span>

<!-- Copyable heading -->
<h3 cmmHeading [copyable]="true">Copyable Heading</h3>

<!-- Custom copy text (different from display) -->
<span cmmText 
  [copyable]="true" 
  copyText="This is what gets copied">
  Display text
</span>

<!-- Custom tooltip -->
<span cmmText 
  [copyable]="true"
  tooltipText="Copied to clipboard!"
  [tooltipDuration]="3000">
  Copy me
</span>

<!-- Tooltip position -->
<span cmmText 
  [copyable]="true"
  tooltipPosition="top">
  Copy with tooltip on top
</span>

<!-- Listen to copy event -->
<h2 cmmHeading 
  [copyable]="true" 
  (copy)="onCopy($event)">
  Heading with copy event
</h2>
```

**Component:**
```typescript
onCopy(copiedText: string) {
  console.log('Copied:', copiedText);
  // Show notification, analytics, etc.
}
```

### Feature 2: Editable Content

Make text editable inline:

```html
<!-- Basic editable -->
<h2 cmmHeading 
  [editable]="true" 
  (contentChange)="onTitleChange($event)">
  Click to edit this heading
</h2>

<!-- Editable paragraph -->
<p cmmParagraph 
  [editable]="true"
  (contentChange)="onContentChange($event)">
  Edit this paragraph by clicking
</p>

<!-- Conditionally editable -->
<span cmmText 
  [editable]="isEditMode"
  [disabled]="!canEdit"
  (contentChange)="saveContent($event)">
  {{ content }}
</span>

<!-- Editable with copy -->
<h3 cmmHeading 
  [editable]="true"
  [copyable]="true"
  (contentChange)="onEdit($event)"
  (copy)="onCopy($event)">
  Edit or copy this heading
</h3>
```

**Component:**
```typescript
onTitleChange(newTitle: string) {
  console.log('New title:', newTitle);
  this.title = newTitle;
  // Save to backend, etc.
}

onContentChange(newContent: string) {
  this.content = newContent;
  this.saveToBackend(newContent);
}
```

### Feature 3: Text Ellipsis (Truncation)

Smart text truncation with optional expand button:

#### Single Line Ellipsis

```html
<!-- Basic single-line ellipsis -->
<p cmmParagraph [ellipsis]="true">
  This is a very long text that will be truncated with ellipsis if it exceeds the container width...
</p>

<!-- With custom ellipsis symbol -->
<span cmmText 
  [ellipsis]="true"
  ellipsisSymbol="…">
  Long text here
</span>

<!-- With suffix -->
<p cmmParagraph 
  [ellipsis]="true"
  ellipsisSuffix=" (more)">
  Long content that gets truncated
</p>
```

#### Multi-Line Ellipsis

```html
<!-- 2 lines max -->
<p cmmParagraph 
  [ellipsis]="true"
  [ellipsisRows]="2">
  This is a longer paragraph that will be truncated after two lines. 
  Any additional content beyond two lines will be hidden with an ellipsis.
  This continues to demonstrate the multi-line ellipsis feature.
</p>

<!-- 3 lines max -->
<div cmmTypography 
  [ellipsis]="true"
  [ellipsisRows]="3">
  Multi-line content here that spans multiple lines...
</div>
```

#### Expandable Ellipsis

```html
<!-- With expand button -->
<p cmmParagraph 
  [ellipsis]="true"
  [ellipsisRows]="3"
  [ellipsisExpandable]="true">
  This is a long article or description. When the content exceeds 3 lines,
  it will be truncated and an "expand" button will appear. Users can click
  to see the full content. This is great for long descriptions, articles,
  or any content that might be too long for initial display.
</p>

<!-- Listen to ellipsis state change -->
<p cmmParagraph 
  [ellipsis]="true"
  [ellipsisRows]="2"
  [ellipsisExpandable]="true"
  (ellipsisChange)="onEllipsisChange($event)">
  Content with ellipsis event tracking
</p>
```

**Component:**
```typescript
onEllipsisChange(isEllipsis: boolean) {
  console.log('Is truncated:', isEllipsis);
  // Track analytics, show indicators, etc.
}
```

### Feature 4: Combining Features

```html
<!-- Copyable + Ellipsis -->
<span cmmText 
  [copyable]="true"
  [ellipsis]="true">
  Long text that can be copied and is truncated
</span>

<!-- Editable + Copyable + Typed -->
<h2 cmmHeading 
  [editable]="true"
  [copyable]="true"
  type="secondary"
  (contentChange)="onEdit($event)"
  (copy)="onCopy($event)">
  Feature-rich heading
</h2>

<!-- All features -->
<p cmmParagraph 
  [copyable]="true"
  [editable]="true"
  [ellipsis]="true"
  [ellipsisRows]="3"
  [ellipsisExpandable]="true"
  type="secondary">
  Paragraph with all features enabled
</p>
```

---

## Utility Classes

Pre-built CSS classes for quick styling:

### Color/Type Classes

```html
<span class="text-secondary">Secondary text</span>
<span class="text-muted">Muted text</span>
<span class="text-success">Success text</span>
<span class="text-warning">Warning text</span>
<span class="text-danger">Danger text</span>
<span class="text-disabled">Disabled text</span>
```

### Size Classes

```html
<span class="text-sm">Small text (14px)</span>
<span class="text-base">Base text (16px)</span>
<span class="text-lg">Large text (18px)</span>
```

### Font Weight Classes

```html
<span class="font-normal">Normal weight (400)</span>
<span class="font-medium">Medium weight (500)</span>
<span class="font-semibold">Semibold weight (600)</span>
<span class="font-bold">Bold weight (700)</span>
```

### Ellipsis Classes

```html
<!-- Single line ellipsis -->
<div class="typography-ellipsis-single-line">
  Single line truncation
</div>

<!-- Multi-line ellipsis (needs -webkit-line-clamp) -->
<div class="typography-ellipsis-multiple-line" style="-webkit-line-clamp: 2;">
  Multi-line truncation
</div>
```

---

## Configuration

### Global Typography Config

Configure default settings for all typography:

```typescript
import { ApplicationConfig } from '@angular/core';
import { CmmTypographyConfigService } from '@app/components/typography';

export const appConfig: ApplicationConfig = {
  providers: [
    {
      provide: CmmTypographyConfigService,
      useValue: {
        // Default behavior
        copyable: false,
        editable: false,
        ellipsis: false,
        
        // Heading sizes
        headingSizes: {
          h1: '36px',  // Override default 32px
          h2: '30px',
          h3: '26px',
          h4: '22px',
          h5: '20px',
          h6: '18px'
        },
        
        // Text sizes
        textSizes: {
          small: '12px',  // Override default 14px
          base: '14px',   // Override default 16px
          large: '16px'   // Override default 18px
        }
      }
    }
  ]
};
```

### Per-Component Configuration

```typescript
@Component({
  providers: [
    {
      provide: CmmTypographyConfigService,
      useValue: {
        copyable: true,  // All typography in this component is copyable by default
        headingSizes: {
          h1: '48px'  // Larger h1 in this component
        }
      }
    }
  ]
})
export class SpecialComponent {}
```

---

## Complete Examples

### Example 1: Article Header

```html
<article class="article-header">
  <!-- Main title - copyable for sharing -->
  <h1 cmmHeading 
    [copyable]="true"
    (copy)="trackShare('title', $event)">
    Understanding Angular Typography
  </h1>
  
  <!-- Subtitle - secondary color -->
  <h2 cmmHeading 
    type="secondary"
    weight="normal">
    A comprehensive guide to text styling
  </h2>
  
  <!-- Meta info - muted -->
  <p cmmParagraph type="muted">
    Published on January 5, 2026 · 5 min read
  </p>
</article>
```

### Example 2: Editable Profile

```html
<div class="user-profile">
  <!-- Editable name -->
  <h2 cmmHeading 
    [editable]="isOwner"
    [copyable]="true"
    (contentChange)="updateName($event)">
    {{ userName }}
  </h2>
  
  <!-- Editable bio -->
  <p cmmParagraph 
    [editable]="isOwner"
    [ellipsis]="!expanded"
    [ellipsisRows]="3"
    [ellipsisExpandable]="true"
    (contentChange)="updateBio($event)">
    {{ userBio }}
  </p>
  
  <!-- Status with icon -->
  <span cmmText type="success">
    ✓ Active member since 2024
  </span>
</div>
```

### Example 3: Status Messages

```html
<div class="status-messages">
  <!-- Success -->
  <p cmmParagraph type="success">
    ✓ Your changes have been saved successfully!
  </p>
  
  <!-- Warning -->
  <p cmmParagraph type="warning">
    ⚠ Your session will expire in 5 minutes
  </p>
  
  <!-- Error -->
  <p cmmParagraph type="danger">
    ✕ Failed to save changes. Please try again.
  </p>
  
  <!-- Info -->
  <p cmmParagraph type="secondary">
    ℹ Tip: Use keyboard shortcuts to work faster
  </p>
</div>
```

### Example 4: Product Card

```html
<div class="product-card">
  <!-- Product name - copyable -->
  <h3 cmmHeading 
    [copyable]="true"
    tooltipText="Product name copied!">
    Premium Wireless Headphones
  </h3>
  
  <!-- Short description - truncated -->
  <p cmmParagraph 
    [ellipsis]="true"
    [ellipsisRows]="2"
    [ellipsisExpandable]="true">
    Experience crystal-clear audio with our premium wireless headphones. 
    Featuring active noise cancellation, 40-hour battery life, and 
    comfortable over-ear design perfect for all-day listening.
  </p>
  
  <!-- Price -->
  <span cmmText size="large" class="font-bold">
    $299.99
  </span>
  
  <!-- Stock status -->
  <span cmmText type="success" size="small">
    ✓ In Stock
  </span>
</div>
```

### Example 5: Form Labels

```html
<form class="registration-form">
  <!-- Required field label -->
  <label cmmTypography type="form-required" class="font-medium">
    Email Address
  </label>
  <input type="email" formControlName="email" />
  
  <!-- Optional field -->
  <label cmmTypography class="font-medium">
    Phone Number 
    <span cmmText type="muted" size="small">(Optional)</span>
  </label>
  <input type="tel" formControlName="phone" />
  
  <!-- Help text -->
  <p cmmParagraph type="muted" size="small">
    We'll never share your email with anyone else.
  </p>
</form>
```

### Example 6: Code Snippet (Copyable)

```html
<div class="code-snippet">
  <h4 cmmHeading size="small">Installation</h4>
  
  <pre>
    <code cmmTypography 
      [copyable]="true"
      tooltipText="Command copied!"
      copyText="npm install @angular/core">
      npm install @angular/core
    </code>
  </pre>
  
  <p cmmParagraph type="muted" size="small">
    Click the code to copy to clipboard
  </p>
</div>
```

### Example 7: Responsive Headings

```html
<section class="responsive-section">
  <!-- Automatically responsive (smaller on mobile) -->
  <h1 cmmHeading>
    Large Title
  </h1>
  
  <!-- Custom responsive sizes -->
  <h2 cmmHeading 
    [fontSize]="isMobile ? '20px' : '28px'">
    Responsive Subtitle
  </h2>
  
  <p cmmParagraph>
    Content automatically adjusts for mobile devices
  </p>
</section>
```

---

## API Reference

### Base Typography Directive (`cmmTypography`)

| Input | Type | Default | Description |
|-------|------|---------|-------------|
| `type` | `'default' \| 'secondary' \| 'success' \| 'warning' \| 'danger' \| 'muted' \| 'form-required'` | `'default'` | Semantic type/color variant |
| `copyable` | `boolean` | `false` | Enable click-to-copy |
| `editable` | `boolean` | `false` | Enable inline editing |
| `ellipsis` | `boolean` | `false` | Enable text truncation |
| `disabled` | `boolean` | `false` | Disable interactions |

**Outputs:**
- `contentChange: EventEmitter<string>` - Emits new content on edit
- `copy: EventEmitter<string>` - Emits copied text

### Heading Directive (`cmmHeading`)

Used on `h1-h6` elements. Inherits all `cmmTypography` inputs plus:

| Input | Type | Default | Description |
|-------|------|---------|-------------|
| `level` | `1 \| 2 \| 3 \| 4 \| 5 \| 6` | auto-detected | Heading level |
| `weight` | `'normal' \| 'medium' \| 'semibold' \| 'bold'` | `'semibold'` | Font weight |
| `fontSize` | `string` | varies | Custom font size |

### Text/Paragraph Directive (`cmmParagraph`, `cmmText`)

Used on `p` (paragraph) and `span` (inline text). Inherits all `cmmTypography` inputs plus:

| Input | Type | Default | Description |
|-------|------|---------|-------------|
| `size` | `'small' \| 'base' \| 'large'` | `'base'` | Predefined size |
| `fontSize` | `string` | `undefined` | Custom font size |

### Copyable Inputs

| Input | Type | Default | Description |
|-------|------|---------|-------------|
| `copyText` | `string` | element text | Custom text to copy |
| `tooltipText` | `string` | `'Copied!'` | Tooltip message |
| `tooltipDuration` | `number` | `2000` | Tooltip duration (ms) |
| `tooltipPosition` | `'top' \| 'bottom' \| 'left' \| 'right'` | `'bottom'` | Tooltip position |

### Ellipsis Inputs

| Input | Type | Default | Description |
|-------|------|---------|-------------|
| `ellipsisRows` | `number` | `1` | Max lines before truncate |
| `ellipsisExpandable` | `boolean` | `false` | Show expand button |
| `ellipsisSuffix` | `string` | `''` | Text after ellipsis |
| `ellipsisSymbol` | `string` | `'...'` | Ellipsis character(s) |

**Outputs:**
- `ellipsisChange: EventEmitter<boolean>` - Emits true when truncated

---

## Best Practices

### 1. ✅ Use Semantic HTML

```html
<!-- ✅ Good -->
<h1 cmmHeading>Main Title</h1>
<p cmmParagraph>Paragraph text</p>

<!-- ❌ Bad -->
<div cmmTypography>Title</div>
<span cmmTypography>Paragraph</span>
```

### 2. ✅ Leverage Type Variants

```html
<!-- ✅ Good - semantic meaning -->
<span cmmText type="success">✓ Saved</span>
<span cmmText type="danger">✕ Error</span>

<!-- ❌ Bad - manual styling -->
<span cmmText style="color: green">Saved</span>
```

### 3. ✅ Use Ellipsis for Long Content

```html
<!-- ✅ Good - prevents layout breaking -->
<p cmmParagraph [ellipsis]="true" [ellipsisRows]="3">
  {{ longDescription }}
</p>

<!-- ❌ Bad - might overflow -->
<p cmmParagraph>{{ longDescription }}</p>
```

### 4. ✅ Make Shareable Content Copyable

```html
<!-- ✅ Good - easy to share -->
<code cmmTypography [copyable]="true">
  npm install package-name
</code>

<h1 cmmHeading [copyable]="true">
  {{ articleTitle }}
</h1>
```

### 5. ✅ Use Responsive Sizes

```html
<!-- ✅ Good - automatically responsive -->
<h1 cmmHeading>Responsive Heading</h1>

<!-- ✅ Good - custom responsive logic -->
<h2 cmmHeading [fontSize]="isMobile ? '20px' : '28px'">
  Custom Responsive
</h2>
```

### 6. ✅ Combine Features Wisely

```html
<!-- ✅ Good - editable and copyable -->
<h2 cmmHeading 
  [editable]="canEdit"
  [copyable]="true">
  Flexible Heading
</h2>

<!-- ❌ Questionable - editable with ellipsis -->
<p cmmParagraph 
  [editable]="true"
  [ellipsis]="true">
  <!-- Editing truncated text is confusing -->
</p>
```

### 7. ✅ Provide Feedback

```html
<!-- ✅ Good - user knows what happened -->
<span cmmText 
  [copyable]="true"
  (copy)="showNotification('Copied!')">
  Copy me
</span>

<h2 cmmHeading 
  [editable]="true"
  (contentChange)="saveAndNotify($event)">
  Edit me
</h2>
```

### 8. ✅ Use Form Required Type

```html
<!-- ✅ Good - clear required indicator -->
<label cmmTypography type="form-required">
  Email Address
</label>

<!-- ❌ Bad - manual asterisk -->
<label cmmTypography>
  Email Address *
</label>
```

### 9. ✅ Consistent Sizing

```html
<!-- ✅ Good - use predefined sizes -->
<span cmmText size="small">Small text</span>
<span cmmText size="base">Normal text</span>
<span cmmText size="large">Large text</span>

<!-- ❌ Bad - random custom sizes -->
<span cmmText fontSize="15.5px">Odd size</span>
```

### 10. ✅ Dark Mode Awareness

```html
<!-- ✅ Good - automatically adapts -->
<h1 cmmHeading>Auto dark mode</h1>
<p cmmParagraph type="muted">Adapts to theme</p>

<!-- ❌ Bad - hardcoded colors -->
<h1 style="color: #000">Always black</h1>
```

---

**Last Updated:** January 5, 2026  
**Version:** 2.0.0  
**Angular Version:** 19+
