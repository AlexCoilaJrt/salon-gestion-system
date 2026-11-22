import { Component, OnInit, OnDestroy, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { RouterModule } from '@angular/router';
import { forkJoin } from 'rxjs';
import { TableModule } from 'primeng/table';
import { ButtonModule } from 'primeng/button';
import { TagModule } from 'primeng/tag';
import { DialogModule } from 'primeng/dialog';
import { ToastModule } from 'primeng/toast';
import { MessageService } from 'primeng/api';
import { RrhhService, Empleado } from '../../../rrhh/services/rrhh.service';
import { AsistenciaService, AsistenciaResponse } from '../../../rrhh/services/asistencia.service';
import { TicketService, TicketResponse } from '../../../finanzas/services/ticket.service';

export interface ServicioAsignadoTimer {
  nombre: string;
  cantidad: number;
  duracionUnitariaMin: number;
  duracionTotalMin: number;
  subtotalSoles: number;
}

export interface BloqueCalendarioAtencion {
  ticketId: number;
  empleadoId: number;
  especialistaNombre: string;
  clienteNombre: string;
  enCurso: boolean;
  horaInicioStr: string;
  horaFinEstimadaStr: string;
  horaFinEfectivaStr: string;
  inicioMinutosDia: number;
  finEstimadoMinutosDia: number;
  finEfectivoMinutosDia: number;
  topPx: number;
  heightPx: number;
  minutosAsignadosTotal: number;
  minutosTranscurridos: number;
  segundosTranscurridos: number;
  minutosRestantes: number;
  minutosExcedidos: number;
  porcentajeProgreso: number;
  estadoTiempo: 'A_TIEMPO' | 'POR_CUMPLIR' | 'EXCEDIDO' | 'COMPLETADO_A_TIEMPO' | 'COMPLETADO_CON_DEMORA';
  servicios: ServicioAsignadoTimer[];
}

export interface TarjetaEspecialistaTiempo {
  empleadoId: number;
  nombreCompleto: string;
  dni: string;
  especialidades: string;
  turnoNombre: string;
  turnoHorarioStr: string;
  turnoInicioMinDia?: number;
  turnoFinMinDia?: number;
  refrigInicioMinDia?: number;
  refrigFinMinDia?: number;
  refrigHorarioStr?: string;
  horaEntradaBiometrico?: string;
  entradaBiometricoMinDia?: number;
  entradaBiometricoTopPx?: number;
  refrigTopPx?: number;
  refrigHeightPx?: number;
  estadoOperativo: 'ATENDIENDO' | 'LIBRE_EN_TURNO' | 'EN_REFRIGERIO' | 'FUERA_DE_TURNO';
  bloquesCalendario: BloqueCalendarioAtencion[];
  ordenesActivas: BloqueCalendarioAtencion[];
  minutosTotalesAsignadosAhora: number;
  minutosTotalesTranscurridosAhora: number;
  minutosTotalesExcedidosAhora: number;
  minutosLibreSinAtender: number;
  ultimaHoraFinAtencionStr?: string;
  serviciosCompletadosHoy: number;
  minutosProductivosHoy: number;
}

export interface HistorialAtencionHoy {
  ticketId: number;
  especialistaNombre: string;
  clienteNombre: string;
  serviciosResumen: string;
  horaInicio: string;
  horaFin: string;
  minutosAsignados: number;
  minutosReales: number;
  diferenciaMinutos: number;
  estadoTicket: string;
}

@Component({
  selector: 'app-monitor-tiempos',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterModule, TableModule, ButtonModule, TagModule, DialogModule, ToastModule],
  providers: [MessageService],
  templateUrl: './monitor-tiempos.component.html'
})
export class MonitorTiemposComponent implements OnInit, OnDestroy {
  readonly Math = Math;
  private rrhhService = inject(RrhhService);
  private asistenciaService = inject(AsistenciaService);
  private ticketService = inject(TicketService);
  private messageService = inject(MessageService);

  empleados: Empleado[] = [];
  asistenciasHoy: AsistenciaResponse[] = [];
  ticketsTodos: TicketResponse[] = [];

  tarjetasEspecialistas: TarjetaEspecialistaTiempo[] = [];
  historialHoy: HistorialAtencionHoy[] = [];

