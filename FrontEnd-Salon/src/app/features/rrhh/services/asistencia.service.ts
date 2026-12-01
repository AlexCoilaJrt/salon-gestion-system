import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';
import { environment } from '../../../../environments/environment';

export interface AsistenciaResponse {
  id: number;
  empleadoId: number;
  empleadoNombreCompleto: string;
  empleadoDni?: string;
  especialidades?: string;
  turnoNombre?: string;
  turnoHoraEntrada?: string;
  turnoHoraSalida?: string;
  turnoHoraInicioRefrigerio?: string;
  turnoHoraFinRefrigerio?: string;
  turnoTipoRefrigerio?: 'SIN_REFRIGERIO' | 'FLEXIBLE' | 'FIJO';
  turnoDuracionRefrigerioMinutos?: number;
  refrigerioMinutosTomados?: number;
  excesoRefrigerioMinutos?: number;
  turnoToleranciaMinutos?: number;
  origenMarcacion?: string;
  fecha: string;
  horaEntrada: string;
  horaInicioDescanso?: string;
  horaFinDescanso?: string;
  horaSalida?: string;
  tardanzaMinutos: number;
  tipo: string;
  observaciones?: string;
  horasTrabajadas?: string;
}

@Injectable({
  providedIn: 'root'
})
export class AsistenciaService {
  private http = inject(HttpClient);
  private apiUrl = `${environment.apiUrl}/rrhh/asistencias`;

  getReporte(inicio: string, fin: string): Observable<AsistenciaResponse[]> {
    let params = new HttpParams().set('inicio', inicio).set('fin', fin);
    return this.http.get<AsistenciaResponse[]>(this.apiUrl, { params });
  }

  marcarKiosko(dni: string): Observable<any> {
    return this.http.post<any>(`${this.apiUrl}/kiosko`, { dni });
  }
}
