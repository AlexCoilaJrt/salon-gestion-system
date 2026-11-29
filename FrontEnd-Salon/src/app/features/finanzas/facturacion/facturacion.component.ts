import { Component, OnInit, inject, ChangeDetectorRef } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { TicketService, TicketResponse } from '../services/ticket.service';
import { MessageService, ConfirmationService } from 'primeng/api';
import { ToastModule } from 'primeng/toast';
import { ButtonModule } from 'primeng/button';
import { DialogModule } from 'primeng/dialog';
import { TableModule, TableLazyLoadEvent } from 'primeng/table';
import { InputTextModule } from 'primeng/inputtext';
import { TagModule } from 'primeng/tag';
import { ConfirmDialogModule } from 'primeng/confirmdialog';
import { TooltipModule } from 'primeng/tooltip';
import { DatePickerModule } from 'primeng/datepicker';
import { ImpresoraService } from '../../../core/services/impresora.service';
import { EmpresaService, EmpresaResponse } from '../../../core/services/empresa.service';

@Component({
  selector: 'app-facturacion',
  standalone: true,
  imports: [
    CommonModule, FormsModule, ToastModule, ButtonModule, DialogModule,
    TableModule, InputTextModule, TagModule, ConfirmDialogModule, TooltipModule,
    DatePickerModule
  ],
  providers: [MessageService, ConfirmationService],
  templateUrl: './facturacion.component.html'
})
export class FacturacionComponent implements OnInit {
  private ticketService = inject(TicketService);
  private impresoraService = inject(ImpresoraService);
  private empresaService = inject(EmpresaService);
  private messageService = inject(MessageService);
  private confirmationService = inject(ConfirmationService);
  private cd = inject(ChangeDetectorRef);

  tickets: TicketResponse[] = [];
  loading = false;
  totalRecords = 0;
  page = 0;
  pageSize = 10;
  first = 0;

  // KPIs del filtro actual
  totalFacturado = 0;
  totalAnulado = 0;
  cantidadEmitidos = 0;
  cantidadAnulados = 0;

  // Filtros
  modoPeriodo: 'todo' | 'hoy' | 'semana' | 'mes' | 'rango' = 'todo';
  fechaInicioStr = '';
  fechaFinStr = '';
  rangoFechas: Date[] | null = null;
  searchTerm = '';
  private searchTimeout: any;

  filtroEstado: 'TODOS' | 'EMITIDO' | 'ANULADO' = 'TODOS';
  filtroMetodo: 'TODOS' | 'EFECTIVO' | 'YAPE' | 'PLIN' | 'TARJETA' | 'TRANSFERENCIA' = 'TODOS';

  displayDetalle = false;
  ticketSeleccionado: TicketResponse | null = null;
  imprimiendoRed = false;
  empresa: EmpresaResponse | null = null;

  ngOnInit() {
    this.empresaService.empresa$.subscribe(emp => {
      if (emp) this.empresa = emp;
    });
    if (!this.empresa) {
      this.empresaService.getEmpresaActiva().subscribe({
        next: res => { if (res?.data) this.empresa = res.data; },
        error: () => {}
      });
    }
  }

  formatDate(d: Date): string {
    const year = d.getFullYear();
    const month = String(d.getMonth() + 1).padStart(2, '0');
    const day = String(d.getDate()).padStart(2, '0');
    return `${year}-${month}-${day}`;
  }

  setFiltroTodo() {
    this.modoPeriodo = 'todo';
    this.fechaInicioStr = '';
    this.fechaFinStr = '';
    this.rangoFechas = null;
    this.recargarDesdeInicio();
  }

  setFiltroHoy() {
    this.modoPeriodo = 'hoy';
    const hoy = new Date();
    const str = this.formatDate(hoy);
    this.fechaInicioStr = str;
    this.fechaFinStr = str;
    this.rangoFechas = null;
    this.recargarDesdeInicio();
  }

