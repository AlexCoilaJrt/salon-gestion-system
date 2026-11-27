import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { environment } from '../../../../environments/environment';

export interface Incentivo {
  id?: number;
  nombre: string;
  tipoIncentivo: string;
  valor: number;
  fechaInicio: string;
  fechaFin: string;
  estado?: boolean;
}

export interface LiquidacionResponse {
  empleadoId: number;
  empleadoNombreCompleto: string;
  sueldoFijo: number;
  totalVentas: number;
  totalComision: number;
  descuentosAdelantos: number;
  totalPagar: number;
}

export interface MonitorComisionPageResponse {
  content: MonitorComision[];
  pageNumber: number;
  pageSize: number;
  totalElements: number;
  totalPages: number;
  isLast: boolean;
  totalVentasPeriodo: number;
  totalComisionesPeriodo: number;
  totalSueldoFijoPeriodo?: number;
  empleadosConSueldoFijo?: number;
  empleadosConVentas: number;
  totalEmpleados: number;
  countTodos?: number;
  countSoloComision?: number;
  countHibrido?: number;
  countSoloFijo?: number;
}

export interface MonitorComision {
  empleadoId: number;
  empleadoNombreCompleto: string;
  enTurno: boolean;
  asistenciaActiva: boolean;
  basePorcentaje: number;
  baseMontoFijo: number;
  incentivosAplicados: any[];
  totalComisionPorcentaje: number;
  totalComisionMontoFijo: number;
  ventasHoy?: number;
  comisionesGanadasHoy?: number;
  sueldoFijoPeriodo?: number;
  gananciaTotalPeriodo?: number;
  tipoRemuneracion?: string;
  detallesServicios?: DetalleServicio[];
}

export interface DetalleServicio {
  ticketId?: number;
  servicioNombre: string;
  categoriaNombre: string;
  especialidadAplicada: string;
  tipoPago: string;
  porcentajeAplicado: number;
  precioCobrado: number;
  comisionGanada: number;
  fechaHora: string;
}

@Injectable({
  providedIn: 'root'
})
export class IncentivoService {

  private apiUrl = `${environment.apiUrl}/v1/incentivos`;

  constructor(private http: HttpClient) { }

  getIncentivos(): Observable<Incentivo[]> {
    return this.http.get<Incentivo[]>(this.apiUrl);
  }

  getMonitorComisiones(
    fechaInicio?: string, 
    fechaFin?: string, 
    search?: string, 
    page: number = 0, 
    size: number = 10,
    tipoRemuneracion?: string
  ): Observable<MonitorComisionPageResponse> {
    let url = `${this.apiUrl}/monitor?page=${page}&size=${size}`;
    if (fechaInicio && fechaFin) {
      url += `&fechaInicio=${fechaInicio}&fechaFin=${fechaFin}`;
    }
    if (search && search.trim()) {
      url += `&search=${encodeURIComponent(search.trim())}`;
    }
    if (tipoRemuneracion && tipoRemuneracion !== 'TODOS') {
      url += `&tipoRemuneracion=${encodeURIComponent(tipoRemuneracion)}`;
    }
    return this.http.get<MonitorComisionPageResponse>(url);
  }

  getLiquidaciones(fechaInicio: string, fechaFin: string): Observable<LiquidacionResponse[]> {
    return this.http.get<LiquidacionResponse[]>(`${this.apiUrl}/liquidaciones?fechaInicio=${fechaInicio}&fechaFin=${fechaFin}`);
  }

  createIncentivo(incentivo: Incentivo): Observable<Incentivo> {
    return this.http.post<Incentivo>(this.apiUrl, incentivo);
  }

  updateIncentivo(id: number, incentivo: Incentivo): Observable<Incentivo> {
    return this.http.put<Incentivo>(`${this.apiUrl}/${id}`, incentivo);
  }

  deleteIncentivo(id: number): Observable<void> {
    return this.http.delete<void>(`${this.apiUrl}/${id}`);
  }
}
