import { Component, OnInit, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule, ReactiveFormsModule, FormBuilder, FormGroup, Validators } from '@angular/forms';
import { TableModule, TableLazyLoadEvent } from 'primeng/table';
import { ButtonModule } from 'primeng/button';
import { InputTextModule } from 'primeng/inputtext';
import { IconFieldModule } from 'primeng/iconfield';
import { InputIconModule } from 'primeng/inputicon';
import { TagModule } from 'primeng/tag';
import { DialogModule } from 'primeng/dialog';
import { ToastModule } from 'primeng/toast';
import { MultiSelectModule } from 'primeng/multiselect';
import { CheckboxModule } from 'primeng/checkbox';
import { KeyFilterModule } from 'primeng/keyfilter';
import { MessageService } from 'primeng/api';
import { RrhhService, Empleado, Especialidad } from '../services/rrhh.service';
import { TurnoService, Turno } from '../services/turno.service';
import { AuthService } from '../../../core/auth/services/auth.service';
import { DropdownModule } from 'primeng/dropdown';

@Component({
  selector: 'app-empleados',
  standalone: true,
  imports: [
    CommonModule, FormsModule, ReactiveFormsModule,
    TableModule, ButtonModule, InputTextModule, IconFieldModule, InputIconModule,
    TagModule, DialogModule, ToastModule, MultiSelectModule, CheckboxModule,
    KeyFilterModule, DropdownModule
  ],
  providers: [MessageService],
  templateUrl: './empleados.component.html'
})
export class EmpleadosComponent implements OnInit {
  private rrhhService = inject(RrhhService);
  private messageService = inject(MessageService);
  private fb = inject(FormBuilder);

  empleados: Empleado[] = [];
  totalRecords: number = 0;
  pageSize: number = 10;
  searchTerm: string = '';
  private searchTimeout: any;
  especialidades: Especialidad[] = [];
  turnos: Turno[] = [];
  private turnoService = inject(TurnoService);
  private authService = inject(AuthService);
  loading = false;
  bloqueoTurnoEstricto = false;
  cambiandoBloqueoTurno = false;

  get isAdmin(): boolean {
    const user = this.authService.getCurrentUser();
    const roles: any[] = user?.usuario?.roles || user?.roles || [];
    return roles.some(r => {
      const roleStr = typeof r === 'string' ? r.toUpperCase() : (r as any).nombre?.toUpperCase();
      return roleStr === 'ADMIN' || roleStr === 'ROLE_ADMIN' || roleStr === 'ADMINISTRADOR' || roleStr === 'SUPERADMIN';
    });
  }
  today = new Date().toISOString().split('T')[0];

  // Dialog State
  displayDialog = false;
  empleadoForm: FormGroup;
  isEditMode = false;
  selectedEmpleadoId: number | null = null;
  tiposRemuneracion = [
    { label: 'Solo Comisiones (% por servicio)', value: 'SOLO_COMISION' },
    { label: 'Solo Sueldo Fijo Mensual', value: 'SOLO_FIJO' },
    { label: 'Híbrido (Sueldo Fijo Base + Comisiones)', value: 'HIBRIDO' }
  ];

  constructor() {
    this.empleadoForm = this.fb.group({
      nombres: ['', [Validators.required, Validators.minLength(2), Validators.maxLength(60)]],
      apellidos: ['', [Validators.required, Validators.minLength(2), Validators.maxLength(60)]],
      dni: ['', [Validators.required, Validators.pattern('^[0-9]{8}$')]],
      email: ['', [Validators.email, Validators.maxLength(100)]],
      telefono: ['', [Validators.required, Validators.pattern('^[0-9]{9}$')]],
      fechaNacimiento: ['', Validators.required],
      fechaIngreso: [this.today, Validators.required],
      especialidadIds: [[], Validators.required],
      turnoId: [null, Validators.required],
      tipoRemuneracion: ['SOLO_COMISION', Validators.required],
      sueldoFijo: [null],
      estado: [true]
    });

    this.empleadoForm.get('tipoRemuneracion')!.valueChanges.subscribe(tipo => {
      const sueldo = this.empleadoForm.get('sueldoFijo')!;
      if (tipo === 'SOLO_FIJO' || tipo === 'HIBRIDO') {
        sueldo.setValidators([Validators.required, Validators.min(0.01)]);
      } else {
        sueldo.clearValidators();
        sueldo.setValue(null, { emitEvent: false });
      }
      sueldo.updateValueAndValidity({ emitEvent: false });
    });
  }

