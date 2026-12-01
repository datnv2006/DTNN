export enum UserTypeEnums {
  Vnaomo = 'VNAMO',
  Ldap = 'LDAP',
  Mo = 'MO',
  Viags = 'VIAGS',
}
export interface SubSystemItem {
  key: string;
  value: string;
  code: UserTypeEnums;
}

export const USER_TYPE_CONSTANT_SAVED = 'USER_TYPE_CONSTANT_SAVED';
export const USER_TYPE_LIST: {
  key: string;
  value: string;
  code: UserTypeEnums;
}[] = [
  { key: '1', value: 'LDAP User', code: UserTypeEnums.Ldap },
  { key: '2', value: 'VIAGS', code: UserTypeEnums.Viags },
  { key: '3', value: 'Vasco', code: UserTypeEnums.Vnaomo },
  { key: '4', value: 'Local User', code: UserTypeEnums.Mo },
];

export const CALLBACK_URL = 'CALLBACK_URL';

export interface ChangePasswordBody {
  currentPassword: string;
  newPassword: string;
  confirmPassword: string;
}
