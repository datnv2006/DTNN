export const USERS_REQUEST_ID = {
  SEARCH: 'KEYCLOAK_USER_SEARCH',
  DETAIL: 'KEYCLOAK_USER_DETAIL',
  CREATE: 'KEYCLOAK_USER_CREATE',
  UPDATE: 'KEYCLOAK_USER_UPDATE',
  DELETE: 'KEYCLOAK_USER_DELETE',
  POSITIONS: 'KEYCLOAK_USER_POSITIONS',
  ORG_UNITS: 'KEYCLOAK_USER_ORG_UNITS',
} as const;

export const USERS_DEFAULT_PAGE_SIZE = 10;
export const USERS_PAGE_SIZE_OPTIONS = [
  { value: 10, label: '10' },
  { value: 20, label: '20' },
  { value: 50, label: '50' },
];

export const USERS_DEFAULT_SORT = {
  sortField: 'username',
  sortDirection: 'ASC',
} as const;
