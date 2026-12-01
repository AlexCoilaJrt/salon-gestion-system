import { Component, OnInit, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule, ReactiveFormsModule, FormBuilder, FormGroup, Validators } from '@angular/forms';
import { TurnoService, Turno } from '../services/turno.service';
import { TableModule } from 'primeng/table';
import { ButtonModule } from 'primeng/button';
import { DialogModule } from 'primeng/dialog';
import { InputTextModule } from 'primeng/inputtext';
import { ToastModule } from 'primeng/toast';
import { MessageService } from 'primeng/api';
import { TagModule } from 'primeng/tag';

@Component({
  selector: 'app-turnos',
  standalone: true,
  imports: [CommonModule, FormsModule, ReactiveFormsModule, TableModule, ButtonModule, DialogModule, InputTextModule, ToastModule, TagModule],
  providers: [MessageService],
  templateUrl: './turnos.component.html'
})
export class TurnosComponent implements OnInit {
  private turnoService = inject(TurnoService);
  private fb = inject(FormBuilder);
  private messageService = inject(MessageService);

  turnos: Turno[] = [];
  displayDialog: boolean = false;
  turnoForm: FormGroup;
  isEditMode: boolean = false;
  currentTurnoId: number | null = null;
  modoRefrigerio: 'SIN_REFRIGERIO' | 'FLEXIBLE' | 'FIJO' = 'FLEXIBLE';
  duracionRefrigerioMinutos: number = 60;

  // Opciones rápidas de horas y minutos para selección con 1 clic
  horas12: string[] = ['01', '02', '03', '04', '05', '06', '07', '08', '09', '10', '11', '12'];
  minutosRapidos: string[] = ['00', '15', '30', '45'];

  // Estado desglosado amigable (12h AM/PM) sincronizado con HH:mm (24h)
  entradaUI = { hora: '08', minuto: '00', ampm: 'AM' as 'AM' | 'PM' };
  salidaUI  = { hora: '06', minuto: '00', ampm: 'PM' as 'AM' | 'PM' };
  refIniUI  = { hora: '01', minuto: '00', ampm: 'PM' as 'AM' | 'PM' };
  refFinUI  = { hora: '02', minuto: '00', ampm: 'PM' as 'AM' | 'PM' };

  constructor() {
    this.turnoForm = this.fb.group({
      nombre: ['', [Validators.required, Validators.maxLength(100)]],
      horaEntrada: ['08:00', Validators.required],
      horaSalida: ['18:00', Validators.required],
      horaInicioRefrigerio: [null],
      horaFinRefrigerio: [null],
      toleranciaMinutos: [10, [Validators.required, Validators.min(0)]]
    });
  }

  ngOnInit() {
    this.loadTurnos();
  }

  loadTurnos() {
    this.turnoService.getAll().subscribe({
      next: (data) => {
        data.sort((a, b) => {
          if (a.estado === b.estado) return (a.id || 0) - (b.id || 0);
          return a.estado ? -1 : 1;
        });
        this.turnos = data;
      },
      error: (err) => console.error(err)
    });
  }

  // Convierte "HH:mm" o "HH:mm:ss" (24h) a { hora: '08', minuto: '00', ampm: 'AM' }
  private to12hUI(time24: string | null | undefined, fallback: { hora: string; minuto: string; ampm: 'AM' | 'PM' }) {
    if (!time24) return { ...fallback };
    const parts = time24.split(':');
    let h = parseInt(parts[0] || '8', 10);
    const m = (parts[1] || '00').padStart(2, '0');
    const ampm: 'AM' | 'PM' = h >= 12 ? 'PM' : 'AM';
    if (h === 0) h = 12;
    else if (h > 12) h -= 12;
    return {
      hora: h.toString().padStart(2, '0'),
      minuto: m,
      ampm
    };
  }

  // Convierte { hora, minuto, ampm } a "HH:mm" (24h)
  private to24hStr(ui: { hora: string; minuto: string; ampm: 'AM' | 'PM' }): string {
    let h = parseInt(ui.hora, 10);
    if (ui.ampm === 'AM' && h === 12) h = 0;
    else if (ui.ampm === 'PM' && h < 12) h += 12;
    return `${h.toString().padStart(2, '0')}:${ui.minuto.padStart(2, '0')}`;
  }

