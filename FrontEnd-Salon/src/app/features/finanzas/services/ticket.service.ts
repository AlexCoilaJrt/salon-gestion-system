import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';
import { environment } from '../../../../environments/environment';

export interface TicketDetalleResponse {
  id: number;
  cantidad: number;
  precioUnitario: number;
  subtotal: number;
  servicioId?: number;
  servicioNombre?: string;
  duracionMinutos?: number;
  duracionSubtotalMinutos?: number;
  productoId?: number;
  productoNombre?: string;
  empleadoId?: number;
  empleadoNombreCompleto?: string;
  empleadoEspecialidades?: string[];
}

export interface TicketResponse {
  id: number;
  fechaEmision: string;
  fechaInicioAtencion?: string;
  fechaFinAtencion?: string;
  duracionTotalMinutos?: number;
  estado?: string;
  metodoPago: string;
  total: number;
  clienteId?: number;
  clienteNombreCompleto?: string;
  clienteDni?: string;
  clienteTelefono?: string;
  sesionCajaId: number;
  activo: boolean;
  detalles: TicketDetalleResponse[];
}

export interface FacturacionPageResponse {
  content: TicketResponse[];
  pageNumber: number;
  pageSize: number;
  totalElements: number;
  totalPages: number;
  isLast: boolean;
  totalFacturado: number;
  totalAnulado: number;
  cantidadEmitidos: number;
  cantidadAnulados: number;
}

@Injectable({
  providedIn: 'root'
})
export class TicketService {
  private http = inject(HttpClient);
  private apiUrl = `${environment.apiUrl}/operaciones/tickets`;

  obtenerTodosTickets(): Observable<TicketResponse[]> {
    return this.http.get<TicketResponse[]>(this.apiUrl);
  }

  obtenerFacturacionPaginada(filtros: {
    fechaInicio?: string;
    fechaFin?: string;
    search?: string;
    estado?: string;
    metodoPago?: string;
    page?: number;
    size?: number;
  }): Observable<FacturacionPageResponse> {
    let params = new HttpParams()
      .set('page', String(filtros.page ?? 0))
      .set('size', String(filtros.size ?? 10));
    if (filtros.fechaInicio) params = params.set('fechaInicio', filtros.fechaInicio);
    if (filtros.fechaFin) params = params.set('fechaFin', filtros.fechaFin);
    if (filtros.search && filtros.search.trim()) params = params.set('search', filtros.search.trim());
    if (filtros.estado && filtros.estado !== 'TODOS') params = params.set('estado', filtros.estado);
    if (filtros.metodoPago && filtros.metodoPago !== 'TODOS') params = params.set('metodoPago', filtros.metodoPago);
    return this.http.get<FacturacionPageResponse>(`${this.apiUrl}/facturacion`, { params });
  }

  obtenerTicketsPendientes(): Observable<TicketResponse[]> {
    return this.http.get<TicketResponse[]>(`${this.apiUrl}/pendientes`);
  }

  finalizarAtencionOrden(id: number): Observable<TicketResponse> {
    return this.http.put<TicketResponse>(`${this.apiUrl}/${id}/finalizar-atencion`, {});
  }

  emitirTicket(request: any): Observable<TicketResponse> {
    return this.http.post<TicketResponse>(this.apiUrl, request);
  }

  generarOrden(request: any): Observable<TicketResponse> {
    return this.http.post<TicketResponse>(`${this.apiUrl}/generar-orden`, request);
  }

  anularTicket(id: number): Observable<TicketResponse> {
    return this.http.put<TicketResponse>(`${this.apiUrl}/${id}/anular`, {});
  }
}
