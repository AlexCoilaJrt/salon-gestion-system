package pe.com.salon.salongestionapi.rrhh.dto;

import lombok.Data;
import pe.com.salon.salongestionapi.rrhh.entity.TipoAsistencia;

import java.time.LocalDate;
import java.time.LocalTime;

@Data
public class AsistenciaResponse {
    private Long id;
    private LocalDate fecha;
    private LocalTime horaEntrada;
    private LocalTime horaInicioDescanso;
    private LocalTime horaFinDescanso;
    private LocalTime horaSalida;
    private Integer tardanzaMinutos;
    private TipoAsistencia tipo;
    private String observaciones;
    private String horasTrabajadas;
    private Long empleadoId;
    private String empleadoNombreCompleto;
    private String empleadoDni;
    private String especialidades;
    private String turnoNombre;
    private LocalTime turnoHoraEntrada;
    private LocalTime turnoHoraSalida;
    private LocalTime turnoHoraInicioRefrigerio;
    private LocalTime turnoHoraFinRefrigerio;
    private String turnoTipoRefrigerio;
    private Integer turnoDuracionRefrigerioMinutos;
    private Integer refrigerioMinutosTomados;
    private Integer excesoRefrigerioMinutos;
    private Integer turnoToleranciaMinutos;
    private String origenMarcacion;
}
