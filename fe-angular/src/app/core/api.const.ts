const cdtnnManagerServiceContextPath = '/manager-service/cdtnn-manager';
const params = 'page={page}&pageSize={pageSize}';
export const api = {
  login: `${cdtnnManagerServiceContextPath}/auth/sso/login?redirectUri={redirectUri}`, // step 01: get code
  loginWithCode: `${cdtnnManagerServiceContextPath}/auth/sso/callback?code={code}&state={state}`, // step 02: get token by code
  logout: `${cdtnnManagerServiceContextPath}/api/v1/users/logout`,
  refreshToken: `${cdtnnManagerServiceContextPath}/auth/refresh-token`,
  changePassword: `${cdtnnManagerServiceContextPath}/keycloak/password/change`,

  // system management
  systemsAdmin: {
    getAllSystems: `${cdtnnManagerServiceContextPath}/api/v1/roles/systems`,
  },

  // roles management
  roles: {
    searchRoles: `${cdtnnManagerServiceContextPath}/api/v1/roles/search?${params}`,
    getRolesBySystemCode: `${cdtnnManagerServiceContextPath}/api/v1/roles/system/{systemCode}`,
    getAllActiveRoles: `${cdtnnManagerServiceContextPath}/api/v1/roles/active`,
    getRoleDetailWithGroupedPermissions: `${cdtnnManagerServiceContextPath}/api/v1/roles/{roleId}/detail`,
    createRole: `${cdtnnManagerServiceContextPath}/api/v1/roles`,
    getPermissionsByRoleId: `${cdtnnManagerServiceContextPath}/api/v1/roles/{roleId}/permissions`,
  },
  // permissions management
  permissions: {
    searchPermissions: `${cdtnnManagerServiceContextPath}/api/v1/permissions/search?${params}`,
    getAllPermissions: `${cdtnnManagerServiceContextPath}/api/v1/permissions/all`,
    getPermissionById: `${cdtnnManagerServiceContextPath}/api/v1/permissions/{id}`,
    createPermission: `${cdtnnManagerServiceContextPath}/api/v1/permissions`,
    updatePermission: `${cdtnnManagerServiceContextPath}/api/v1/permissions/{id}`,
    deletePermission: `${cdtnnManagerServiceContextPath}/api/v1/permissions/{id}`,
  },
};
