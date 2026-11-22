package pe.com.salon.salongestionapi.rrhh.dto;

import lombok.Data;

@Data
public class EmpleadoResponse {
    private Long id;
    private String nombres;
    private String apellidos;
    private String dni;
    private String email;
    private String telefono;
    private java.time.LocalDate fechaNacimiento;
    private java.time.LocalDate fechaIngreso;
    private Integer edad;
    private String disponibilidad;
    private java.util.List<String> especialidadesNombres;
    private java.util.List<Long> especialidadIds;
    private Long turnoId;
    private String turnoNombre;
    private java.time.LocalTime turnoHoraEntrada;
    private java.time.LocalTime turnoHoraSalida;
    private java.time.LocalTime turnoHoraInicioRefrigerio;
    private java.time.LocalTime turnoHoraFinRefrigerio;
    private Integer turnoToleranciaMinutos;
    private String tipoRemuneracion;
    private java.math.BigDecimal sueldoFijo;
    private Boolean estado;
    private String estadoHorario; // EN_TURNO, EN_REFRIGERIO, FUERA_DE_TURNO, SIN_TURNO, INACTIVO
    private Boolean habilitadoParaAtencion;
    private String motivoNoDisponible;
}
