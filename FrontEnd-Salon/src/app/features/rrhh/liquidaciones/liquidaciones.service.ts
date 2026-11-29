import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { environment } from '../../../../environments/environment';

export interface LiquidacionRequest {
  empleadoId: number;
  fechaInicio: string;
  fechaFin: string;
  totalVentas?: number;
  totalComision?: number;
  sueldoFijoProporcional?: number;
  descuentos?: number;
  totalAPagar: number;
  estado: string;
  diasAsistidos?: number;
}

export interface LiquidacionResponse {
  id: number;
  empleadoId: number;
  empleadoNombreCompleto: string;
  fechaInicio: string;
  fechaFin: string;
  diasAsistidos: number;
  sueldoFijoProporcional: number;
  totalVentas: number;
  totalComision: number;
  descuentosAdelantos: number;
  totalPagar: number;
  estado: string;
  fechaRegistro: string;
}

export interface DetalleLiquidacion {
  ticketId: number;
  fecha: string;
  tipo: 'SERVICIO' | 'PRODUCTO';
  descripcion: string;
  cliente: string;
  cantidad: number;
  precioUnitario: number;
  subtotal: number;
  comision: number;
}

@Injectable({
  providedIn: 'root'
})
export class LiquidacionesService {

  private apiUrl = `${environment.apiUrl}/rrhh/liquidaciones`;

  constructor(private http: HttpClient) { }

  crearLiquidacion(req: LiquidacionRequest): Observable<LiquidacionResponse> {
    return this.http.post<LiquidacionResponse>(this.apiUrl, req);
  }

  precalcularPeriodo(fechaInicio: string, fechaFin: string): Observable<LiquidacionResponse[]> {
    return this.http.post<LiquidacionResponse[]>(
      `${this.apiUrl}/precalcular?fechaInicio=${fechaInicio}&fechaFin=${fechaFin}`,
      {}
    );
  }

  obtenerTodas(): Observable<LiquidacionResponse[]> {
    return this.http.get<LiquidacionResponse[]>(this.apiUrl);
  }

  obtenerPorEmpleado(empleadoId: number): Observable<LiquidacionResponse[]> {
    return this.http.get<LiquidacionResponse[]>(`${this.apiUrl}/empleado/${empleadoId}`);
  }

  // Desglose de los servicios/productos que realizó el especialista en el periodo
  obtenerDetalle(empleadoId: number, fechaInicio: string, fechaFin: string): Observable<DetalleLiquidacion[]> {
    return this.http.get<DetalleLiquidacion[]>(
      `${environment.apiUrl}/v1/incentivos/liquidaciones/detalle?empleadoId=${empleadoId}&fechaInicio=${fechaInicio}&fechaFin=${fechaFin}`
    );
  }

  cambiarEstado(id: number, estado: string): Observable<LiquidacionResponse> {
    return this.http.patch<LiquidacionResponse>(`${this.apiUrl}/${id}/estado`, { estado });
  }
}