  ngOnInit(): void {
    this.cargarConfigBloqueoTurno();
    this.loadEspecialidades();
    this.loadTurnos();
    this.loadEmpleados();
  }

  cargarConfigBloqueoTurno() {
    this.rrhhService.getConfigBloqueoTurno().subscribe({
      next: (res) => this.bloqueoTurnoEstricto = !!res?.bloqueoEstricto,
      error: () => this.bloqueoTurnoEstricto = false
    });
  }

  toggleBloqueoTurnoAdmin() {
    if (!this.isAdmin || this.cambiandoBloqueoTurno) return;
    this.cambiandoBloqueoTurno = true;
    const nuevo = !this.bloqueoTurnoEstricto;
    this.rrhhService.setConfigBloqueoTurno(nuevo).subscribe({
      next: (res) => {
        this.bloqueoTurnoEstricto = !!res.bloqueoEstricto;
        this.cambiandoBloqueoTurno = false;
        this.loadEmpleados(0, this.pageSize, this.searchTerm);
        this.messageService.add({
          severity: this.bloqueoTurnoEstricto ? 'warn' : 'success',
          summary: this.bloqueoTurnoEstricto ? 'Bloqueo por Turno Activado' : 'Especialistas Liberados en Caja',
          detail: res.mensaje,
          life: 5000
        });
      },
      error: () => {
        this.cambiandoBloqueoTurno = false;
        this.messageService.add({
          severity: 'error',
          summary: 'Error',
          detail: 'Solo el Administrador puede cambiar esta configuración.'
        });
      }
    });
  }

  loadEmpleados(page: number = 0, size: number = this.pageSize, search?: string) {
    this.loading = true;
    this.rrhhService.getEmpleadosPaginado(page, size, search).subscribe({
      next: (data) => {
        this.empleados = data.content;
        this.totalRecords = data.totalElements;
        this.loading = false;
      },
      error: () => {
        this.messageService.add({ severity: 'error', summary: 'Error', detail: 'No se pudieron cargar los empleados.' });
        this.loading = false;
      }
    });
  }

  onLazyLoad(event: TableLazyLoadEvent) {
    const page = Math.floor((event.first ?? 0) / (event.rows ?? this.pageSize));
    this.pageSize = event.rows ?? this.pageSize;
    this.loadEmpleados(page, this.pageSize, this.searchTerm);
  }

  onSearchChange() {
    clearTimeout(this.searchTimeout);
    this.searchTimeout = setTimeout(() => {
      this.loadEmpleados(0, this.pageSize, this.searchTerm);
    }, 400);
  }

  loadEspecialidades() {
    this.rrhhService.getEspecialidades().subscribe({
      next: (data) => {
        this.especialidades = data.filter(e => e.estado); // Solo activas
      }
    });
  }

  loadTurnos() {
    this.turnoService.getActivos().subscribe({
      next: (data) => {
        this.turnos = data;
      }
    });
  }

  sincronizandoBiometrico = false;

  sincronizarTodosAlBiometrico() {
    this.sincronizandoBiometrico = true;
    this.rrhhService.sincronizarEmpleadosConBiometrico().subscribe({
      next: (res) => {
        this.sincronizandoBiometrico = false;
        this.messageService.add({
          severity: 'success',
          summary: 'Enviados al ZKTeco SenseFace 3A',
          detail: res.mensaje,
          life: 6000
        });
      },
      error: () => {
        this.sincronizandoBiometrico = false;
        this.messageService.add({
          severity: 'error',
          summary: 'Error',
          detail: 'No se pudo encolar la sincronización con el biométrico.'
        });
      }
    });
  }

