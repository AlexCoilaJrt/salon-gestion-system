import { Component, OnInit, ChangeDetectorRef, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { TreeTableModule } from 'primeng/treetable';
import { TagModule } from 'primeng/tag';
import { ButtonModule } from 'primeng/button';
import { DatePickerModule } from 'primeng/datepicker';
import { TooltipModule } from 'primeng/tooltip';
import { TreeNode } from 'primeng/api';
import { IncentivoService, MonitorComision } from '../services/incentivo.service';

@Component({
  selector: 'app-monitor-comisiones',
  standalone: true,
  imports: [CommonModule, FormsModule, TreeTableModule, TagModule, ButtonModule, DatePickerModule, TooltipModule],
  templateUrl: './monitor-comisiones.component.html'
})
export class MonitorComisionesComponent implements OnInit {
  nodes: TreeNode[] = [];
  loading = false;
  page: number = 0;
  pageSize: number = 10;
  totalRecords: number = 0;
  searchTerm: string = '';
  searchTimeout: any;
  
  // Modos de filtro: 'hoy' | 'semana' | 'mes' | 'dia' | 'rango'
  modoFiltro: 'hoy' | 'semana' | 'mes' | 'dia' | 'rango' = 'hoy';
  fechaSeleccionada: Date = new Date();
  fechaCalendarDia: Date = new Date();
  rangoFechas: Date[] = [];
  fechaInicioStr: string = '';
  fechaFinStr: string = '';
  fechaDisplay: string = '';

  // Resumen métricas del período
  ventasTotalesPeriodo: number = 0;
  comisionesTotalesPeriodo: number = 0;
  sueldoFijoTotalPeriodo: number = 0;
  empleadosConSueldoFijo: number = 0;
  empleadosConVentas: number = 0;
  empleadosActivosCount: number = 0;

  // Filtro por modalidad de pago: 'TODOS' | 'SOLO_COMISION' | 'HIBRIDO' | 'SOLO_FIJO'
  filtroModalidad: 'TODOS' | 'SOLO_COMISION' | 'HIBRIDO' | 'SOLO_FIJO' = 'TODOS';
  countTodos: number = 0;
  countSoloComision: number = 0;
  countHibrido: number = 0;
  countSoloFijo: number = 0;

  private cd = inject(ChangeDetectorRef);

  constructor(private incentivoService: IncentivoService) {}

  ngOnInit(): void {
    this.setFiltroHoy(false);
    this.loadMonitor();
  }

  formatDate(d: Date): string {
    const year = d.getFullYear();
    const month = String(d.getMonth() + 1).padStart(2, '0');
    const day = String(d.getDate()).padStart(2, '0');
    return `${year}-${month}-${day}`;
  }

  setFiltroHoy(recargar: boolean = true): void {
    this.modoFiltro = 'hoy';
    this.page = 0;
    const hoy = new Date();
    this.fechaSeleccionada = hoy;
    this.fechaCalendarDia = hoy;
    const str = this.formatDate(hoy);
    this.fechaInicioStr = str;
    this.fechaFinStr = str;
    this.actualizarFechaDisplay();
    if (recargar) {
      this.loadMonitor();
    }
  }

  setFiltroSemana(referencia: Date = new Date()): void {
    this.modoFiltro = 'semana';
    this.page = 0;
    this.fechaSeleccionada = referencia;
    const curr = new Date(referencia);
    const day = curr.getDay(); // 0 es domingo
    const diff = curr.getDate() - day + (day === 0 ? -6 : 1); // ajustar a lunes
    const lunes = new Date(curr.setDate(diff));
    const domingo = new Date(lunes);
    domingo.setDate(lunes.getDate() + 6);

    this.fechaInicioStr = this.formatDate(lunes);
    this.fechaFinStr = this.formatDate(domingo);
    this.actualizarFechaDisplay(lunes, domingo);
    this.loadMonitor();
  }

  setFiltroMes(referencia: Date = new Date()): void {
    this.modoFiltro = 'mes';
    this.page = 0;
    this.fechaSeleccionada = referencia;
    const primerDia = new Date(referencia.getFullYear(), referencia.getMonth(), 1);
    const ultimoDia = new Date(referencia.getFullYear(), referencia.getMonth() + 1, 0);
    this.fechaInicioStr = this.formatDate(primerDia);
    this.fechaFinStr = this.formatDate(ultimoDia);
    this.actualizarFechaDisplay(primerDia, ultimoDia);
    this.loadMonitor();
  }

  setFiltroDia(fecha: Date): void {
    if (!fecha) return;
    this.modoFiltro = 'dia';
    this.page = 0;
    this.fechaSeleccionada = fecha;
    this.fechaCalendarDia = fecha;
    const str = this.formatDate(fecha);
    this.fechaInicioStr = str;
    this.fechaFinStr = str;
    this.actualizarFechaDisplay();
    this.loadMonitor();
  }

  onDiaChange(fecha: Date): void {
    if (fecha) {
      const hoy = new Date();
      if (this.formatDate(fecha) === this.formatDate(hoy)) {
        this.setFiltroHoy();
      } else {
        this.setFiltroDia(fecha);
      }
    }
  }

  onRangoChange(rango: Date[]): void {
    if (rango && rango[0] && rango[1]) {
      this.modoFiltro = 'rango';
    this.page = 0;
      this.fechaInicioStr = this.formatDate(rango[0]);
      this.fechaFinStr = this.formatDate(rango[1]);
      this.actualizarFechaDisplay(rango[0], rango[1]);
      this.loadMonitor();
    }
  }

  navegarPeriodo(direccion: number): void {
    if (this.modoFiltro === 'hoy' || this.modoFiltro === 'dia') {
      const nueva = new Date(this.fechaSeleccionada);
      nueva.setDate(nueva.getDate() + direccion);
      const hoy = new Date();
      if (this.formatDate(nueva) === this.formatDate(hoy)) {
        this.setFiltroHoy();
      } else {
        this.setFiltroDia(nueva);
      }
    } else if (this.modoFiltro === 'semana') {
      const inicio = new Date(this.fechaInicioStr + 'T00:00:00');
      inicio.setDate(inicio.getDate() + (direccion * 7));
      this.setFiltroSemana(inicio);
    } else if (this.modoFiltro === 'mes') {
      const nueva = new Date(this.fechaSeleccionada);
      nueva.setMonth(nueva.getMonth() + direccion);
      this.setFiltroMes(nueva);
    }
  }

  actualizarFechaDisplay(fInicio?: Date, fFin?: Date): void {
    const meses = ['Enero', 'Febrero', 'Marzo', 'Abril', 'Mayo', 'Junio', 'Julio', 'Agosto', 'Septiembre', 'Octubre', 'Noviembre', 'Diciembre'];
    const diasSemana = ['Domingo', 'Lunes', 'Martes', 'Miércoles', 'Jueves', 'Viernes', 'Sábado'];

    if (this.modoFiltro === 'hoy') {
      const d = this.fechaSeleccionada;
      this.fechaDisplay = `Hoy · ${diasSemana[d.getDay()]}, ${d.getDate()} de ${meses[d.getMonth()]} de ${d.getFullYear()}`;
    } else if (this.modoFiltro === 'dia') {
      const d = this.fechaSeleccionada;
      this.fechaDisplay = `${diasSemana[d.getDay()]}, ${d.getDate()} de ${meses[d.getMonth()]} de ${d.getFullYear()}`;
    } else if (this.modoFiltro === 'semana') {
      if (fInicio && fFin) {
        this.fechaDisplay = `Semana: ${fInicio.getDate()} ${meses[fInicio.getMonth()].substring(0,3)} - ${fFin.getDate()} ${meses[fFin.getMonth()]} ${fFin.getFullYear()}`;
      } else {
        this.fechaDisplay = `Semana del ${this.fechaInicioStr} al ${this.fechaFinStr}`;
      }
    } else if (this.modoFiltro === 'mes') {
      const d = this.fechaSeleccionada;
      this.fechaDisplay = `Mes completo · ${meses[d.getMonth()]} ${d.getFullYear()}`;
    } else if (this.modoFiltro === 'rango') {
      if (fInicio && fFin) {
        this.fechaDisplay = `Rango: ${fInicio.getDate()}/${fInicio.getMonth()+1}/${fInicio.getFullYear()} - ${fFin.getDate()}/${fFin.getMonth()+1}/${fFin.getFullYear()}`;
      } else {
        this.fechaDisplay = `Rango: ${this.fechaInicioStr} al ${this.fechaFinStr}`;
      }
    }
  }

  get columnaVentasTitulo(): string {
    if (this.modoFiltro === 'hoy') return 'Ventas Hoy (S/)';
    if (this.modoFiltro === 'semana') return 'Ventas Semana (S/)';
    if (this.modoFiltro === 'mes') return 'Ventas del Mes (S/)';
    if (this.modoFiltro === 'dia') return 'Ventas del Día (S/)';
    return 'Ventas Período (S/)';
  }

  get columnaGananciaTitulo(): string {
    if (this.modoFiltro === 'hoy') return 'Comisión Hoy (S/)';
    if (this.modoFiltro === 'semana') return 'Comisión Semana (S/)';
    if (this.modoFiltro === 'mes') return 'Comisión del Mes (S/)';
    if (this.modoFiltro === 'dia') return 'Comisión del Día (S/)';
    return 'Comisión Período (S/)';
  }

  setFiltroModalidad(modalidad: 'TODOS' | 'SOLO_COMISION' | 'HIBRIDO' | 'SOLO_FIJO'): void {
    this.filtroModalidad = modalidad;
    this.page = 0;
    this.loadMonitor(0, this.pageSize);
  }

  loadMonitor(page: number = this.page, size: number = this.pageSize): void {
    this.loading = true;
    this.page = page;
    this.pageSize = size;
    this.incentivoService.getMonitorComisiones(
      this.fechaInicioStr, 
      this.fechaFinStr, 
      this.searchTerm, 
      this.page, 
      this.pageSize,
      this.filtroModalidad
    ).subscribe({
      next: (data) => {
        this.nodes = this.transformToTreeNodes(data.content || []);
        this.totalRecords = data.totalElements || 0;
        this.ventasTotalesPeriodo = data.totalVentasPeriodo || 0;
        this.comisionesTotalesPeriodo = data.totalComisionesPeriodo || 0;
        this.sueldoFijoTotalPeriodo = data.totalSueldoFijoPeriodo || 0;
        this.empleadosConSueldoFijo = data.empleadosConSueldoFijo || 0;
        this.empleadosConVentas = data.empleadosConVentas || 0;
        this.empleadosActivosCount = data.totalEmpleados || 0;
        this.countTodos = data.countTodos ?? (data.totalEmpleados || 0);
        this.countSoloComision = data.countSoloComision ?? 0;
        this.countHibrido = data.countHibrido ?? 0;
        this.countSoloFijo = data.countSoloFijo ?? 0;
        this.loading = false;
        this.cd.markForCheck();
      },
      error: () => {
        this.loading = false;
        this.cd.markForCheck();
      }
    });
  }

  onLazyLoad(event: any): void {
    const page = Math.floor((event.first ?? 0) / (event.rows ?? this.pageSize));
    this.pageSize = event.rows ?? this.pageSize;
    this.loadMonitor(page, this.pageSize);
  }

  onSearchChange(): void {
    clearTimeout(this.searchTimeout);
    this.searchTimeout = setTimeout(() => {
      this.page = 0;
      this.loadMonitor(0, this.pageSize);
    }, 400);
  }

  padTicket(id: number | string | undefined): string {
    if (!id) return '----';
    return String(id).padStart(4, '0');
  }

  limpiarBusqueda(): void {
    this.searchTerm = '';
    this.page = 0;
    this.loadMonitor(0, this.pageSize);
  }

  expandirTodo(): void {
    this.nodes = this.nodes.map(n => ({
      ...n,
      expanded: true
    }));
    this.cd.markForCheck();
  }

  colapsarTodo(): void {
    this.nodes = this.nodes.map(n => ({
      ...n,
      expanded: false
    }));
    this.cd.markForCheck();
  }

  toggleNode(node: TreeNode): void {
    if (node.children && node.children.length > 0) {
      node.expanded = !node.expanded;
      this.nodes = [...this.nodes];
      this.cd.markForCheck();
    }
  }

  transformToTreeNodes(monitores: MonitorComision[]): TreeNode[] {
    return monitores.map(monitor => {
      const esSoloFijo = monitor.tipoRemuneracion === 'SOLO_FIJO';
      const children = monitor.detallesServicios ? monitor.detallesServicios.map(detalle => ({
        data: {
          ticketId: detalle.ticketId,
          nombre: detalle.servicioNombre,
          categoriaNombre: detalle.categoriaNombre,
          especialidadAplicada: detalle.especialidadAplicada,
          tipoPago: esSoloFijo ? 'Sueldo Fijo' : detalle.tipoPago,
          tipoRemuneracion: monitor.tipoRemuneracion,
          precioCobrado: detalle.precioCobrado,
          porcentajeAplicado: esSoloFijo ? 0 : detalle.porcentajeAplicado,
          comisionesGanadasHoy: esSoloFijo ? 0 : detalle.comisionGanada,
          fechaHora: detalle.fechaHora,
          isRoot: false
        }
      })) : [];

      return {
        data: {
          empleadoId: monitor.empleadoId,
          nombre: monitor.empleadoNombreCompleto,
          asistenciaActiva: monitor.asistenciaActiva,
          basePorcentaje: monitor.basePorcentaje,
          baseMontoFijo: monitor.baseMontoFijo,
          tipoRemuneracion: monitor.tipoRemuneracion,
          incentivosAplicados: monitor.incentivosAplicados,
          totalComisionPorcentaje: monitor.totalComisionPorcentaje,
          totalComisionMontoFijo: monitor.totalComisionMontoFijo,
          ventasHoy: monitor.ventasHoy,
          comisionesGanadasHoy: monitor.comisionesGanadasHoy,
          sueldoFijoPeriodo: monitor.sueldoFijoPeriodo || 0,
          gananciaTotalPeriodo: monitor.gananciaTotalPeriodo || 0,
          isRoot: true
        },
        children: children,
        expanded: false
      };
    });
  }
}
