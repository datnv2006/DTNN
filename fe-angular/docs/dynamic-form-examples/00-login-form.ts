import { Validators } from '@angular/forms';
import { DynamicFieldTypes } from '../../../repo-primeng-wrapper-component/src/app/components/dynamic-form/public-api';

export const LoginFormExample = [
  {
    key: 'username',
    label: 'Username',
    placeholder: 'Enter your username',
    type: DynamicFieldTypes.TEXT,
    value: null,
    group: 1,
    isRequired: true,
    props: {
      styleClass: 'w-full',
    },
    classes: {
      wrapper: 'flex flex-col w-full',
      control: 'w-full flex-1',
      label: 'mb-2',
    },
    validators: [
      Validators.required,
      Validators.minLength(3),
      Validators.maxLength(10),
    ],
  },
  {
    key: 'password',
    label: 'Password',
    placeholder: 'Enter your password',
    type: DynamicFieldTypes.PASSWORD,
    value: null,
    classes: {
      wrapper: 'flex flex-col w-full',
      control: 'flex-1 block',
      label: 'mb-2',
    },
    props: {
      styleClass: 'w-full ng-invalid ng-dirty',
      toggleMask: true,
      fluid: true
    },
    group: 2,
    isRequired: true,
    validators: [Validators.required],
  },
  {
    key: 'rememberMe',
    label: 'Remember Me',
    type: DynamicFieldTypes.CHECKBOX,
    group: 3,
    value: false,
    classes: {
      wrapper: 'flex items-center flex-row-reverse gap-4',
      control: 'rounded',
      label: 'mt-1',
    },
    props: {},
  },
];