  // Modo de visualización: Calendario en Vivo vs Tarjetas/Tabla
  modoVista: 'CALENDARIO' | 'TARJETAS' = 'CALENDARIO';
  // Filtro de especialista: null = Todos los especialistas en columnas, número = Individual
  especialistaSeleccionadoId: number | null = null;
  soloEnTurno = false;

  // Configuración de la grilla horaria del calendario (6:00 AM a 11:00 PM)
  readonly HORA_INICIO_CAL = 6;  // 06:00
  readonly HORA_FIN_CAL = 23;    // 23:00
  readonly PX_POR_HORA = 84;     // 84px por hora (1.4px por minuto)
  horasCalendario: { hora24: number; label: string; topPx: number }[] = [];

  ahoraStr = '';
  ahoraTopPx = 0;

  // Modal de detalle de bloque al hacer clic en un card del calendario
  bloqueSeleccionado: BloqueCalendarioAtencion | null = null;
  displayDetalleModal = false;

  loading = false;
  hoyStr = '';

  private pollIntervalId: any = null;
  private tickIntervalId: any = null;

  ngOnInit(): void {
    this.generarEjeHoras();
    this.actualizarHoyStr();
    this.cargarDatos(false);

    this.pollIntervalId = setInterval(() => {
      this.actualizarHoyStr();
      this.cargarDatos(true);
    }, 5000);

    this.tickIntervalId = setInterval(() => {
      if (this.empleados.length > 0) {
        this.recalcularTableroEnVivo();
      }
    }, 1000);
  }

  ngOnDestroy(): void {
    if (this.pollIntervalId) clearInterval(this.pollIntervalId);
    if (this.tickIntervalId) clearInterval(this.tickIntervalId);
  }

  private generarEjeHoras(): void {
    this.horasCalendario = [];
    for (let h = this.HORA_INICIO_CAL; h <= this.HORA_FIN_CAL; h++) {
      const ampm = h >= 12 ? 'PM' : 'AM';
      const h12 = h === 0 ? 12 : (h > 12 ? h - 12 : h);
      this.horasCalendario.push({
        hora24: h,
        label: `${h12.toString().padStart(2, '0')}:00 ${ampm}`,
        topPx: (h - this.HORA_INICIO_CAL) * this.PX_POR_HORA
      });
    }
  }

  get alturaTotalCalendarioPx(): number {
    return (this.HORA_FIN_CAL - this.HORA_INICIO_CAL + 1) * this.PX_POR_HORA;
  }

  private minutosDiaAPx(minDia: number): number {
    const minBase = this.HORA_INICIO_CAL * 60;
    const minMax = (this.HORA_FIN_CAL + 1) * 60;
    const clamped = Math.max(minBase, Math.min(minMax, minDia));
    return Math.round(((clamped - minBase) / 60) * this.PX_POR_HORA);
  }

  private hhmmAMinutosDia(hhmm?: string): number | undefined {
    if (!hhmm) return undefined;
    const parts = hhmm.split(':').map(Number);
    if (parts.length < 2 || isNaN(parts[0]) || isNaN(parts[1])) return undefined;
    return parts[0] * 60 + parts[1];
  }

  private actualizarHoyStr(): void {
    const now = new Date();
    const yyyy = now.getFullYear();
    const mm = String(now.getMonth() + 1).padStart(2, '0');
    const dd = String(now.getDate()).padStart(2, '0');
    this.hoyStr = `${yyyy}-${mm}-${dd}`;
  }

  cargarDatos(silencioso: boolean = false): void {
    if (!silencioso) this.loading = true;

    forkJoin({
      empleados: this.rrhhService.getEmpleados(),
      asistencias: this.asistenciaService.getReporte(this.hoyStr, this.hoyStr),
      tickets: this.ticketService.obtenerTodosTickets()
    }).subscribe({
      next: ({ empleados, asistencias, tickets }) => {
        this.empleados = (empleados || []).filter(e => e.estado !== false);
        this.asistenciasHoy = asistencias || [];
        this.ticketsTodos = (tickets || []).filter(t => t.activo !== false);
        this.recalcularTableroEnVivo();
        this.loading = false;
      },
      error: () => {
        this.loading = false;
      }
    });
  }