  sincronizarDesdeUI(campo: 'entrada' | 'salida' | 'refIni' | 'refFin') {
    if (campo === 'entrada') {
      this.turnoForm.patchValue({ horaEntrada: this.to24hStr(this.entradaUI) });
    } else if (campo === 'salida') {
      this.turnoForm.patchValue({ horaSalida: this.to24hStr(this.salidaUI) });
    } else if (campo === 'refIni') {
      this.turnoForm.patchValue({ horaInicioRefrigerio: this.to24hStr(this.refIniUI) });
    } else if (campo === 'refFin') {
      this.turnoForm.patchValue({ horaFinRefrigerio: this.to24hStr(this.refFinUI) });
    }
  }

  onInputTime24Change(campo: 'entrada' | 'salida' | 'refIni' | 'refFin', valor: string) {
    if (!valor) return;
    if (campo === 'entrada') {
      this.entradaUI = this.to12hUI(valor, this.entradaUI);
      this.turnoForm.patchValue({ horaEntrada: valor.slice(0, 5) });
    } else if (campo === 'salida') {
      this.salidaUI = this.to12hUI(valor, this.salidaUI);
      this.turnoForm.patchValue({ horaSalida: valor.slice(0, 5) });
    } else if (campo === 'refIni') {
      this.refIniUI = this.to12hUI(valor, this.refIniUI);
      this.turnoForm.patchValue({ horaInicioRefrigerio: valor.slice(0, 5) });
    } else if (campo === 'refFin') {
      this.refFinUI = this.to12hUI(valor, this.refFinUI);
      this.turnoForm.patchValue({ horaFinRefrigerio: valor.slice(0, 5) });
    }
  }

  setHoraRapida(campo: 'entrada' | 'salida', hhmm24: string) {
    this.onInputTime24Change(campo, hhmm24);
  }

  setModoRefrigerio(modo: 'SIN_REFRIGERIO' | 'FLEXIBLE' | 'FIJO') {
    this.modoRefrigerio = modo;
    if (modo === 'FIJO') {
      const ini = this.turnoForm.value.horaInicioRefrigerio || '13:00';
      const fin = this.turnoForm.value.horaFinRefrigerio || '14:00';
      this.onInputTime24Change('refIni', ini);
      this.onInputTime24Change('refFin', fin);
    } else if (modo === 'FLEXIBLE') {
      if (!this.duracionRefrigerioMinutos || this.duracionRefrigerioMinutos <= 0) {
        this.duracionRefrigerioMinutos = 60;
      }
      this.turnoForm.patchValue({ horaInicioRefrigerio: null, horaFinRefrigerio: null });
    } else {
      this.turnoForm.patchValue({ horaInicioRefrigerio: null, horaFinRefrigerio: null });
    }
  }

  setRefrigerioRapido(ini24: string | null, fin24: string | null) {
    if (!ini24 || !fin24) {
      this.setModoRefrigerio('SIN_REFRIGERIO');
      return;
    }
    this.modoRefrigerio = 'FIJO';
    this.onInputTime24Change('refIni', ini24);
    this.onInputTime24Change('refFin', fin24);
  }

  setDuracionFlexible(minutos: number) {
    this.modoRefrigerio = 'FLEXIBLE';
    this.duracionRefrigerioMinutos = minutos;
    this.turnoForm.patchValue({ horaInicioRefrigerio: null, horaFinRefrigerio: null });
  }

