import { Component, OnInit, OnDestroy, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { forkJoin } from 'rxjs';
import { AsistenciaService, AsistenciaResponse } from '../services/asistencia.service';
import { RrhhService, Empleado } from '../services/rrhh.service';
import { TableModule } from 'primeng/table';
import { ButtonModule } from 'primeng/button';
import { TagModule } from 'primeng/tag';
import { CalendarModule } from 'primeng/calendar';
import { ToastModule } from 'primeng/toast';
import { MessageService } from 'primeng/api';
import { BiometricoModalComponent } from '../biometrico-modal/biometrico-modal.component';

export interface MonitorTurnoEmpleado {
  empleadoId: number;
  nombreCompleto: string;
  dni: string;
  especialidades: string;
  turnoNombre: string;
  turnoHoraEntrada?: string;
  turnoHoraSalida?: string;
  turnoHoraInicioRefrigerio?: string;
  turnoHoraFinRefrigerio?: string;
  turnoToleranciaMinutos?: number;
  horaEntradaReal?: string;
  horaInicioDescansoReal?: string;
  horaFinDescansoReal?: string;
  horaSalidaReal?: string;
  tardanzaMinutos: number;
  horasTrabajadas: string;
  origenMarcacion?: string;
  estadoJornada: 'EN_JORNADA' | 'EN_REFRIGERIO' | 'FINALIZADO' | 'PENDIENTE' | 'SIN_TURNO';
  tipoAsistencia?: string;
  disponibilidadActual?: string;
}

@Component({
  selector: 'app-reporte-asistencia',
  standalone: true,
  imports: [CommonModule, FormsModule, TableModule, ButtonModule, TagModule, CalendarModule, ToastModule, BiometricoModalComponent],
  providers: [MessageService],
  templateUrl: './reporte-asistencia.component.html'
})
export class ReporteAsistenciaComponent implements OnInit, OnDestroy {
  private asistenciaService = inject(AsistenciaService);
  private rrhhService = inject(RrhhService);
  private refreshIntervalId: any = null;

  registros: AsistenciaResponse[] = [];
  empleadosActivos: Empleado[] = [];
  monitorHoy: MonitorTurnoEmpleado[] = [];
  consolidado: any[] = [];
  vistaActiva: 'hoy' | 'detallado' | 'consolidado' = 'hoy';
  loading: boolean = false;
  displayBiometricoModal: boolean = false;
  
  fechaInicio: Date = new Date();
  fechaFin: Date = new Date();
  hoyStr: string = '';

  ngOnInit() {
    this.actualizarHoyStr();

    // Por defecto, carga la última semana para el historial
    this.fechaInicio = new Date();
    this.fechaInicio.setDate(this.fechaInicio.getDate() - 7);
    this.fechaFin = new Date();
    this.loadReporte(false);

    // Seguimiento en tiempo real cada 5 segundos (silencioso, sin parpadeo)
    this.refreshIntervalId = setInterval(() => {
      if (!this.displayBiometricoModal) {
        this.actualizarHoyStr();
        this.loadReporte(true);
      }
    }, 5000);
  }

  ngOnDestroy() {
    if (this.refreshIntervalId) {
      clearInterval(this.refreshIntervalId);
      this.refreshIntervalId = null;
    }
  }

  private actualizarHoyStr() {
    const now = new Date();
    const yyyy = now.getFullYear();
    const mm = String(now.getMonth() + 1).padStart(2, '0');
    const dd = String(now.getDate()).padStart(2, '0');
    this.hoyStr = `${yyyy}-${mm}-${dd}`;
  }

  private toLocalDateStr(d: Date): string {
    const yyyy = d.getFullYear();
    const mm = String(d.getMonth() + 1).padStart(2, '0');
    const dd = String(d.getDate()).padStart(2, '0');
    return `${yyyy}-${mm}-${dd}`;
  }

  private ultimaHoraDeRegistro(r?: { horaEntrada?: string; horaInicioDescanso?: string; horaFinDescanso?: string; horaSalida?: string }): string {
    if (!r) return '';
    return r.horaSalida || r.horaFinDescanso || r.horaInicioDescanso || r.horaEntrada || '';
  }

  loadReporte(silencioso: boolean = false) {
    if (!silencioso) {
      this.loading = true;
    }
    const inicioStr = this.toLocalDateStr(this.fechaInicio);
    const finStr = this.toLocalDateStr(this.fechaFin);

    forkJoin({
      reporte: this.asistenciaService.getReporte(inicioStr, finStr),
      empleados: this.rrhhService.getEmpleados()
    }).subscribe({
      next: ({ reporte, empleados }) => {
        // Ordenar historial detallado de más reciente a más antiguo (arriba hacia abajo)
        this.registros = (reporte || []).slice().sort((a, b) => {
          const cmpFecha = (b.fecha || '').localeCompare(a.fecha || '');
          if (cmpFecha !== 0) return cmpFecha;
          const horaA = this.ultimaHoraDeRegistro(a);
          const horaB = this.ultimaHoraDeRegistro(b);
          const cmpHora = horaB.localeCompare(horaA);
          if (cmpHora !== 0) return cmpHora;
          return (b.id || 0) - (a.id || 0);
        });
        this.empleadosActivos = (empleados || []).filter(e => e.estado !== false);
        this.generarMonitorHoy();
        this.generarConsolidado();
        this.loading = false;
      },
      error: (err) => {
        console.error(err);
        this.loading = false;
      }
    });
  }

  generarMonitorHoy() {
    const registrosHoy = new Map<number, AsistenciaResponse>();
    this.registros.forEach(r => {
      if (r.fecha === this.hoyStr) {
        registrosHoy.set(r.empleadoId, r);
      }
    });

    const lista = this.empleadosActivos.map(emp => {
      const reg = emp.id ? registrosHoy.get(emp.id) : undefined;
      let estadoJornada: MonitorTurnoEmpleado['estadoJornada'] = 'PENDIENTE';

      if (!emp.turnoId && !emp.turnoNombre) {
        estadoJornada = 'SIN_TURNO';
      } else if (reg && reg.horaEntrada) {
        if (reg.horaSalida) {
          estadoJornada = 'FINALIZADO';
        } else if ((reg.horaInicioDescanso && !reg.horaFinDescanso) || emp.estadoHorario === 'EN_REFRIGERIO') {
          estadoJornada = 'EN_REFRIGERIO';
        } else {
          estadoJornada = 'EN_JORNADA';
        }
      } else if (emp.estadoHorario === 'EN_REFRIGERIO') {
        estadoJornada = 'EN_REFRIGERIO';
      }

      return {
        empleadoId: emp.id!,
        nombreCompleto: `${emp.nombres} ${emp.apellidos || ''}`.trim(),
        dni: emp.dni,
        especialidades: (emp.especialidadesNombres && emp.especialidadesNombres.length > 0)
          ? emp.especialidadesNombres.join(', ')
          : 'General',
        turnoNombre: emp.turnoNombre || reg?.turnoNombre || 'Sin Turno',
        turnoHoraEntrada: emp.turnoHoraEntrada || reg?.turnoHoraEntrada,
        turnoHoraSalida: emp.turnoHoraSalida || reg?.turnoHoraSalida,
        turnoHoraInicioRefrigerio: emp.turnoHoraInicioRefrigerio || reg?.turnoHoraInicioRefrigerio,
        turnoHoraFinRefrigerio: emp.turnoHoraFinRefrigerio || reg?.turnoHoraFinRefrigerio,
        turnoToleranciaMinutos: emp.turnoToleranciaMinutos ?? reg?.turnoToleranciaMinutos ?? 0,
        horaEntradaReal: reg?.horaEntrada,
        horaInicioDescansoReal: reg?.horaInicioDescanso,
        horaFinDescansoReal: reg?.horaFinDescanso,
        horaSalidaReal: reg?.horaSalida,
        tardanzaMinutos: reg?.tardanzaMinutos || 0,
        horasTrabajadas: reg?.horasTrabajadas || '-',
        origenMarcacion: reg?.origenMarcacion,
        estadoJornada,
        tipoAsistencia: reg?.tipo,
        disponibilidadActual: emp.disponibilidad
      };
    });

    // Ordenar de arriba hacia abajo: primero los que tienen marcación más reciente hoy, luego por ID más reciente
    this.monitorHoy = lista.sort((a, b) => {
      const tieneMarcaA = !!a.horaEntradaReal;
      const tieneMarcaB = !!b.horaEntradaReal;
      if (tieneMarcaA && !tieneMarcaB) return -1;
      if (!tieneMarcaA && tieneMarcaB) return 1;

      if (tieneMarcaA && tieneMarcaB) {
        const ultA = a.horaSalidaReal || a.horaFinDescansoReal || a.horaInicioDescansoReal || a.horaEntradaReal || '';
        const ultB = b.horaSalidaReal || b.horaFinDescansoReal || b.horaInicioDescansoReal || b.horaEntradaReal || '';
        const cmp = ultB.localeCompare(ultA);
        if (cmp !== 0) return cmp;
      }

      return (b.empleadoId || 0) - (a.empleadoId || 0);
    });
  }

  get kpiPresentesHoy(): number {
    return this.monitorHoy.filter(m => m.estadoJornada === 'EN_JORNADA' || m.estadoJornada === 'FINALIZADO').length;
  }

  get kpiEnRefrigerioHoy(): number {
    return this.monitorHoy.filter(m => m.estadoJornada === 'EN_REFRIGERIO').length;
  }

  get kpiTardanzasHoy(): number {
    return this.monitorHoy.filter(m => m.tardanzaMinutos > 0).length;
  }

  get kpiPendientesHoy(): number {
    return this.monitorHoy.filter(m => m.estadoJornada === 'PENDIENTE').length;
  }

  generarConsolidado() {
    const mapa = new Map<number, any>();
    
    this.registros.forEach(reg => {
      if (!mapa.has(reg.empleadoId)) {
        mapa.set(reg.empleadoId, {
          empleadoNombreCompleto: reg.empleadoNombreCompleto,
          empleadoDni: reg.empleadoDni || '-',
          turnoNombre: reg.turnoNombre || 'Sin Turno',
          diasLaborados: 0,
          tardanzasVeces: 0,
          minutosTardanzaTotal: 0,
          faltas: 0
        });
      }
      
      const emp = mapa.get(reg.empleadoId);
      if (reg.tipo === 'ASISTIO' || reg.tipo === 'TARDANZA') {
        emp.diasLaborados++;
      }
      if (reg.tipo === 'TARDANZA') {
        emp.tardanzasVeces++;
        emp.minutosTardanzaTotal += (reg.tardanzaMinutos || 0);
      }
      if (reg.tipo === 'FALTA' || reg.tipo === 'AUSENCIA') {
        emp.faltas++;
      }
    });

    this.consolidado = Array.from(mapa.values());
  }

  abrirModalBiometrico() {
    this.displayBiometricoModal = true;
  }

  abrirKiosko() {
    window.open('/kiosko', '_blank');
  }
}