  recalcularTableroEnVivo(): void {
    const ahoraDate = new Date();
    const ahoraMs = ahoraDate.getTime();
    const ahoraMinDia = ahoraDate.getHours() * 60 + ahoraDate.getMinutes() + (ahoraDate.getSeconds() / 60);
    this.ahoraStr = ahoraDate.toLocaleTimeString('es-PE', { hour: '2-digit', minute: '2-digit', second: '2-digit', hour12: true });
    this.ahoraTopPx = this.minutosDiaAPx(ahoraMinDia);

    const asisMap = new Map<number, AsistenciaResponse>();
    this.asistenciasHoy.forEach(a => {
      if (a.fecha === this.hoyStr) asisMap.set(a.empleadoId, a);
    });

    const ticketsHoy = this.ticketsTodos.filter(t => {
      const f = (t.fechaInicioAtencion || t.fechaEmision || '').slice(0, 10);
      return f === this.hoyStr;
    });

    const histList: HistorialAtencionHoy[] = [];
    const bloquesPorEmp = new Map<number, BloqueCalendarioAtencion[]>();
    const ultimaFinMsPorEmp = new Map<number, number>();
    const completadosPorEmp = new Map<number, number>();
    const minProductivosPorEmp = new Map<number, number>();

    ticketsHoy.forEach(t => {
      const inicioIso = t.fechaInicioAtencion || t.fechaEmision;
      const inicioDate = inicioIso ? new Date(inicioIso) : new Date();
      const inicioMs = inicioDate.getTime();
      const finIso = t.fechaFinAtencion || (t.estado === 'PAGADO' ? t.fechaEmision : undefined);
      const estaEnAtencion = t.estado === 'PENDIENTE_PAGO' && !t.fechaFinAtencion;

      const detallesPorEmp = new Map<number, { nombreEmp: string; items: ServicioAsignadoTimer[] }>();
      (t.detalles || []).forEach(d => {
        if (!d.empleadoId || !d.servicioId) return;
        if (!detallesPorEmp.has(d.empleadoId)) {
          detallesPorEmp.set(d.empleadoId, {
            nombreEmp: d.empleadoNombreCompleto || 'Especialista',
            items: []
          });
        }
        const cant = d.cantidad || 1;
        const durUnit = (d.duracionMinutos && d.duracionMinutos > 0) ? d.duracionMinutos : 30;
        const durSub = (d.duracionSubtotalMinutos && d.duracionSubtotalMinutos > 0) ? d.duracionSubtotalMinutos : (durUnit * cant);
        detallesPorEmp.get(d.empleadoId)!.items.push({
          nombre: d.servicioNombre || 'Servicio',
          cantidad: cant,
          duracionUnitariaMin: durUnit,
          duracionTotalMin: durSub,
          subtotalSoles: d.subtotal || 0
        });
      });

      detallesPorEmp.forEach((grupo, empId) => {
        const minAsignados = grupo.items.reduce((acc, it) => acc + it.duracionTotalMin, 0);
        const inicioMinDia = inicioDate.getHours() * 60 + inicioDate.getMinutes();
        const finEstimadoDate = new Date(inicioMs + minAsignados * 60000);
        const finEstimadoMinDia = inicioMinDia + minAsignados;

        if (estaEnAtencion) {
          const diffSegs = Math.max(0, Math.floor((ahoraMs - inicioMs) / 1000));
          const minTrans = Math.floor(diffSegs / 60);
          const segTrans = diffSegs % 60;
          const minRest = Math.max(0, minAsignados - minTrans);
          const minExc = Math.max(0, minTrans - minAsignados);
          const pct = minAsignados > 0 ? Math.min(100, Math.round((minTrans / minAsignados) * 100)) : 100;

          let estadoTiempo: BloqueCalendarioAtencion['estadoTiempo'] = 'A_TIEMPO';
          if (minTrans > minAsignados) {
            estadoTiempo = 'EXCEDIDO';
          } else if (minAsignados - minTrans <= 10 || pct >= 85) {
            estadoTiempo = 'POR_CUMPLIR';
          }

          // En el calendario el card abarca el tiempo asignado (o se estira si ya se excedió del tiempo)
          const duracionVisualMin = Math.max(minAsignados, minTrans, 25);
          const finVisualMinDia = inicioMinDia + duracionVisualMin;
          const topPx = this.minutosDiaAPx(inicioMinDia);
          const bottomPx = this.minutosDiaAPx(finVisualMinDia);

          const bloque: BloqueCalendarioAtencion = {
            ticketId: t.id,
            empleadoId: empId,
            especialistaNombre: grupo.nombreEmp,
            clienteNombre: t.clienteNombreCompleto || 'Público General',
            enCurso: true,
            horaInicioStr: this.formatHora(inicioDate),
            horaFinEstimadaStr: this.formatHora(finEstimadoDate),
            horaFinEfectivaStr: 'En atención...',
            inicioMinutosDia: inicioMinDia,
            finEstimadoMinutosDia: finEstimadoMinDia,
            finEfectivoMinutosDia: finVisualMinDia,
            topPx,
            heightPx: Math.max(54, bottomPx - topPx),
            minutosAsignadosTotal: minAsignados,
            minutosTranscurridos: minTrans,
            segundosTranscurridos: segTrans,
            minutosRestantes: minRest,
            minutosExcedidos: minExc,
            porcentajeProgreso: pct,
            estadoTiempo,
            servicios: grupo.items
          };

          if (!bloquesPorEmp.has(empId)) bloquesPorEmp.set(empId, []);
          bloquesPorEmp.get(empId)!.push(bloque);
        } else {
          const finDate = finIso ? new Date(finIso) : new Date();
          const finMs = Math.max(inicioMs + 60000, finDate.getTime());
          const minReales = Math.max(1, Math.round((finMs - inicioMs) / 60000));
          const minExc = Math.max(0, minReales - minAsignados);

          const prevUlt = ultimaFinMsPorEmp.get(empId) || 0;
          if (finMs > prevUlt) ultimaFinMsPorEmp.set(empId, finMs);

          completadosPorEmp.set(empId, (completadosPorEmp.get(empId) || 0) + grupo.items.reduce((a, b) => a + b.cantidad, 0));
          minProductivosPorEmp.set(empId, (minProductivosPorEmp.get(empId) || 0) + minReales);

          const duracionVisualMin = Math.max(minReales, minAsignados, 25);
          const finVisualMinDia = inicioMinDia + duracionVisualMin;
          const topPx = this.minutosDiaAPx(inicioMinDia);
          const bottomPx = this.minutosDiaAPx(finVisualMinDia);

          const bloqueFin: BloqueCalendarioAtencion = {
            ticketId: t.id,
            empleadoId: empId,
            especialistaNombre: grupo.nombreEmp,
            clienteNombre: t.clienteNombreCompleto || 'Público General',
            enCurso: false,
            horaInicioStr: this.formatHora(inicioDate),
            horaFinEstimadaStr: this.formatHora(finEstimadoDate),
            horaFinEfectivaStr: this.formatHora(finDate),
            inicioMinutosDia: inicioMinDia,
            finEstimadoMinutosDia: finEstimadoMinDia,
            finEfectivoMinutosDia: finVisualMinDia,
            topPx,
            heightPx: Math.max(48, bottomPx - topPx),
            minutosAsignadosTotal: minAsignados,
            minutosTranscurridos: minReales,
            segundosTranscurridos: 0,
            minutosRestantes: 0,
            minutosExcedidos: minExc,
            porcentajeProgreso: 100,
            estadoTiempo: minExc > 0 ? 'COMPLETADO_CON_DEMORA' : 'COMPLETADO_A_TIEMPO',
            servicios: grupo.items
          };

          if (!bloquesPorEmp.has(empId)) bloquesPorEmp.set(empId, []);
          bloquesPorEmp.get(empId)!.push(bloqueFin);

          histList.push({
            ticketId: t.id,
            especialistaNombre: grupo.nombreEmp,
            clienteNombre: t.clienteNombreCompleto || 'Público General',
            serviciosResumen: grupo.items.map(i => `${i.nombre} (${i.duracionTotalMin}m)`).join(' + '),
            horaInicio: this.formatHora(inicioDate),
            horaFin: this.formatHora(finDate),
            minutosAsignados: minAsignados,
            minutosReales: minReales,
            diferenciaMinutos: minReales - minAsignados,
            estadoTicket: t.estado === 'PAGADO' ? 'COBRADO EN CAJA' : 'ATENCIÓN TERMINADA'
          });
        }
      });
    });

    this.historialHoy = histList.sort((a, b) => b.ticketId - a.ticketId);

    const tarjetas: TarjetaEspecialistaTiempo[] = this.empleados.map(emp => {
      const empId = emp.id!;
      const asis = asisMap.get(empId);
      const todosBloques = (bloquesPorEmp.get(empId) || []).sort((a, b) => a.inicioMinutosDia - b.inicioMinutosDia);
      const activas = todosBloques.filter(b => b.enCurso);

      const minAsignadosAhora = activas.reduce((acc, o) => acc + o.minutosAsignadosTotal, 0);
      const minTransAhora = activas.reduce((acc, o) => acc + o.minutosTranscurridos, 0);
      const minExcAhora = activas.reduce((acc, o) => acc + o.minutosExcedidos, 0);

      let estadoOp: TarjetaEspecialistaTiempo['estadoOperativo'] = 'FUERA_DE_TURNO';
      if (activas.length > 0) {
        estadoOp = 'ATENDIENDO';
      } else if (emp.estadoHorario === 'EN_REFRIGERIO' || emp.disponibilidad === 'EN_DESCANSO') {
        estadoOp = 'EN_REFRIGERIO';
      } else if (emp.estadoHorario === 'EN_TURNO' || emp.disponibilidad === 'DISPONIBLE' || (asis && asis.horaEntrada && !asis.horaSalida)) {
        estadoOp = 'LIBRE_EN_TURNO';
      }

      let minLibre = 0;
      let ultFinStr: string | undefined = undefined;
      if (estadoOp === 'LIBRE_EN_TURNO') {
        const ultFinMs = ultimaFinMsPorEmp.get(empId);
        if (ultFinMs) {
          minLibre = Math.max(0, Math.floor((ahoraMs - ultFinMs) / 60000));
          ultFinStr = this.formatHora(new Date(ultFinMs));
        } else if (asis && asis.horaEntrada) {
          const [hh, mm] = asis.horaEntrada.split(':').map(Number);
          const entDate = new Date();
          entDate.setHours(hh || 0, mm || 0, 0, 0);
          minLibre = Math.max(0, Math.floor((ahoraMs - entDate.getTime()) / 60000));
        }
      }

      const horarioStr = (emp.turnoHoraEntrada && emp.turnoHoraSalida)
        ? `${emp.turnoHoraEntrada.slice(0, 5)} - ${emp.turnoHoraSalida.slice(0, 5)}`
        : 'Sin horario';

      const entBioMin = this.hhmmAMinutosDia(asis?.horaEntrada);
      const entBioTopPx = entBioMin !== undefined ? this.minutosDiaAPx(entBioMin) : undefined;

      const refIniMin = this.hhmmAMinutosDia(emp.turnoHoraInicioRefrigerio);
      const refFinMin = this.hhmmAMinutosDia(emp.turnoHoraFinRefrigerio);
      let refTopPx: number | undefined = undefined;
      let refHeightPx: number | undefined = undefined;
      if (refIniMin !== undefined && refFinMin !== undefined && refFinMin > refIniMin) {
        refTopPx = this.minutosDiaAPx(refIniMin);
        refHeightPx = Math.max(30, this.minutosDiaAPx(refFinMin) - refTopPx);
      }

      return {
        empleadoId: empId,
        nombreCompleto: `${emp.nombres} ${emp.apellidos || ''}`.trim(),
        dni: emp.dni,
        especialidades: (emp.especialidadesNombres && emp.especialidadesNombres.length > 0)
          ? emp.especialidadesNombres.join(', ')
          : 'Especialista',
        turnoNombre: emp.turnoNombre || 'Sin Turno',
        turnoHorarioStr: horarioStr,
        turnoInicioMinDia: this.hhmmAMinutosDia(emp.turnoHoraEntrada),
        turnoFinMinDia: this.hhmmAMinutosDia(emp.turnoHoraSalida),
        refrigInicioMinDia: refIniMin,
        refrigFinMinDia: refFinMin,
        refrigHorarioStr: (emp.turnoHoraInicioRefrigerio && emp.turnoHoraFinRefrigerio)
          ? `${emp.turnoHoraInicioRefrigerio.slice(0, 5)} - ${emp.turnoHoraFinRefrigerio.slice(0, 5)}`
          : undefined,
        horaEntradaBiometrico: asis?.horaEntrada ? asis.horaEntrada.slice(0, 5) : undefined,
        entradaBiometricoMinDia: entBioMin,
        entradaBiometricoTopPx: entBioTopPx,
        refrigTopPx: refTopPx,
        refrigHeightPx: refHeightPx,
        estadoOperativo: estadoOp,
        bloquesCalendario: todosBloques,
        ordenesActivas: activas,
        minutosTotalesAsignadosAhora: minAsignadosAhora,
        minutosTotalesTranscurridosAhora: minTransAhora,
        minutosTotalesExcedidosAhora: minExcAhora,
        minutosLibreSinAtender: minLibre,
        ultimaHoraFinAtencionStr: ultFinStr,
        serviciosCompletadosHoy: completadosPorEmp.get(empId) || 0,
        minutosProductivosHoy: minProductivosPorEmp.get(empId) || 0
      };
    });

    this.tarjetasEspecialistas = tarjetas.sort((a, b) => {
      const rank = (t: TarjetaEspecialistaTiempo) => {
        if (t.estadoOperativo === 'ATENDIENDO' && t.minutosTotalesExcedidosAhora > 0) return 1;
        if (t.estadoOperativo === 'ATENDIENDO') return 2;
        if (t.estadoOperativo === 'LIBRE_EN_TURNO') return 3;
        if (t.estadoOperativo === 'EN_REFRIGERIO') return 4;
        return 5;
      };
      const rA = rank(a);
      const rB = rank(b);
      if (rA !== rB) return rA - rB;
      return b.empleadoId - a.empleadoId;
    });

    if (this.bloqueSeleccionado) {
      for (const t of this.tarjetasEspecialistas) {
        const found = t.bloquesCalendario.find(b => b.ticketId === this.bloqueSeleccionado!.ticketId);
        if (found) {
          this.bloqueSeleccionado = found;
          break;
        }
      }
    }
  }