  aplicarPlantilla(tipo: 'MANANA' | 'TARDE' | 'FULL_TIME' | 'COMPLETO') {
    if (tipo === 'MANANA') {
      if (!this.isEditMode && !this.turnoForm.value.nombre) this.turnoForm.patchValue({ nombre: 'Turno Mañana' });
      this.setHoraRapida('entrada', '08:00');
      this.setHoraRapida('salida', '14:00');
      this.setModoRefrigerio('SIN_REFRIGERIO');
    } else if (tipo === 'TARDE') {
      if (!this.isEditMode && !this.turnoForm.value.nombre) this.turnoForm.patchValue({ nombre: 'Turno Tarde' });
      this.setHoraRapida('entrada', '14:00');
      this.setHoraRapida('salida', '20:00');
      this.setModoRefrigerio('SIN_REFRIGERIO');
    } else if (tipo === 'FULL_TIME') {
      if (!this.isEditMode && !this.turnoForm.value.nombre) this.turnoForm.patchValue({ nombre: 'FULL TIME' });
      this.setHoraRapida('entrada', '09:00');
      this.setHoraRapida('salida', '19:00');
      this.setDuracionFlexible(60);
    } else if (tipo === 'COMPLETO') {
      if (!this.isEditMode && !this.turnoForm.value.nombre) this.turnoForm.patchValue({ nombre: 'Jornada Completa' });
      this.setHoraRapida('entrada', '08:00');
      this.setHoraRapida('salida', '18:00');
      this.setDuracionFlexible(60);
    }
  }

  get resumenDuracionTurno(): string {
    const ent = this.turnoForm.value.horaEntrada;
    const sal = this.turnoForm.value.horaSalida;
    if (!ent || !sal) return '';
    const [eh, em] = ent.split(':').map(Number);
    const [sh, sm] = sal.split(':').map(Number);
    let minTotales = (sh * 60 + sm) - (eh * 60 + em);
    let cruzaMedianoche = false;
    if (minTotales < 0) {
      minTotales += 24 * 60;
      cruzaMedianoche = true;
    }
    let minRef = 0;
    if (this.modoRefrigerio === 'FLEXIBLE') {
      minRef = Math.max(0, Number(this.duracionRefrigerioMinutos || 0));
    } else if (this.modoRefrigerio === 'FIJO' && this.turnoForm.value.horaInicioRefrigerio && this.turnoForm.value.horaFinRefrigerio) {
      const [rih, rim] = this.turnoForm.value.horaInicioRefrigerio.split(':').map(Number);
      const [rfh, rfm] = this.turnoForm.value.horaFinRefrigerio.split(':').map(Number);
      minRef = Math.max(0, (rfh * 60 + rfm) - (rih * 60 + rim));
    }
    const minEfectivos = Math.max(0, minTotales - minRef);
    const hEf = Math.floor(minEfectivos / 60);
    const mEf = minEfectivos % 60;
    const textoEf = `${hEf}h${mEf > 0 ? ' ' + mEf + 'm' : ''} de trabajo efectivo`;
    return cruzaMedianoche ? `${textoEf} (Turno nocturno: cruza medianoche)` : textoEf;
  }

  get esTurnoNocturno(): boolean {
    const ent = this.turnoForm.value.horaEntrada;
    const sal = this.turnoForm.value.horaSalida;
    if (!ent || !sal) return false;
    return ent > sal;
  }

  showDialogToAdd() {
    this.isEditMode = false;
    this.currentTurnoId = null;
    this.modoRefrigerio = 'FLEXIBLE';
    this.duracionRefrigerioMinutos = 60;
    this.turnoForm.reset({
      nombre: '',
      horaEntrada: '08:00',
      horaSalida: '18:00',
      horaInicioRefrigerio: null,
      horaFinRefrigerio: null,
      toleranciaMinutos: 10
    });
    this.entradaUI = this.to12hUI('08:00', this.entradaUI);
    this.salidaUI  = this.to12hUI('18:00', this.salidaUI);
    this.refIniUI  = this.to12hUI('13:00', this.refIniUI);
    this.refFinUI  = this.to12hUI('14:00', this.refFinUI);
    this.displayDialog = true;
  }