  setFiltroSemana() {
    this.modoPeriodo = 'semana';
    const curr = new Date();
    const day = curr.getDay();
    const diff = curr.getDate() - day + (day === 0 ? -6 : 1);
    const lunes = new Date(curr.getFullYear(), curr.getMonth(), diff);
    const domingo = new Date(lunes);
    domingo.setDate(lunes.getDate() + 6);
    this.fechaInicioStr = this.formatDate(lunes);
    this.fechaFinStr = this.formatDate(domingo);
    this.rangoFechas = null;
    this.recargarDesdeInicio();
  }

  setFiltroMes() {
    this.modoPeriodo = 'mes';
    const hoy = new Date();
    const primero = new Date(hoy.getFullYear(), hoy.getMonth(), 1);
    const ultimo = new Date(hoy.getFullYear(), hoy.getMonth() + 1, 0);
    this.fechaInicioStr = this.formatDate(primero);
    this.fechaFinStr = this.formatDate(ultimo);
    this.rangoFechas = null;
    this.recargarDesdeInicio();
  }

  onRangoChange(rango: Date[] | null) {
    if (rango && rango[0] && rango[1]) {
      this.modoPeriodo = 'rango';
      this.fechaInicioStr = this.formatDate(rango[0]);
      this.fechaFinStr = this.formatDate(rango[1]);
      this.recargarDesdeInicio();
    } else if (!rango) {
      this.setFiltroTodo();
    }
  }

  setFiltroEstado(estado: 'TODOS' | 'EMITIDO' | 'ANULADO') {
    this.filtroEstado = estado;
    this.recargarDesdeInicio();
  }

  setFiltroMetodo(metodo: 'TODOS' | 'EFECTIVO' | 'YAPE' | 'PLIN' | 'TARJETA' | 'TRANSFERENCIA') {
    this.filtroMetodo = metodo;
    this.recargarDesdeInicio();
  }

  onSearchChange() {
    clearTimeout(this.searchTimeout);
    this.searchTimeout = setTimeout(() => {
      this.recargarDesdeInicio();
    }, 350);
  }

  limpiarBusqueda() {
    this.searchTerm = '';
    this.recargarDesdeInicio();
  }

  recargarDesdeInicio() {
    this.page = 0;
    this.first = 0;
    this.cargarFacturacion(0, this.pageSize);
  }

  onLazyLoad(event: TableLazyLoadEvent) {
    const rows = event.rows ?? this.pageSize;
    const first = event.first ?? 0;
    this.pageSize = rows;
    this.first = first;
    this.page = Math.floor(first / rows);
    this.cargarFacturacion(this.page, this.pageSize);
  }

  cargarFacturacion(page: number = this.page, size: number = this.pageSize) {
    this.loading = true;
    this.ticketService.obtenerFacturacionPaginada({
      fechaInicio: this.fechaInicioStr || undefined,
      fechaFin: this.fechaFinStr || undefined,
      search: this.searchTerm || undefined,
      estado: this.filtroEstado,
      metodoPago: this.filtroMetodo,
      page,
      size
    }).subscribe({
      next: (res) => {
        this.tickets = res.content || [];
        this.totalRecords = res.totalElements || 0;
        this.totalFacturado = res.totalFacturado || 0;
        this.totalAnulado = res.totalAnulado || 0;
        this.cantidadEmitidos = res.cantidadEmitidos || 0;
        this.cantidadAnulados = res.cantidadAnulados || 0;
        this.loading = false;
        this.cd.markForCheck();
      },
      error: (err) => {
        console.error(err);
        this.messageService.add({
          severity: 'error',
          summary: 'Error',
          detail: 'No se pudo cargar el historial de facturación.'
        });
        this.loading = false;
        this.cd.markForCheck();
      }
    });
  }

  padTicket(id: number | undefined): string {
    if (!id) return '0000';
    return String(id).padStart(4, '0');
  }

  verDetalle(ticket: TicketResponse) {
    this.ticketSeleccionado = ticket;
    this.displayDetalle = true;
  }