  get especialistasVisiblesCalendario(): TarjetaEspecialistaTiempo[] {
    let lista = this.tarjetasEspecialistas;
    if (this.especialistaSeleccionadoId !== null) {
      return lista.filter(e => e.empleadoId === this.especialistaSeleccionadoId);
    }
    if (this.soloEnTurno) {
      return lista.filter(e => e.estadoOperativo !== 'FUERA_DE_TURNO');
    }
    return lista;
  }

  get especialistaIndividualActual(): TarjetaEspecialistaTiempo | undefined {
    if (this.especialistaSeleccionadoId === null) return undefined;
    return this.tarjetasEspecialistas.find(e => e.empleadoId === this.especialistaSeleccionadoId);
  }

  seleccionarEspecialista(id: number | null): void {
    this.especialistaSeleccionadoId = id;
  }

  abrirDetalleBloque(b: BloqueCalendarioAtencion): void {
    this.bloqueSeleccionado = b;
    this.displayDetalleModal = true;
  }

  get kpiAtendiendo(): number {
    return this.tarjetasEspecialistas.filter(t => t.estadoOperativo === 'ATENDIENDO').length;
  }

  get kpiExcedidos(): number {
    return this.tarjetasEspecialistas.filter(t => t.estadoOperativo === 'ATENDIENDO' && t.minutosTotalesExcedidosAhora > 0).length;
  }

  get kpiLibresEnTurno(): number {
    return this.tarjetasEspecialistas.filter(t => t.estadoOperativo === 'LIBRE_EN_TURNO').length;
  }

  get kpiCompletadosHoy(): number {
    return this.historialHoy.length;
  }

  finalizarAtencion(ticketId: number, especialistaNombre: string): void {
    this.ticketService.finalizarAtencionOrden(ticketId).subscribe({
      next: () => {
        this.messageService.add({
          severity: 'success',
          summary: 'Atención Finalizada',
          detail: `Se detuvo el cronómetro de la Orden #${ticketId}. ${especialistaNombre} ahora está DISPONIBLE.`
        });
        this.displayDetalleModal = false;
        this.cargarDatos(true);
      },
      error: (err) => {
        this.messageService.add({
          severity: 'error',
          summary: 'Error',
          detail: err.error?.message || 'No se pudo finalizar la atención.'
        });
      }
    });
  }

  private formatHora(d: Date): string {
    return d.toLocaleTimeString('es-PE', { hour: '2-digit', minute: '2-digit', hour12: true });
  }
}