  showDialogToEdit(turno: Turno) {
    this.isEditMode = true;
    this.currentTurnoId = turno.id!;

    const ent24 = (turno.horaEntrada || '08:00').slice(0, 5);
    const sal24 = (turno.horaSalida || '18:00').slice(0, 5);
    const hasFijo = !!(turno.horaInicioRefrigerio && turno.horaFinRefrigerio);

    if (turno.tipoRefrigerio === 'FLEXIBLE' || (!turno.tipoRefrigerio && !hasFijo && (turno.duracionRefrigerioMinutos || 0) > 0)) {
      this.modoRefrigerio = 'FLEXIBLE';
      this.duracionRefrigerioMinutos = turno.duracionRefrigerioMinutos || 60;
    } else if (turno.tipoRefrigerio === 'FIJO' || (!turno.tipoRefrigerio && hasFijo)) {
      this.modoRefrigerio = 'FIJO';
      this.duracionRefrigerioMinutos = turno.duracionRefrigerioMinutos || 60;
    } else {
      this.modoRefrigerio = 'SIN_REFRIGERIO';
      this.duracionRefrigerioMinutos = 60;
    }

    const refIni24 = hasFijo ? turno.horaInicioRefrigerio!.slice(0, 5) : '13:00';
    const refFin24 = hasFijo ? turno.horaFinRefrigerio!.slice(0, 5) : '14:00';

    this.entradaUI = this.to12hUI(ent24, this.entradaUI);
    this.salidaUI  = this.to12hUI(sal24, this.salidaUI);
    this.refIniUI  = this.to12hUI(refIni24, this.refIniUI);
    this.refFinUI  = this.to12hUI(refFin24, this.refFinUI);

    this.turnoForm.patchValue({
      nombre: turno.nombre,
      horaEntrada: ent24,
      horaSalida: sal24,
      horaInicioRefrigerio: this.modoRefrigerio === 'FIJO' ? refIni24 : null,
      horaFinRefrigerio: this.modoRefrigerio === 'FIJO' ? refFin24 : null,
      toleranciaMinutos: turno.toleranciaMinutos ?? 10
    });
    this.displayDialog = true;
  }

  save() {
    if (this.turnoForm.invalid) {
      this.messageService.add({ severity: 'error', summary: 'Error', detail: 'Complete el nombre y horarios del turno' });
      return;
    }

    const formValue = this.turnoForm.value;
    const normalizeWithSeconds = (hhmm: string | null | undefined): string | null => {
      if (!hhmm) return null;
      return hhmm.length === 5 ? `${hhmm}:00` : hhmm;
    };

    const turnoData: Turno = {
      nombre: formValue.nombre.trim(),
      horaEntrada: normalizeWithSeconds(formValue.horaEntrada)!,
      horaSalida: normalizeWithSeconds(formValue.horaSalida)!,
      tipoRefrigerio: this.modoRefrigerio,
      duracionRefrigerioMinutos: this.modoRefrigerio === 'FLEXIBLE' ? (Number(this.duracionRefrigerioMinutos) || 60) : null,
      horaInicioRefrigerio: this.modoRefrigerio === 'FIJO' ? normalizeWithSeconds(formValue.horaInicioRefrigerio) : null,
      horaFinRefrigerio: this.modoRefrigerio === 'FIJO' ? normalizeWithSeconds(formValue.horaFinRefrigerio) : null,
      toleranciaMinutos: formValue.toleranciaMinutos ?? 0,
      estado: true
    };

    if (this.isEditMode && this.currentTurnoId) {
      this.turnoService.update(this.currentTurnoId, turnoData).subscribe({
        next: () => {
          this.messageService.add({ severity: 'success', summary: 'Éxito', detail: 'Turno actualizado correctamente' });
          this.loadTurnos();
          this.displayDialog = false;
        },
        error: () => this.messageService.add({ severity: 'error', summary: 'Error', detail: 'Error al actualizar el turno' })
      });
    } else {
      this.turnoService.create(turnoData).subscribe({
        next: () => {
          this.messageService.add({ severity: 'success', summary: 'Éxito', detail: 'Turno creado correctamente' });
          this.loadTurnos();
          this.displayDialog = false;
        },
        error: () => this.messageService.add({ severity: 'error', summary: 'Error', detail: 'Error al crear el turno' })
      });
    }
  }

  delete(turno: Turno) {
    if (confirm(`¿Estás seguro de inhabilitar el turno ${turno.nombre}?`)) {
      this.turnoService.delete(turno.id!).subscribe({
        next: () => {
          this.messageService.add({ severity: 'success', summary: 'Éxito', detail: 'Turno eliminado' });
          this.loadTurnos();
        },
        error: () => this.messageService.add({ severity: 'error', summary: 'Error', detail: 'No se pudo eliminar' })
      });
    }
  }
}
