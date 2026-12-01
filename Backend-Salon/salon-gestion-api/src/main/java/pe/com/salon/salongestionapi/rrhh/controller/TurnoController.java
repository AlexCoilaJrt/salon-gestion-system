package pe.com.salon.salongestionapi.rrhh.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import pe.com.salon.salongestionapi.rrhh.entity.Turno;
import pe.com.salon.salongestionapi.rrhh.repository.TurnoRepository;
import pe.com.salon.salongestionapi.shared.exception.ResourceNotFoundException;

import java.util.List;

@RestController
@RequestMapping("/api/rrhh/turnos")
@RequiredArgsConstructor
public class TurnoController {

    private final TurnoRepository turnoRepository;

    @GetMapping
    public ResponseEntity<List<Turno>> getAll() {
        return ResponseEntity.ok(turnoRepository.findAll());
    }
    
    @GetMapping("/activos")
    public ResponseEntity<List<Turno>> getActivos() {
        return ResponseEntity.ok(turnoRepository.findByEstadoTrue());
    }

    @PostMapping
    public ResponseEntity<Turno> create(@RequestBody Turno turno) {
        turno.setEstado(true);
        normalizarRefrigerio(turno);
        return ResponseEntity.ok(turnoRepository.save(turno));
    }

    @PutMapping("/{id}")
    public ResponseEntity<Turno> update(@PathVariable Long id, @RequestBody Turno request) {
        Turno turno = turnoRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Turno no encontrado"));
                
        turno.setNombre(request.getNombre());
        turno.setHoraEntrada(request.getHoraEntrada());
        turno.setHoraSalida(request.getHoraSalida());
        turno.setTipoRefrigerio(request.getTipoRefrigerio());
        turno.setDuracionRefrigerioMinutos(request.getDuracionRefrigerioMinutos());
        turno.setHoraInicioRefrigerio(request.getHoraInicioRefrigerio());
        turno.setHoraFinRefrigerio(request.getHoraFinRefrigerio());
        turno.setToleranciaMinutos(request.getToleranciaMinutos());
        if (request.getEstado() != null) {
            turno.setEstado(request.getEstado());
        }
        normalizarRefrigerio(turno);
        
        return ResponseEntity.ok(turnoRepository.save(turno));
    }

    private void normalizarRefrigerio(Turno turno) {
        String tipo = turno.getTipoRefrigerioEfectivo();
        turno.setTipoRefrigerio(tipo);
        if ("FLEXIBLE".equals(tipo)) {
            turno.setHoraInicioRefrigerio(null);
            turno.setHoraFinRefrigerio(null);
            if (turno.getDuracionRefrigerioMinutos() == null || turno.getDuracionRefrigerioMinutos() <= 0) {
                turno.setDuracionRefrigerioMinutos(60);
            }
        } else if ("FIJO".equals(tipo)) {
            if (turno.getHoraInicioRefrigerio() != null && turno.getHoraFinRefrigerio() != null) {
                turno.setDuracionRefrigerioMinutos(turno.getDuracionRefrigerioPermitidaMinutos());
            } else {
                turno.setTipoRefrigerio("SIN_REFRIGERIO");
                turno.setDuracionRefrigerioMinutos(null);
            }
        } else {
            turno.setHoraInicioRefrigerio(null);
            turno.setHoraFinRefrigerio(null);
            turno.setDuracionRefrigerioMinutos(null);
        }
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        Turno turno = turnoRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Turno no encontrado"));
        turno.setEstado(false);
        turnoRepository.save(turno);
        return ResponseEntity.ok().build();
    }
}
