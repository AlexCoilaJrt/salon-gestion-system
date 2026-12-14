import { inject } from '@angular/core';
import { CanActivateFn, Router, ActivatedRouteSnapshot, RouterStateSnapshot } from '@angular/router';
import { AuthService } from '../services/auth.service';

export function isUserAdmin(user: any): boolean {
  const userRoles: any[] = user?.usuario?.roles || user?.roles || [];
  return userRoles.some(r => {
    const rolUpper = (typeof r === 'string' ? r : (r?.name || r?.nombre || '')).toUpperCase();
    return rolUpper === 'ADMIN' || rolUpper === 'ROLE_ADMIN' || rolUpper === 'ADMINISTRADOR' || rolUpper === 'ROLE_ADMINISTRADOR';
  });
}

/**
 * Determina la ruta inicial apropiada según el rol/permisos del usuario autenticado.
 * - ADMIN o usuarios con permiso de Dashboard/Reportes -> /dashboard
 * - Operador de Caja / Cajero -> /caja
 * - Operador solo Cartilla/POS -> /generar-orden
 * - Especialista / Agenda -> /agenda
 */
export function getDefaultRouteForUser(authService: AuthService): string {
  const user = authService.getCurrentUser();
  if (!user) return '/login';

  if (isUserAdmin(user)) {
    return '/dashboard';
  }

  const userPermissions: string[] = user?.permissions || [];
  if (userPermissions.includes('VER_REPORTES_DE_RENDIMIENTO')) {
    return '/dashboard';
  }
  if (userPermissions.includes('VER_CAJA')) {
    return '/caja';
  }
  if (userPermissions.includes('VER_PUNTO_DE_VENTA_POS')) {
    return '/generar-orden';
  }
  if (userPermissions.includes('VER_AGENDA_Y_CITAS')) {
    return '/agenda';
  }
  return '/login';
}

/**
 * Guardián de permisos dinámicos por ruta.
 * - Si el usuario es ADMIN, siempre tiene pase libre total.
 * - Para cualquier otro rol, valida si cuenta con el permiso dinámico requerido en route.data['permission'].
 * - Si no cuenta con el permiso, lo redirige a su pantalla principal permitida.
 */
export const permissionGuard: CanActivateFn = (route: ActivatedRouteSnapshot, state: RouterStateSnapshot) => {
  const authService = inject(AuthService);
  const router = inject(Router);

  // 1. Verificar autenticación
  if (!authService.isLoggedIn()) {
    return router.createUrlTree(['/login']);
  }

  const user = authService.getCurrentUser();
  const userPermissions: string[] = user?.permissions || [];

  // 2. REGLA CLAVE: El rol ADMIN siempre tiene acceso total a todos los módulos
  if (isUserAdmin(user)) {
    return true;
  }

  // 3. Permiso requerido configurado en la ruta
  const requiredPermission = route.data['permission'] as string | undefined;
  const alternativePermissions = route.data['permissions'] as string[] | undefined;

  // Si la ruta no exige ningún permiso, se permite el acceso
  if (!requiredPermission && (!alternativePermissions || alternativePermissions.length === 0)) {
    return true;
  }

  // 4. Validar dinámicamente si el rol del usuario cuenta con el permiso
  let hasAccess = false;
  if (requiredPermission && userPermissions.includes(requiredPermission)) {
    hasAccess = true;
  } else if (alternativePermissions && alternativePermissions.some(p => userPermissions.includes(p))) {
    hasAccess = true;
  }

  if (hasAccess) {
    return true;
  }

  // 5. Acceso denegado: redirigir a la ruta inicial permitida para este usuario
  const fallbackRoute = getDefaultRouteForUser(authService);
  console.warn(`[PermissionGuard] Acceso restringido a '${state.url}'. Requiere privilegio: ${requiredPermission || alternativePermissions?.join(', ')}. Redirigiendo a ${fallbackRoute}`);
  return router.createUrlTree([fallbackRoute]);
};