  confirmarAnulacion(ticket: TicketResponse) {
    this.confirmationService.confirm({
      message: `¿Estás seguro que deseas anular el Ticket #${this.padTicket(ticket.id)}? Esta acción descontará el dinero de la caja y revertirá el stock y comisiones.`,
      header: 'Confirmar Anulación',
      icon: 'pi pi-exclamation-triangle',
      acceptLabel: 'Sí, Anular',
      rejectLabel: 'Cancelar',
      acceptButtonStyleClass: 'p-button-danger',
      accept: () => this.anularTicket(ticket)
    });
  }

  anularTicket(ticket: TicketResponse) {
    this.ticketService.anularTicket(ticket.id).subscribe({
      next: () => {
        this.messageService.add({
          severity: 'success',
          summary: 'Anulado',
          detail: `Ticket #${this.padTicket(ticket.id)} anulado correctamente.`
        });
        if (this.ticketSeleccionado?.id === ticket.id) {
          this.ticketSeleccionado.activo = false;
        }
        this.cargarFacturacion(this.page, this.pageSize);
      },
      error: (err) => {
        console.error(err);
        this.messageService.add({
          severity: 'error',
          summary: 'Error',
          detail: err.error?.message || 'No se pudo anular el ticket.'
        });
      }
    });
  }

  imprimirTicket() {
    if (!this.ticketSeleccionado) return;
    this.imprimiendoRed = true;
    this.impresoraService.imprimirTicketVenta(this.ticketSeleccionado.id).subscribe({
      next: () => {
        this.imprimiendoRed = false;
        this.messageService.add({
          severity: 'success',
          summary: 'Ticket Impreso',
          detail: 'Comprobante enviado a la impresora térmica.'
        });
      },
      error: (err) => {
        this.imprimiendoRed = false;
        console.warn('Fallo impresión por red térmica, abriendo ventana del navegador:', err);
        this.messageService.add({
          severity: 'warn',
          summary: 'Impresora Térmica No Disponible',
          detail: 'Abriendo impresión del navegador como respaldo.'
        });
        window.print();
      }
    });
  }

  getMetodoBadgeClass(metodo: string): string {
    switch (metodo) {
      case 'EFECTIVO': return 'bg-emerald-500/15 text-emerald-600 dark:text-emerald-400 border-emerald-500/30';
      case 'YAPE': return 'bg-purple-500/15 text-purple-600 dark:text-purple-400 border-purple-500/30';
      case 'PLIN': return 'bg-cyan-500/15 text-cyan-600 dark:text-cyan-400 border-cyan-500/30';
      case 'TARJETA': return 'bg-blue-500/15 text-blue-600 dark:text-blue-400 border-blue-500/30';
      case 'TRANSFERENCIA': return 'bg-amber-500/15 text-amber-600 dark:text-amber-400 border-amber-500/30';
      default: return 'bg-gray-500/15 text-gray-600 dark:text-gray-400 border-gray-500/30';
    }
  }

  getMetodoIcon(metodo: string): string {
    switch (metodo) {
      case 'EFECTIVO': return 'pi-money-bill';
      case 'YAPE':
      case 'PLIN': return 'pi-mobile';
      case 'TARJETA': return 'pi-credit-card';
      case 'TRANSFERENCIA': return 'pi-building-columns';
      default: return 'pi-wallet';
    }
  }

  getEspecialistas(ticket: TicketResponse): string[] {
    if (!ticket.detalles || ticket.detalles.length === 0) return [];
    const empMap = new Map<string, Set<string>>();
    ticket.detalles.forEach(d => {
      const nombre = d.empleadoNombreCompleto;
      if (nombre) {
        if (!empMap.has(nombre)) empMap.set(nombre, new Set<string>());
        if (d.empleadoEspecialidades) {
          d.empleadoEspecialidades.forEach(esp => empMap.get(nombre)?.add(esp));
        }
      }
    });
    const result: string[] = [];
    empMap.forEach((especialidades, nombre) => {
      result.push(especialidades.size > 0 ? `${nombre} (${Array.from(especialidades).join(', ')})` : nombre);
    });
    return result;
  }
}