  openNew() {
    this.isEditMode = false;
    this.selectedEmpleadoId = null;
    this.empleadoForm.reset({ estado: true, especialidadIds: [], turnoId: null, fechaIngreso: this.today, tipoRemuneracion: 'SOLO_COMISION', sueldoFijo: null });
    this.displayDialog = true;
  }

  openEdit(empleado: Empleado) {
    this.isEditMode = true;
    this.selectedEmpleadoId = empleado.id!;
    this.empleadoForm.patchValue({
      nombres: empleado.nombres,
      apellidos: empleado.apellidos,
      dni: empleado.dni,
      email: empleado.email,
      telefono: empleado.telefono,
      fechaNacimiento: empleado.fechaNacimiento,
      fechaIngreso: empleado.fechaIngreso || this.today,
      especialidadIds: empleado.especialidadIds || [],
      turnoId: empleado.turnoId || null,
      tipoRemuneracion: empleado.tipoRemuneracion || 'SOLO_COMISION',
      sueldoFijo: empleado.sueldoFijo || null,
      estado: empleado.estado
    });
    this.displayDialog = true;
  }

  onDniInput(event: Event): void {
    const input = event.target as HTMLInputElement;
    if (!input) return;
    const clean = input.value.replace(/\D/g, '').slice(0, 8);
    if (input.value !== clean) {
      input.value = clean;
    }
    this.empleadoForm.get('dni')?.setValue(clean, { emitEvent: false });
  }

  onTelefonoInput(event: Event): void {
    const input = event.target as HTMLInputElement;
    if (!input) return;
    const clean = input.value.replace(/\D/g, '').slice(0, 9);
    if (input.value !== clean) {
      input.value = clean;
    }
    this.empleadoForm.get('telefono')?.setValue(clean, { emitEvent: false });
  }

  saveEmpleado() {
    if (this.empleadoForm.invalid) {
      this.empleadoForm.markAllAsTouched();
      return;
    }

    const formValues = this.empleadoForm.getRawValue();
    const empleadoData: Empleado = { ...formValues };
    
    // Clean empty string for date so Jackson doesn't fail
    if (!empleadoData.fechaNacimiento) {
      empleadoData.fechaNacimiento = null as any;
    }
    if (!empleadoData.fechaIngreso) {
      empleadoData.fechaIngreso = this.today;
    }
    // Clean empty phone
    if (!empleadoData.telefono) {
      empleadoData.telefono = null as any;
    }

    if (this.isEditMode && this.selectedEmpleadoId) {
      this.rrhhService.updateEmpleado(this.selectedEmpleadoId, empleadoData).subscribe({
        next: () => this.finishSave('Empleado actualizado correctamente.'),
        error: (err) => this.handleBackendError(err)
      });
    } else {
      this.rrhhService.createEmpleado(empleadoData).subscribe({
        next: () => this.finishSave('Empleado creado correctamente.'),
        error: (err) => this.handleBackendError(err)
      });
    }
  }

  deleteEmpleado(empleado: Empleado) {
    if (confirm(`¿Estás seguro de eliminar a ${empleado.nombres} ${empleado.apellidos}?`)) {
      this.rrhhService.deleteEmpleado(empleado.id!).subscribe({
        next: () => {
          this.messageService.add({ severity: 'success', summary: 'Éxito', detail: 'Empleado eliminado.' });
          this.loadEmpleados();
        },
        error: (err) => this.handleBackendError(err)
      });
    }
  }

  private finishSave(msg: string) {
    this.displayDialog = false;
    this.loadEmpleados(0, this.pageSize, this.searchTerm);
    this.messageService.add({ severity: 'success', summary: 'Éxito', detail: msg });
  }

  private handleBackendError(err: any) {
    if (err.error?.errores) {
      const errorMap = err.error.errores;
      const firstKey = Object.keys(errorMap)[0];
      this.showError(`${firstKey.toUpperCase()}: ${errorMap[firstKey]}`);
    } else {
      this.showError(err.error?.message || 'Error en el servidor al guardar el empleado.');
    }
  }

  private showError(msg: string) {
    this.messageService.add({ severity: 'error', summary: 'Error', detail: msg });
  }
}
