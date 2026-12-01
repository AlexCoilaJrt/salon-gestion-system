package pe.com.salon.salongestionapi.rrhh.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalTime;

@Entity
@Table(name = "turno")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class Turno {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String nombre; // Ej. "Turno Mañana"

    @Column(name = "hora_entrada", nullable = false)
    private LocalTime horaEntrada;

    @Column(name = "hora_salida", nullable = false)
    private LocalTime horaSalida;

    @Column(name = "hora_inicio_refrigerio")
    private LocalTime horaInicioRefrigerio;

    @Column(name = "hora_fin_refrigerio")
    private LocalTime horaFinRefrigerio;

    // Modalidad de refrigerio: "SIN_REFRIGERIO", "FLEXIBLE" (por duración en minutos) o "FIJO" (horario exacto)
    @Column(name = "tipo_refrigerio", length = 20)
    private String tipoRefrigerio = "SIN_REFRIGERIO";

    // Duración permitida en minutos cuando es FLEXIBLE (ej. 30, 45, 60)
    @Column(name = "duracion_refrigerio_minutos")
    private Integer duracionRefrigerioMinutos;

    // Minutos de gracia antes de marcar tardanza
    @Column(name = "tolerancia_minutos")
    private Integer toleranciaMinutos = 0; 
    
    @Column(nullable = false)
    private Boolean estado = true;

    @Transient
    @com.fasterxml.jackson.annotation.JsonIgnore
    public String getTipoRefrigerioEfectivo() {
        if (tipoRefrigerio != null && !tipoRefrigerio.isBlank()) {
            return tipoRefrigerio.trim().toUpperCase();
        }
        if (duracionRefrigerioMinutos != null && duracionRefrigerioMinutos > 0) {
            return "FLEXIBLE";
        }
        if (horaInicioRefrigerio != null && horaFinRefrigerio != null) {
            return "FIJO";
        }
        return "SIN_REFRIGERIO";
    }

    @Transient
    @com.fasterxml.jackson.annotation.JsonIgnore
    public int getDuracionRefrigerioPermitidaMinutos() {
        String tipo = getTipoRefrigerioEfectivo();
        if ("FLEXIBLE".equals(tipo)) {
            return duracionRefrigerioMinutos != null && duracionRefrigerioMinutos > 0 ? duracionRefrigerioMinutos : 60;
        }
        if ("FIJO".equals(tipo) && horaInicioRefrigerio != null && horaFinRefrigerio != null) {
            long mins = java.time.temporal.ChronoUnit.MINUTES.between(horaInicioRefrigerio, horaFinRefrigerio);
            if (mins < 0) mins += 24 * 60;
            return (int) Math.max(0, mins);
        }
        return 0;
    }
}
