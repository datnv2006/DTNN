import { Validators } from '@angular/forms';
import { DynamicFormItem, DynamicFieldTypes, DatepickerProps } from '@cdtnn-core/ui';

/**
 * EXAMPLE 2: Multi-Column Layout
 *
 * This example demonstrates:
 * - Grouping fields into rows
 * - Multi-column layouts (2, 3, 4 columns)
 * - Group labels (section headers)
 * - Field ordering within groups
 *
 * Key Concepts:
 * - group: Fields with same group ID appear in same row
 * - groupCols: Number of columns in the row (1, 2, 3, or 4)
 * - groupLabel: Header text for the group (shown once)
 * - colSpan: How many columns a field should occupy (default: 1)
 */

export const MULTI_COLUMN_FORM: DynamicFormItem[] = [
  /**
   * GROUP 1: Account Information (2 Columns)
   *
   * All fields with group='account' will be in the same section
   * groupCols=2 creates a 2-column layout
   * groupLabel appears as a section header (only on first field)
   */
  {
    key: 'username',
    type: DynamicFieldTypes.TEXT,
    label: 'Username',
    placeholder: 'Choose username',
    isRequired: true,
    // GROUP CONFIGURATION
    group: 'account', // Group identifier
    groupLabel: 'Account Information', // Section header (shows once)
    order: 1,
    classes: {
      wrapper: 'flex flex-col gap-2 flex-1',
      label: 'text-sm font-semibold text-gray-700',
      control: 'w-full px-4 py-3 border border-gray-300 rounded-lg focus:ring-2 focus:ring-purple-500 focus:border-transparent transition-all duration-200',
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
    group: 'account', // Same group = same row
    order: 2, // Second in the row
    classes: {
      wrapper: 'flex flex-col gap-2 flex-1',
      label: 'text-sm font-semibold text-gray-700',
      control: 'w-full px-4 py-3 border border-gray-300 rounded-lg focus:ring-2 focus:ring-purple-500 focus:border-transparent transition-all duration-200',
    },
    props: {},
  },

  /**
   * GROUP 2: Personal Information (2 Columns)
   *
   * New group starts a new section
   */
  {
    key: 'firstName',
    type: DynamicFieldTypes.TEXT,
    label: 'First Name',
    isRequired: true,
    group: 'personal',
    groupLabel: 'Personal Information',
    order: 3,
    classes: {
      wrapper: 'flex flex-col gap-2 flex-1',
      label: 'text-sm font-semibold text-gray-700',
      control: 'w-full px-4 py-3 border border-gray-300 rounded-lg focus:ring-2 focus:ring-purple-500 focus:border-transparent transition-all duration-200',
    },
    validators: [Validators.required],
    props: {},
  },
  {
    key: 'lastName',
    type: DynamicFieldTypes.TEXT,
    label: 'Last Name',
    isRequired: true,
    group: 'personal',
    order: 4,
    classes: {
      wrapper: 'flex flex-col gap-2 flex-1',
      label: 'text-sm font-semibold text-gray-700',
      control: 'w-full px-4 py-3 border border-gray-300 rounded-lg focus:ring-2 focus:ring-purple-500 focus:border-transparent transition-all duration-200',
    },
    validators: [Validators.required],
    props: {},
  },
  {
    key: 'dateOfBirth',
    type: DynamicFieldTypes.DATE,
    label: 'Date of Birth',
    isRequired: true,
    props: {
      showTime: false,
      dateFormat: 'dd/mm/yy',
      styleClass: 'w-full',
      placeholder: 'Date of Birth',
      selectionMode: 'range'
    } as DatepickerProps,
    value: [],
    group: 'personal',
    order: 5,
    classes: {
      wrapper: 'flex flex-col gap-2 flex-1',
      label: 'text-sm font-semibold text-gray-700',
      control: 'w-full',
    },
    validators: [Validators.required],
  },
  {
    key: 'gender',
    type: DynamicFieldTypes.SELECT,
    label: 'Gender',
    group: 'personal',
    order: 6,
    classes: {
      wrapper: 'flex flex-col gap-2 flex-1',
      label: 'text-sm font-semibold text-gray-700',
      control: 'w-full',
    },
    validators: [Validators.required],
    props: {
      options: [
        { label: 'Male', value: 'M' },
        { label: 'Female', value: 'F' },
        { label: 'Other', value: 'O' },
      ],
      styleClass: 'w-full',
      placeholder: 'Select Gender',
    },
    disabledWhen: (formValue) => formValue.deliveryMethod !== 'overnight',
  },

  /**
   * GROUP 3: Address (Mixed Column Spans)
   *
   * Demonstrates:
   * - Full-width field (no columns specified)
   * - 3-column layout
   * - Custom column spanning
   */
  {
    key: 'street',
    type: DynamicFieldTypes.TEXT,
    label: 'Street Address',
    placeholder: '123 Main Street',
    group: 'address',
    groupLabel: 'Address Information',
    // No groupCols = takes full width
    order: 7,
    classes: {
      wrapper: 'flex flex-col gap-2',
      label: 'text-sm font-semibold text-gray-700',
      control: 'w-full px-4 py-3 border border-gray-300 rounded-lg focus:ring-2 focus:ring-purple-500 focus:border-transparent transition-all duration-200',
    },
    props: {},
  },
  {
    key: 'city',
    type: DynamicFieldTypes.TEXT,
    label: 'City',
    placeholder: 'New York',
    group: 'address',
    order: 8,
    classes: {
      wrapper: 'flex flex-col gap-2 flex-1',
      label: 'text-sm font-semibold text-gray-700',
      control: 'w-full px-4 py-3 border border-gray-300 rounded-lg focus:ring-2 focus:ring-purple-500 focus:border-transparent transition-all duration-200',
    },
    props: {},
  },
  {
    key: 'state',
    type: DynamicFieldTypes.SELECT,
    label: 'State',
    group: 'address',
    order: 9,
    classes: {
      wrapper: 'flex flex-col gap-2 flex-1',
      label: 'text-sm font-semibold text-gray-700',
      control: 'w-full',
    },
    validators: [Validators.required],
    props: {
      options: [
        { label: 'California', value: 'CA' },
        { label: 'New York', value: 'NY' },
        { label: 'Texas', value: 'TX' },
      ],
      styleClass: 'w-full',
      placeholder: 'Select State',
    },
  },
  {
    key: 'district',
    type: DynamicFieldTypes.MULTISELECT,
    label: 'District',
    group: 'address',
    order: 13,
    classes: {
      wrapper: 'flex flex-col gap-2 flex-1',
      label: 'text-sm font-semibold text-gray-700',
      control: 'w-full',
    },
    validators: [Validators.required],
    props: {
      options: [
        { label: 'District 1', value: 'D1' },
        { label: 'District 2', value: 'D2' },
        { label: 'District 3', value: 'D3' },
      ],
      styleClass: 'w-full',
      placeholder: 'Select District',
    },
  },
  {
    key: 'zipCode',
    type: DynamicFieldTypes.TEXT,
    label: 'ZIP Code',
    placeholder: '10001',
    validators: [Validators.pattern(/^\d{5}$/)],
    group: 'address',
    order: 10,
    classes: {
      wrapper: 'flex flex-col gap-2 flex-1',
      label: 'text-sm font-semibold text-gray-700',
      control: 'w-full px-4 py-3 border border-gray-300 rounded-lg focus:ring-2 focus:ring-purple-500 focus:border-transparent transition-all duration-200',
    },
    props: {},
  },

  /**
   * GROUP 4: Lazy Loading Dropdowns
   *
   * Demonstrates SELECT_LAZY and MULTISELECT_LAZY for large datasets
   * with virtual scrolling and lazy loading capabilities
   * 
   * Note: In a real application, you would:
   * 1. Start with initial page of items (e.g., first 20)
   * 2. Load more as user scrolls (handleLazyLoadMore)
   * 3. Filter from server on search (handleLazyFilter)
   * 4. Update items array dynamically based on API responses
   */
  {
    key: 'countryLazy',
    type: DynamicFieldTypes.SELECT_LAZY,
    label: 'Country (Lazy Select)',
    group: 'lazyDropdowns',
    groupLabel: 'Lazy Loading Dropdowns',
    isRequired: true,
    order: 10.5,
    classes: {
      wrapper: 'flex flex-col gap-2 flex-1',
      label: 'text-sm font-semibold text-gray-700',
      control: 'w-full',
    },
    validators: [Validators.required],
    props: (() => {
      // Simulate large dataset - only load first page initially
      const TOTAL_COUNTRIES = 1000;
      const PAGE_SIZE = 20;
      let currentPage = 1;
      let currentItems = Array.from({ length: PAGE_SIZE }, (_, i) => ({
        label: `Country ${i + 1}`,
        value: `country-${i + 1}`,
        code: `C${String(i + 1).padStart(4, '0')}`,
      }));
      
      return {
        items: currentItems,
        totalItems: TOTAL_COUNTRIES,
        itemPerPage: PAGE_SIZE,
        itemHeight: 40,
        placeholder: 'Select a country (1000 available)',
        filter: true,
        showClear: true,
        maxLengthFilter: 50,
        appendOnly: true, // Append new items when loading more
        isLoading: false,
        
        handleLazyItemClick: (item: any) => {
          console.log('✅ Selected country:', item);
        },
        
        handleLazyFilter: (filterValue: string) => {
          console.log('🔍 Filter country:', filterValue);
          
          // In real app, call API with filter:
          // this.apiService.searchCountries(filterValue).subscribe(results => {
          //   currentItems = results;
          //   // Update props.items with filtered results
          // });
          
          // Simulate filtering from full dataset
          const startIndex = 0;
          const filteredItems = Array.from({ length: PAGE_SIZE }, (_, i) => ({
            label: `${filterValue} Country ${i + 1}`,
            value: `filtered-${i + 1}`,
            code: `FC${i + 1}`,
          }));
          
          currentItems = filteredItems;
          currentPage = 1;
          console.log('📋 Filtered results:', filteredItems.length, 'items');
        },
        
        handleLazyLoadMore: (event: any) => {
          console.log('📥 Load more countries - Event:', event);
          
          // In real app, fetch next page from API:
          // const nextPage = currentPage + 1;
          // this.apiService.getCountries(nextPage, PAGE_SIZE).subscribe(newItems => {
          //   currentItems = [...currentItems, ...newItems];
          //   // Update props.items
          // });
          
          // Simulate loading next page
          currentPage++;
          const startIndex = (currentPage - 1) * PAGE_SIZE;
          const newItems = Array.from({ length: PAGE_SIZE }, (_, i) => ({
            label: `Country ${startIndex + i + 1}`,
            value: `country-${startIndex + i + 1}`,
            code: `C${String(startIndex + i + 1).padStart(4, '0')}`,
          }));
          
          currentItems = [...currentItems, ...newItems];
          console.log(`📦 Loaded page ${currentPage}, total items: ${currentItems.length}/${TOTAL_COUNTRIES}`);
        },
      };
    })(),
  },
  {
    key: 'skillsLazy',
    type: DynamicFieldTypes.MULTISELECT_LAZY,
    label: 'Skills (Lazy Multi-select)',
    group: 'lazyDropdowns',
    order: 10.6,
    isRequired: true,
    classes: {
      wrapper: 'flex flex-col gap-2 flex-1',
      label: 'text-sm font-semibold text-gray-700',
      control: 'w-full',
    },
    validators: [Validators.required],
    props: (() => {
      // Simulate large dataset - only load first page initially
      const TOTAL_SKILLS = 500;
      const PAGE_SIZE = 15;
      let currentPage = 1;
      let currentItems = Array.from({ length: PAGE_SIZE }, (_, i) => ({
        label: `Skill ${i + 1}`,
        value: `skill-${i + 1}`,
        active: false,
      }));
      
      return {
        items: currentItems,
        totalItems: TOTAL_SKILLS,
        itemPerPage: PAGE_SIZE,
        itemHeight: 40,
        placeholder: 'Select skills (500 available)',
        filter: true,
        showCheckAll: false, // Disable for lazy loading to avoid confusion
        checkAll: false,
        hasApplyLazyLoad: true,
        maxLength: 50,
        isLoading: false,
        
        handleCheckboxItemClick: (selectedItems: any[]) => {
          console.log('✅ Selected skills:', selectedItems?.length, 'items');
          console.log('📋 Selected:', selectedItems?.map(s => s.label));
        },
        
        handleCheckAll: (checkAll: boolean) => {
          console.log('☑️ Check all skills:', checkAll);
          // Note: With lazy loading, "check all" should only apply to loaded items
          // or require loading all items first
        },
        
        handleCheckboxFilter: (filterValue: string) => {
          console.log('🔍 Filter skills:', filterValue);
          
          // In real app, call API with filter:
          // this.apiService.searchSkills(filterValue).subscribe(results => {
          //   currentItems = results.map(r => ({ ...r, active: false }));
          //   // Update props.items with filtered results
          // });
          
          // Simulate filtering
          const filteredItems = Array.from({ length: PAGE_SIZE }, (_, i) => ({
            label: `${filterValue} Skill ${i + 1}`,
            value: `filtered-skill-${i + 1}`,
            active: false,
          }));
          
          currentItems = filteredItems;
          currentPage = 1;
          console.log('📋 Filtered skills:', filteredItems.length, 'items');
        },
        
        // Load more items as user scrolls
        handleLazyLoadMore: (event: any) => {
          console.log('📥 Load more skills - Event:', event);
          
          // In real app, fetch next page:
          // const nextPage = currentPage + 1;
          // this.apiService.getSkills(nextPage, PAGE_SIZE).subscribe(newSkills => {
          //   const newItems = newSkills.map(s => ({ ...s, active: false }));
          //   currentItems = [...currentItems, ...newItems];
          //   // Update props.items
          // });
          
          // Simulate loading next page
          currentPage++;
          const startIndex = (currentPage - 1) * PAGE_SIZE;
          const newItems = Array.from({ length: PAGE_SIZE }, (_, i) => ({
            label: `Skill ${startIndex + i + 1}`,
            value: `skill-${startIndex + i + 1}`,
            active: false,
          }));
          
          currentItems = [...currentItems, ...newItems];
          console.log(`📦 Loaded page ${currentPage}, total items: ${currentItems.length}/${TOTAL_SKILLS}`);
        },
      };
    })(),
  },

  /**
   * GROUP 5: Contact Information
   */
  {
    key: 'extension',
    type: DynamicFieldTypes.TEXT,
    label: 'Ext.',
    placeholder: '123',
    group: 'contact',
    order: 12,
    classes: {
      wrapper: 'flex flex-col gap-2 flex-1',
      label: 'text-sm font-semibold text-gray-700',
      control: 'w-full px-4 py-3 border border-gray-300 rounded-lg focus:ring-2 focus:ring-purple-500 focus:border-transparent transition-all duration-200',
    },
    validators: [Validators.required],
    visibleWhen: (formValue) => formValue.deliveryMethod !== 'overnight',
    props: {},
  },
  {
    key: 'deliveryMethod',
    type: DynamicFieldTypes.RADIO,
    label: 'Delivery Method',
    options: [
      { label: 'Standard Shipping (5-7 days)', value: 'standard' },
      { label: 'Express Shipping (2-3 days)', value: 'express' },
      { label: 'Overnight (Next day)', value: 'overnight' },
    ],
    value: '', // Default selection
    hint: 'Radio buttons for single choice',
    order: 14,
    props: {},
    classes: {
      wrapper: 'flex flex-col mt-4 gap-2 p-4 bg-purple-50 rounded-lg border border-purple-100 w-full',
      label: 'text-sm font-semibold text-gray-700 mb-2',
      control: '',
    },
    validators: [Validators.required],
  },

  /**
   * GROUP 5: Additional Information (All Field Types)
   *
   * Demonstrates all available field types
   */
  {
    key: 'password',
    type: DynamicFieldTypes.PASSWORD,
    label: 'Password',
    placeholder: 'Enter secure password',
    isRequired: true,
    group: 'security',
    groupLabel: 'Security & Preferences',
    order: 15,
    classes: {
      wrapper: 'flex flex-col gap-2 flex-1',
      label: 'text-sm font-semibold text-gray-700',
      control: 'w-full px-4 py-3 border border-gray-300 rounded-lg focus:ring-2 focus:ring-purple-500 focus:border-transparent transition-all duration-200',
    },
    validators: [Validators.required, Validators.minLength(8)],
    props: {},
  },
  {
    key: 'confirmPassword',
    type: DynamicFieldTypes.PASSWORD,
    label: 'Confirm Password',
    placeholder: 'Re-enter password',
    isRequired: true,
    group: 'security',
    order: 16,
    classes: {
      wrapper: 'flex flex-col gap-2 flex-1',
      label: 'text-sm font-semibold text-gray-700',
      control: 'w-full px-4 py-3 border border-gray-300 rounded-lg focus:ring-2 focus:ring-purple-500 focus:border-transparent transition-all duration-200',
    },
    validators: [Validators.required],
    props: {},
  },
  {
    key: 'enableNotifications',
    type: DynamicFieldTypes.SWITCH,
    label: 'Enable Email Notifications',
    value: true,
    group: 'preferences',
    groupLabel: 'Notification Preferences',
    order: 17,
    classes: {
      wrapper: 'flex flex-col gap-2 flex-1',
      label: 'text-sm font-semibold text-gray-700',
      control: '',
    },
    props: {},
  },
  {
    key: 'enableSMS',
    type: DynamicFieldTypes.SWITCH,
    label: 'Enable SMS Alerts',
    value: false,
    group: 'preferences',
    order: 18,
    classes: {
      wrapper: 'flex flex-col gap-2 flex-1',
      label: 'text-sm font-semibold text-gray-700',
      control: '',
    },
    props: {},
  },
  {
    key: 'acceptTerms',
    type: DynamicFieldTypes.CHECKBOX,
    label: 'I accept the terms and conditions',
    value: false,
    isRequired: true,
    group: 'agreements',
    groupLabel: 'Legal Agreements',
    order: 19,
    classes: {
      wrapper: 'flex flex-col gap-2',
      label: 'text-sm font-semibold text-gray-700',
      control: '',
    },
    validators: [Validators.requiredTrue],
    props: {},
  },
  {
    key: 'acceptPrivacy',
    type: DynamicFieldTypes.CHECKBOX,
    label: 'I agree to the privacy policy',
    value: false,
    isRequired: true,
    group: 'agreements',
    order: 20,
    classes: {
      wrapper: 'flex flex-col gap-2',
      label: 'text-sm font-semibold text-gray-700',
      control: '',
    },
    validators: [Validators.requiredTrue],
    props: {},
  },
  {
    key: 'subscribeNewsletter',
    type: DynamicFieldTypes.CHECKBOX,
    label: 'Subscribe to our newsletter',
    value: false,
    group: 'agreements',
    order: 21,
    classes: {
      wrapper: 'flex flex-col gap-2',
      label: 'text-sm font-semibold text-gray-700',
      control: '',
    },
    props: {},
  },
  {
    key: 'comments',
    type: DynamicFieldTypes.TEXTAREA,
    label: 'Additional Comments',
    placeholder: 'Enter any additional information...',
    group: 'comments',
    groupLabel: 'Additional Information',
    order: 22,
    classes: {
      wrapper: 'flex flex-col gap-2 w-full',
      label: 'text-sm font-semibold text-gray-700',
      control: 'w-full px-4 py-3 border border-gray-300 rounded-lg focus:ring-2 focus:ring-purple-500 focus:border-transparent transition-all duration-200 min-h-[120px]',
    },
    props: {
      rows: 4,
      maxLength: 500,
    },
  },
  {
    key: 'attachments',
    type: DynamicFieldTypes.FILE,
    label: 'Upload Documents',
    group: 'additional',
    order: 23,
    classes: {
      wrapper: 'flex flex-col w-full gap-2',
      label: 'text-sm font-semibold text-gray-700',
      control: 'w-full',
    },
    props: {
      accept: '.pdf,.doc,.docx,.jpg,.png',
      maxFileSize: 5242880, // 5MB
      multiple: true,
    },
  },
];

/**
 * LAYOUT EXPLANATION:
 *
 * Account Section (2 columns):
 * [Username      ] [Email         ]
 *
 * Personal Section (2 columns):
 * [First Name    ] [Last Name     ]
 * [Date of Birth ] [Gender        ]
 *
 * Address Section (mixed):
 * [Street Address (full width)    ]
 * [City ] [State ] [District ] [ZIP Code]
 *
 * Lazy Loading Dropdowns Section (2 columns):
 * [Country (Lazy Select)] [Skills (Lazy Multi-select)]
 *
 * Contact Section:
 * [Extension     ]
 *
 * Delivery Section:
 * [Delivery Method (Radio buttons)]
 *
 * Security Section (2 columns):
 * [Password      ] [Confirm Password]
 *
 * Preferences Section (2 columns):
 * [Enable Notifications] [Enable SMS]
 *
 * Legal Agreements Section (stacked):
 * [√] Accept Terms
 * [√] Accept Privacy
 * [ ] Subscribe Newsletter
 *
 * Additional Information Section:
 * [Comments (Textarea - full width)]
 * [Upload Documents (File upload)]
 *
 * FIELD TYPES DEMONSTRATED:
 * ✓ TEXT - username, email, firstName, lastName, street, city, extension, zipCode
 * ✓ PASSWORD - password, confirmPassword
 * ✓ DATE - dateOfBirth
 * ✓ SELECT - gender, state
 * ✓ MULTISELECT - district
 * ✓ SELECT_LAZY - countryLazy (with virtual scrolling, filter, lazy loading)
 * ✓ MULTISELECT_LAZY - skillsLazy (with checkboxes, virtual scrolling, lazy loading)
 * ✓ RADIO - deliveryMethod
 * ✓ SWITCH - enableNotifications, enableSMS
 * ✓ CHECKBOX - acceptTerms, acceptPrivacy, subscribeNewsletter
 * ✓ TEXTAREA - comments
 * ✓ FILE - attachments
 *
 * LAZY LOADING FEATURES:
 * - Virtual scrolling for performance with large datasets
 * - Filter/search capability
 * - Event handlers: handleLazyItemClick, handleLazyFilter, handleLazyLoadMore
 * - Event handlers for multiselect: handleCheckboxItemClick, handleCheckAll, handleCheckboxFilter
 * - Pagination support with itemPerPage
 * - Custom item height for optimal rendering
 *
 * RESPONSIVE BEHAVIOR:
 * The grid automatically adjusts to screen size.
 * On mobile, columns stack vertically for better UX.
 */
