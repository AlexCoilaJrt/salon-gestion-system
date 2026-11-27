package pe.com.salon.salongestionapi.rrhh.service.impl;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.com.salon.salongestionapi.rrhh.dto.IncentivoRequest;
import pe.com.salon.salongestionapi.rrhh.dto.IncentivoResponse;
import pe.com.salon.salongestionapi.rrhh.entity.IncentivoComision;
import pe.com.salon.salongestionapi.rrhh.entity.Empleado;
import pe.com.salon.salongestionapi.rrhh.entity.RegistroAsistencia;
import pe.com.salon.salongestionapi.rrhh.entity.Comision;
import pe.com.salon.salongestionapi.rrhh.entity.TipoComision;
import pe.com.salon.salongestionapi.rrhh.repository.IncentivoComisionRepository;
import pe.com.salon.salongestionapi.rrhh.repository.EmpleadoRepository;
import pe.com.salon.salongestionapi.rrhh.repository.AsistenciaRepository;
import pe.com.salon.salongestionapi.rrhh.repository.ComisionRepository;
import pe.com.salon.salongestionapi.rrhh.service.IncentivoService;
import pe.com.salon.salongestionapi.rrhh.dto.MonitorComisionResponse;
import pe.com.salon.salongestionapi.rrhh.dto.MonitorComisionPageResponse;
import java.util.Collections;
import pe.com.salon.salongestionapi.rrhh.dto.DetalleLiquidacionResponse;
import pe.com.salon.salongestionapi.rrhh.dto.MonitorComisionResponse.IncentivoAplicado;
import pe.com.salon.salongestionapi.operaciones.entity.TicketDetalle;
import pe.com.salon.salongestionapi.finanzas.service.MotorComisionService;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.math.BigDecimal;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class IncentivoServiceImpl implements IncentivoService {

    private static final ZoneId ZONE_PERU = ZoneId.of("America/Lima");

    private final IncentivoComisionRepository incentivoRepository;
    private final EmpleadoRepository empleadoRepository;
    private final AsistenciaRepository asistenciaRepository;
    private final ComisionRepository comisionRepository;
    private final pe.com.salon.salongestionapi.operaciones.repository.TicketDetalleRepository ticketDetalleRepository;
    private final MotorComisionService motorComisionService;
    private final pe.com.salon.salongestionapi.rrhh.repository.AdelantoRepository adelantoRepository;

    @Override
    @Transactional(readOnly = true)
    public List<IncentivoResponse> findAll() {
        return incentivoRepository.findAll().stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public IncentivoResponse findById(Long id) {
        IncentivoComision incentivo = incentivoRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Incentivo no encontrado"));
        return mapToResponse(incentivo);
    }

    @Override
    @Transactional
    public IncentivoResponse create(IncentivoRequest request) {
        IncentivoComision incentivo = IncentivoComision.builder()
                .nombre(request.getNombre())
                .tipoIncentivo(request.getTipoIncentivo())
                .valor(request.getValor())
                .fechaInicio(request.getFechaInicio())
                .fechaFin(request.getFechaFin())
                .estado(request.getEstado() != null ? request.getEstado() : true)
                .build();

        return mapToResponse(incentivoRepository.save(incentivo));
    }

    @Override
    @Transactional
    public IncentivoResponse update(Long id, IncentivoRequest request) {
        IncentivoComision incentivo = incentivoRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Incentivo no encontrado"));

        incentivo.setNombre(request.getNombre());
        incentivo.setTipoIncentivo(request.getTipoIncentivo());
        incentivo.setValor(request.getValor());
        incentivo.setFechaInicio(request.getFechaInicio());
        incentivo.setFechaFin(request.getFechaFin());
        if (request.getEstado() != null) {
            incentivo.setEstado(request.getEstado());
        }

        return mapToResponse(incentivoRepository.save(incentivo));
    }

    @Override
    @Transactional
    public void delete(Long id) {
        IncentivoComision incentivo = incentivoRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Incentivo no encontrado"));
        incentivo.setEstado(false);
        incentivoRepository.save(incentivo);
    }

    @Override
    @Transactional(readOnly = true)
    public List<IncentivoResponse> getActiveIncentivos() {
        return incentivoRepository.findActiveIncentivos(LocalDateTime.now(ZONE_PERU)).stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public List<MonitorComisionResponse> getMonitorComisiones() {
        return getMonitorComisiones(null, null);
    }

    @Override
    @Transactional(readOnly = true)
    public List<MonitorComisionResponse> getMonitorComisiones(LocalDate fechaInicio, LocalDate fechaFin) {
        LocalDate fInicio = fechaInicio != null ? fechaInicio : LocalDate.now(ZONE_PERU);
        LocalDate fFin = fechaFin != null ? fechaFin : fInicio;

        LocalDateTime inicioRango = fInicio.atStartOfDay();
        LocalDateTime finRango = fFin.atTime(23, 59, 59);

        List<Empleado> empleadosActivos = empleadoRepository.findAll().stream()
                .filter(e -> e.getEstado() != null && e.getEstado())
                .collect(Collectors.toList());

        List<IncentivoComision> incentivosActivos = incentivoRepository.findActiveIncentivosEnRango(inicioRango, finRango);

        List<MonitorComisionResponse> monitorList = new ArrayList<>();
        for (Empleado empleado : empleadosActivos) {
            monitorList.add(construirMonitorEmpleado(empleado, fFin, inicioRango, finRango, incentivosActivos));
        }
        return monitorList;
    }

    @Override
    @Transactional(readOnly = true)
    public MonitorComisionPageResponse getMonitorComisionesPaginado(
            LocalDate fechaInicio,
            LocalDate fechaFin,
            String search,
            int page,
            int size) {
        return getMonitorComisionesPaginado(fechaInicio, fechaFin, search, null, page, size);
    }

    @Override
    @Transactional(readOnly = true)
    public MonitorComisionPageResponse getMonitorComisionesPaginado(
            LocalDate fechaInicio,
            LocalDate fechaFin,
            String search,
            String tipoRemuneracion,
            int page,
            int size) {
        LocalDate fInicio = fechaInicio != null ? fechaInicio : LocalDate.now(ZONE_PERU);
        LocalDate fFin = fechaFin != null ? fechaFin : fInicio;

        LocalDateTime inicioRango = fInicio.atStartOfDay();
        LocalDateTime finRango = fFin.atTime(23, 59, 59);

        List<Empleado> empleadosActivos = empleadoRepository.findAll().stream()
                .filter(e -> e.getEstado() != null && e.getEstado())
                .collect(Collectors.toList());

        List<IncentivoComision> incentivosActivos = incentivoRepository.findActiveIncentivosEnRango(inicioRango, finRango);

        List<MonitorComisionResponse> todosLosMonitores = new ArrayList<>();
        for (Empleado empleado : empleadosActivos) {
            todosLosMonitores.add(construirMonitorEmpleado(empleado, fFin, inicioRango, finRango, incentivosActivos));
        }

        // Filtro por término de búsqueda (search)
        List<MonitorComisionResponse> filtradosPorBusqueda;
        if (search != null && !search.isBlank()) {
            String q = search.trim().toLowerCase();

            // Extraer posible número para búsqueda flexible por ID de orden / ticket
            String qNumero = q.replaceAll("(?i)orden|ticket|#", "").trim();
            Long searchTicketId = null;
            try {
                if (!qNumero.isEmpty()) {
                    searchTicketId = Long.parseLong(qNumero);
                }
            } catch (NumberFormatException ignored) {
            }

            final Long finalTicketId = searchTicketId;

            filtradosPorBusqueda = todosLosMonitores.stream().filter(m -> {
                boolean matchEmpleado = m.getEmpleadoNombreCompleto() != null
                        && m.getEmpleadoNombreCompleto().toLowerCase().contains(q);
                boolean matchServicio = m.getDetallesServicios() != null && m.getDetallesServicios().stream().anyMatch(ds -> {
                    boolean matchNombre = ds.getServicioNombre() != null && ds.getServicioNombre().toLowerCase().contains(q);
                    boolean matchCategoria = ds.getCategoriaNombre() != null && ds.getCategoriaNombre().toLowerCase().contains(q);
                    boolean matchEsp = ds.getEspecialidadAplicada() != null && ds.getEspecialidadAplicada().toLowerCase().contains(q);

                    boolean matchTicket = false;
                    if (ds.getTicketId() != null) {
                        long tId = ds.getTicketId();
                        String tIdStr = String.valueOf(tId);
                        String tIdPadded = String.format("%04d", tId);
                        matchTicket = (finalTicketId != null && tId == finalTicketId)
                                || tIdStr.contains(q)
                                || tIdPadded.contains(q)
                                || ("#" + tIdPadded).contains(q)
                                || ("orden #" + tIdPadded).contains(q)
                                || (!qNumero.isEmpty() && tIdPadded.contains(qNumero))
                                || (!qNumero.isEmpty() && tIdStr.contains(qNumero));
                    }
                    return matchNombre || matchCategoria || matchEsp || matchTicket;
                });
                return matchEmpleado || matchServicio;
            }).collect(Collectors.toList());
        } else {
            filtradosPorBusqueda = todosLosMonitores;
        }

        // Contadores por modalidad sobre la lista filtrada por búsqueda
        long countTodos = filtradosPorBusqueda.size();
        long countSoloComision = filtradosPorBusqueda.stream()
                .filter(m -> m.getTipoRemuneracion() == null || "SOLO_COMISION".equalsIgnoreCase(m.getTipoRemuneracion()))
                .count();
        long countHibrido = filtradosPorBusqueda.stream()
                .filter(m -> "HIBRIDO".equalsIgnoreCase(m.getTipoRemuneracion()))
                .count();
        long countSoloFijo = filtradosPorBusqueda.stream()
                .filter(m -> "SOLO_FIJO".equalsIgnoreCase(m.getTipoRemuneracion()))
                .count();

        // Filtro adicional por modalidad de remuneración (SOLO_COMISION, HIBRIDO, SOLO_FIJO)
        List<MonitorComisionResponse> filtrados;
        if (tipoRemuneracion != null && !tipoRemuneracion.isBlank() && !"TODOS".equalsIgnoreCase(tipoRemuneracion)) {
            String tipoFiltro = tipoRemuneracion.trim().toUpperCase();
            filtrados = filtradosPorBusqueda.stream()
                    .filter(m -> {
                        String tr = (m.getTipoRemuneracion() != null && !m.getTipoRemuneracion().isBlank())
                                ? m.getTipoRemuneracion().toUpperCase()
                                : "SOLO_COMISION";
                        return tipoFiltro.equals(tr);
                    })
                    .collect(Collectors.toList());
        } else {
            filtrados = filtradosPorBusqueda;
        }

        // Ordenar: primero especialistas con ventas reales (de mayor a menor venta), luego por nombre alfabéticamente
        filtrados = new ArrayList<>(filtrados);
        filtrados.sort(
                Comparator.comparing((MonitorComisionResponse m) -> m.getVentasHoy() != null ? m.getVentasHoy() : BigDecimal.ZERO)
                        .reversed()
                        .thenComparing(m -> m.getEmpleadoNombreCompleto() != null ? m.getEmpleadoNombreCompleto().toLowerCase() : "")
        );

        // Métricas globales del período sobre la lista completa filtrada
        BigDecimal totalVentasPeriodo = filtrados.stream()
                .map(m -> m.getVentasHoy() != null ? m.getVentasHoy() : BigDecimal.ZERO)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal totalComisionesPeriodo = filtrados.stream()
                .map(m -> m.getComisionesGanadasHoy() != null ? m.getComisionesGanadasHoy() : BigDecimal.ZERO)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal totalSueldoFijoPeriodo = filtrados.stream()
                .map(m -> m.getSueldoFijoPeriodo() != null ? m.getSueldoFijoPeriodo() : BigDecimal.ZERO)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        long empleadosConSueldoFijo = filtrados.stream()
                .filter(m -> "SOLO_FIJO".equalsIgnoreCase(m.getTipoRemuneracion())
                        || "HIBRIDO".equalsIgnoreCase(m.getTipoRemuneracion()))
                .count();

        long empleadosConVentas = filtrados.stream()
                .filter(m -> m.getVentasHoy() != null && m.getVentasHoy().compareTo(BigDecimal.ZERO) > 0)
                .count();

        long totalElements = filtrados.size();
        int safeSize = size > 0 ? size : 10;
        int totalPages = (int) Math.ceil((double) totalElements / safeSize);
        if (totalPages == 0) totalPages = 1;
        int safePage = Math.max(0, page);

        int fromIndex = safePage * safeSize;
        List<MonitorComisionResponse> contentPaginado;
        if (fromIndex >= filtrados.size()) {
            contentPaginado = Collections.emptyList();
        } else {
            int toIndex = Math.min(fromIndex + safeSize, filtrados.size());
            contentPaginado = filtrados.subList(fromIndex, toIndex);
        }

        return MonitorComisionPageResponse.builder()
                .content(contentPaginado)
                .pageNumber(safePage)
                .pageSize(safeSize)
                .totalElements(totalElements)
                .totalPages(totalPages)
                .isLast(safePage >= totalPages - 1)
                .totalVentasPeriodo(totalVentasPeriodo)
                .totalComisionesPeriodo(totalComisionesPeriodo)
                .totalSueldoFijoPeriodo(totalSueldoFijoPeriodo)
                .empleadosConSueldoFijo(empleadosConSueldoFijo)
                .empleadosConVentas(empleadosConVentas)
                .totalEmpleados(totalElements)
                .countTodos(countTodos)
                .countSoloComision(countSoloComision)
                .countHibrido(countHibrido)
                .countSoloFijo(countSoloFijo)
                .build();
    }

    private MonitorComisionResponse construirMonitorEmpleado(
            Empleado empleado,
            LocalDate fFin,
            LocalDateTime inicioRango,
            LocalDateTime finRango,
            List<IncentivoComision> incentivosActivos) {
        MonitorComisionResponse response = new MonitorComisionResponse();
        response.setEmpleadoId(empleado.getId());
        response.setEmpleadoNombreCompleto(empleado.getNombres() + " " + empleado.getApellidos());

        // Determinar Asistencia real en el período consultado (Zona Horaria Perú)
        boolean asistenciaActiva = false;
        LocalDate hoyPeru = LocalDate.now(ZONE_PERU);
        LocalDate fInicio = inicioRango.toLocalDate();
        if (!hoyPeru.isBefore(fInicio) && !hoyPeru.isAfter(fFin)) {
            java.util.Optional<RegistroAsistencia> asistenciaHoyOpt = asistenciaRepository
                    .findByEmpleadoIdAndFecha(empleado.getId(), hoyPeru);
            if (asistenciaHoyOpt.isPresent()) {
                RegistroAsistencia asis = asistenciaHoyOpt.get();
                asistenciaActiva = asis.getHoraEntrada() != null && asis.getHoraSalida() == null;
            }
        } else {
            java.util.Optional<RegistroAsistencia> asistenciaOpt = asistenciaRepository
                    .findByEmpleadoIdAndFecha(empleado.getId(), fFin);
            if (asistenciaOpt.isPresent()) {
                asistenciaActiva = asistenciaOpt.get().getHoraEntrada() != null;
            }
        }
        response.setAsistenciaActiva(asistenciaActiva);
        response.setEnTurno(asistenciaActiva);

        // Determinar Tipo de Remuneración y Comisión Base
        String tipoRem = empleado.getTipoRemuneracionEfectivo();
        BigDecimal sueldoFijoEmp = empleado.getSueldoFijoEfectivo();
        response.setTipoRemuneracion(tipoRem);

        BigDecimal basePorc = BigDecimal.ZERO;
        BigDecimal baseMonto = BigDecimal.ZERO;

        if ("SOLO_FIJO".equalsIgnoreCase(tipoRem)) {
            baseMonto = sueldoFijoEmp;
        } else if ("SOLO_COMISION".equalsIgnoreCase(tipoRem)) {
            baseMonto = BigDecimal.ZERO;
            if (empleado.getEspecialidades() != null) {
                for (pe.com.salon.salongestionapi.rrhh.entity.Especialidad esp : empleado.getEspecialidades()) {
                    if (esp.getEstado() && esp.getPorcentajeComision() != null) {
                        basePorc = basePorc.add(esp.getPorcentajeComision());
                    }
                }
            }
        } else { // HIBRIDO
            baseMonto = sueldoFijoEmp;
            if (empleado.getEspecialidades() != null) {
                for (pe.com.salon.salongestionapi.rrhh.entity.Especialidad esp : empleado.getEspecialidades()) {
                    if (esp.getEstado() && esp.getPorcentajeComision() != null) {
                        basePorc = basePorc.add(esp.getPorcentajeComision());
                    }
                }
            }
        }
        response.setBasePorcentaje(basePorc);
        response.setBaseMontoFijo(baseMonto);

        // Aplicar Incentivos
        BigDecimal totalPorc = basePorc;
        BigDecimal totalMonto = baseMonto;
        List<IncentivoAplicado> aplicados = new ArrayList<>();

        if (asistenciaActiva) {
            for (IncentivoComision inc : incentivosActivos) {
                IncentivoAplicado app = new IncentivoAplicado();
                app.setNombre(inc.getNombre());
                app.setTipo(inc.getTipoIncentivo().name());
                app.setValor(inc.getValor());
                aplicados.add(app);

                if (inc.getTipoIncentivo() == TipoComision.PORCENTAJE) {
                    totalPorc = totalPorc.add(inc.getValor());
                } else {
                    totalMonto = totalMonto.add(inc.getValor());
                }
            }
        }

        response.setIncentivosAplicados(aplicados);
        response.setTotalComisionPorcentaje(totalPorc);
        response.setTotalComisionMontoFijo(totalMonto);

        // Calcular ventas del rango solicitado (Día, Semana o Rango)
        BigDecimal ventasPeriodo = ticketDetalleRepository.sumVentasEmpleadoEnPeriodo(empleado.getId(), inicioRango, finRango);
        response.setVentasHoy(ventasPeriodo != null ? ventasPeriodo : BigDecimal.ZERO);

        List<TicketDetalle> detallesPeriodo = ticketDetalleRepository.findByEmpleadoAndFechaRango(empleado.getId(), inicioRango, finRango);
        List<MonitorComisionResponse.DetalleServicio> detalleServicios = new ArrayList<>();
        BigDecimal comisionGanadaTotal = BigDecimal.ZERO;

        for (TicketDetalle detalle : detallesPeriodo) {
            Long especialidadId = null;
            String servicioNombre = "Servicio / Producto";
            String categoriaNombre = "-";
            String especialidadAplicada = "-";

            if (detalle.getServicio() != null) {
                servicioNombre = detalle.getServicio().getNombre();
                if (detalle.getServicio().getCategoria() != null) {
                    categoriaNombre = detalle.getServicio().getCategoria().getNombre();
                }
                if (detalle.getServicio().getEspecialidadRequerida() != null) {
                    especialidadId = detalle.getServicio().getEspecialidadRequerida().getId();
                    especialidadAplicada = detalle.getServicio().getEspecialidadRequerida().getNombre();
                }
            } else if (detalle.getProducto() != null) {
                servicioNombre = detalle.getProducto().getNombre();
                categoriaNombre = "Producto";
            }

            LocalDate fechaVenta = (detalle.getTicket() != null && detalle.getTicket().getFechaEmision() != null)
                    ? detalle.getTicket().getFechaEmision().toLocalDate()
                    : fFin;

            BigDecimal comisionVenta = motorComisionService.calcularComision(
                    detalle.getServicio(),
                    empleado.getId(),
                    especialidadId,
                    detalle.getSubtotal(),
                    fechaVenta);

            BigDecimal porcentajeExtra = totalPorc.subtract(basePorc);
            BigDecimal gananciaFinalLinea = comisionVenta;
            if (comisionVenta.compareTo(BigDecimal.ZERO) > 0) {
                if (porcentajeExtra.compareTo(BigDecimal.ZERO) > 0 && detalle.getSubtotal() != null) {
                    gananciaFinalLinea = gananciaFinalLinea.add(
                            detalle.getSubtotal().multiply(porcentajeExtra).divide(new BigDecimal("100"), 2,
                                    java.math.RoundingMode.HALF_UP));
                }
                gananciaFinalLinea = gananciaFinalLinea.add(totalMonto.subtract(baseMonto));
            }

            // Comision congelada al cobrar: tiene prioridad sobre las reglas vigentes
            if (detalle.getComisionMonto() != null) {
                gananciaFinalLinea = detalle.getComisionMonto();
            }
            if ("SOLO_FIJO".equalsIgnoreCase(tipoRem)) {
                gananciaFinalLinea = BigDecimal.ZERO;
            }

            comisionGanadaTotal = comisionGanadaTotal.add(gananciaFinalLinea);

            MonitorComisionResponse.DetalleServicio ds = new MonitorComisionResponse.DetalleServicio();
            Long ticketId = (detalle.getTicket() != null) ? detalle.getTicket().getId() : null;
            ds.setTicketId(ticketId);
            ds.setServicioNombre(servicioNombre);
            ds.setCategoriaNombre(categoriaNombre);
            ds.setEspecialidadAplicada(especialidadAplicada);
            ds.setTipoPago("SOLO_FIJO".equalsIgnoreCase(tipoRem) || gananciaFinalLinea.compareTo(BigDecimal.ZERO) == 0 ? "Sueldo Fijo" : "Comisión");
            BigDecimal porcentajeRealLinea = BigDecimal.ZERO;
            if (!"SOLO_FIJO".equalsIgnoreCase(tipoRem)) {
                if (detalle.getComisionPorcentaje() != null && detalle.getComisionPorcentaje().compareTo(BigDecimal.ZERO) > 0) {
                    porcentajeRealLinea = detalle.getComisionPorcentaje();
                } else if (detalle.getSubtotal() != null && detalle.getSubtotal().compareTo(BigDecimal.ZERO) > 0) {
                    porcentajeRealLinea = gananciaFinalLinea.multiply(new BigDecimal("100"))
                            .divide(detalle.getSubtotal(), 2, java.math.RoundingMode.HALF_UP);
                }
            }
            ds.setPorcentajeAplicado(porcentajeRealLinea);
            ds.setPrecioCobrado(detalle.getSubtotal());
            ds.setComisionGanada(gananciaFinalLinea);
            LocalDateTime fechaHoraVenta = (detalle.getTicket() != null && detalle.getTicket().getFechaEmision() != null)
                    ? detalle.getTicket().getFechaEmision()
                    : inicioRango;
            ds.setFechaHora(fechaHoraVenta);
            detalleServicios.add(ds);
        }

        // Si el especialista comisiona por servicios y su porcentaje base en especialidad está en 0,
        // reflejar el porcentaje real efectivo calculado sobre sus ventas reales del período
        if (!"SOLO_FIJO".equalsIgnoreCase(tipoRem)
                && response.getTotalComisionPorcentaje() != null
                && response.getTotalComisionPorcentaje().compareTo(BigDecimal.ZERO) == 0
                && response.getVentasHoy() != null
                && response.getVentasHoy().compareTo(BigDecimal.ZERO) > 0
                && comisionGanadaTotal.compareTo(BigDecimal.ZERO) > 0) {
            BigDecimal porcEfectivo = comisionGanadaTotal.multiply(new BigDecimal("100"))
                    .divide(response.getVentasHoy(), 2, java.math.RoundingMode.HALF_UP);
            response.setTotalComisionPorcentaje(porcEfectivo);
        }

        // Calcular sueldo fijo proporcional del periodo (solo para SOLO_FIJO e HIBRIDO)
        // Sueldo proporcional con la misma formula que Liquidaciones: sueldo / 30 x dias
        BigDecimal montoFijoPeriodo = BigDecimal.ZERO;
        if ("SOLO_FIJO".equalsIgnoreCase(tipoRem) || "HIBRIDO".equalsIgnoreCase(tipoRem)) {
            montoFijoPeriodo = calcularSueldoProporcional(
                    baseMonto, inicioRango.toLocalDate(), fFin, empleado.getFechaIngreso());
        }

        if ("SOLO_FIJO".equalsIgnoreCase(tipoRem)) {
            comisionGanadaTotal = BigDecimal.ZERO;
        }

        BigDecimal gananciaTotal = montoFijoPeriodo.add(comisionGanadaTotal);

        // comisionesGanadasHoy contiene EXCLUSIVAMENTE las comisiones reales generadas por ventas/servicios
        response.setComisionesGanadasHoy(comisionGanadaTotal);
        response.setSueldoFijoPeriodo(montoFijoPeriodo);
        response.setGananciaTotalPeriodo(gananciaTotal);
        response.setDetallesServicios(detalleServicios);
        return response;
    }

    @Override
    @Transactional(readOnly = true)
    public List<pe.com.salon.salongestionapi.rrhh.dto.LiquidacionResponse> getLiquidaciones(LocalDate fechaInicio,
            LocalDate fechaFin) {
        List<pe.com.salon.salongestionapi.rrhh.dto.LiquidacionResponse> liquidaciones = new ArrayList<>();
        List<Empleado> empleadosActivos = empleadoRepository.findAll().stream()
                .filter(e -> e.getEstado() != null && e.getEstado())
                .collect(Collectors.toList());

        LocalDateTime inicioPeriodo = fechaInicio.atStartOfDay();
        LocalDateTime finPeriodo = fechaFin.atTime(23, 59, 59);
        List<IncentivoComision> incentivosActivos = incentivoRepository.findActiveIncentivos(LocalDateTime.now());

        for (Empleado empleado : empleadosActivos) {
            liquidaciones.add(
                    calcularLiquidacion(empleado, fechaInicio, fechaFin, inicioPeriodo, finPeriodo, incentivosActivos));
        }

        return liquidaciones;
    }

    @Override
    @Transactional(readOnly = true)
    public pe.com.salon.salongestionapi.rrhh.dto.LiquidacionResponse calcularLiquidacionEmpleado(Long empleadoId,
            LocalDate fechaInicio, LocalDate fechaFin) {
        Empleado empleado = empleadoRepository.findById(empleadoId)
                .orElseThrow(() -> new RuntimeException("Empleado no encontrado con id: " + empleadoId));
        List<IncentivoComision> incentivosActivos = incentivoRepository.findActiveIncentivos(LocalDateTime.now());
        return calcularLiquidacion(empleado, fechaInicio, fechaFin, fechaInicio.atStartOfDay(),
                fechaFin.atTime(23, 59, 59), incentivosActivos);
    }

    /**
     * Sueldo fijo proporcional segun la practica laboral peruana: todos los meses valen 30 dias.
     * Sueldo proporcional = (sueldo mensual / 30) x dias del periodo.
     * Un mes calendario completo paga el sueldo integro (aunque tenga 28, 29 o 31 dias).
     * Si el empleado ingreso dentro del periodo, solo cuenta desde su fecha de ingreso.
     */
    private BigDecimal calcularSueldoProporcional(BigDecimal sueldoMensual, LocalDate inicio, LocalDate fin,
            LocalDate fechaIngreso) {
        if (sueldoMensual == null || sueldoMensual.compareTo(BigDecimal.ZERO) <= 0) {
            return BigDecimal.ZERO;
        }
        LocalDate desde = (fechaIngreso != null && fechaIngreso.isAfter(inicio)) ? fechaIngreso : inicio;
        if (desde.isAfter(fin)) {
            return BigDecimal.ZERO;
        }
        long diasComerciales = 0;
        LocalDate cursor = desde;
        while (!cursor.isAfter(fin)) {
            LocalDate finMes = cursor.withDayOfMonth(cursor.lengthOfMonth());
            LocalDate tramoFin = finMes.isBefore(fin) ? finMes : fin;
            long dias = java.time.temporal.ChronoUnit.DAYS.between(cursor, tramoFin) + 1;
            boolean mesCompleto = cursor.getDayOfMonth() == 1 && tramoFin.equals(finMes);
            diasComerciales += mesCompleto ? 30 : Math.min(dias, 30);
            cursor = tramoFin.plusDays(1);
        }
        return sueldoMensual.multiply(new BigDecimal(diasComerciales))
                .divide(new BigDecimal(30), 2, java.math.RoundingMode.HALF_UP);
    }

    private pe.com.salon.salongestionapi.rrhh.dto.LiquidacionResponse calcularLiquidacion(Empleado empleado,
            LocalDate fechaInicio, LocalDate fechaFin,
            LocalDateTime inicioPeriodo, LocalDateTime finPeriodo,
            List<IncentivoComision> incentivosActivos) {
        pe.com.salon.salongestionapi.rrhh.dto.LiquidacionResponse response = new pe.com.salon.salongestionapi.rrhh.dto.LiquidacionResponse();
        response.setEmpleadoId(empleado.getId());
        response.setEmpleadoNombreCompleto(empleado.getNombres() + " " + empleado.getApellidos());

        // 1. Calcular Sueldo Fijo Proporcional
        String tipoRem = empleado.getTipoRemuneracionEfectivo();
        BigDecimal sueldoFijo = "SOLO_COMISION".equalsIgnoreCase(tipoRem)
                ? BigDecimal.ZERO : empleado.getSueldoFijoEfectivo();

        LocalDate fechaIngreso = empleado.getFechaIngreso();
        BigDecimal sueldoFijoProporcional = calcularSueldoProporcional(sueldoFijo, fechaInicio, fechaFin, fechaIngreso);
        LocalDate desde = (fechaIngreso != null && fechaIngreso.isAfter(fechaInicio)) ? fechaIngreso : fechaInicio;
        long diasTrabajados = desde.isAfter(fechaFin) ? 0
                : java.time.temporal.ChronoUnit.DAYS.between(desde, fechaFin) + 1;

        response.setDiasAsistidos((int) diasTrabajados);
        response.setSueldoFijoProporcional(sueldoFijoProporcional);

        // 2. Ventas en el periodo
        BigDecimal ventas = ticketDetalleRepository.sumVentasEmpleadoEnPeriodo(empleado.getId(), inicioPeriodo,
                finPeriodo);
        response.setTotalVentas(ventas != null ? ventas : BigDecimal.ZERO);

        // 3. Comisiones exactas por servicio
        BigDecimal comisionGanadaTotal = BigDecimal.ZERO;
        if (!"SOLO_FIJO".equalsIgnoreCase(tipoRem)) {
            comisionGanadaTotal = calcularLineasLiquidacion(empleado.getId(), inicioPeriodo, finPeriodo,
                    incentivosActivos)
                    .stream()
                    .map(DetalleLiquidacionResponse::getComision)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
        }

        response.setTotalComision(comisionGanadaTotal);

        // 4. Descuentos y Total (suma de adelantos activos en el periodo)
        BigDecimal totalAdelantos = adelantoRepository.sumAdelantosEnPeriodo(empleado.getId(), fechaInicio, fechaFin);
        response.setDescuentosAdelantos(totalAdelantos != null ? totalAdelantos : BigDecimal.ZERO);
        BigDecimal totalPagar = response.getSueldoFijoProporcional()
                .add(response.getTotalComision())
                .subtract(response.getDescuentosAdelantos());
        response.setTotalPagar(totalPagar.compareTo(BigDecimal.ZERO) < 0 ? BigDecimal.ZERO : totalPagar);

        return response;
    }

    @Override
    @Transactional(readOnly = true)
    public List<DetalleLiquidacionResponse> getDetalleLiquidacion(Long empleadoId, LocalDate fechaInicio,
            LocalDate fechaFin) {
        List<IncentivoComision> incentivosActivos = incentivoRepository.findActiveIncentivos(LocalDateTime.now());
        return calcularLineasLiquidacion(empleadoId, fechaInicio.atStartOfDay(), fechaFin.atTime(23, 59, 59),
                incentivosActivos);
    }

    /**
     * Calcula, línea por línea, la comisión de cada servicio/producto vendido por
     * el empleado en el periodo.
     * Lo usan tanto el total de la liquidación como su desglose, para que siempre
     * cuadren.
     */
    private List<DetalleLiquidacionResponse> calcularLineasLiquidacion(Long empleadoId, LocalDateTime inicioPeriodo,
            LocalDateTime finPeriodo, List<IncentivoComision> incentivosActivos) {
        BigDecimal porcentajeExtra = BigDecimal.ZERO;
        BigDecimal montoFijoExtra = BigDecimal.ZERO;
        // Para ser exactos, los incentivos extra aplican si asistió.
        // Como esto es mensual, sumamos incentivos que aplicaban. Simplificamos usando
        // los incentivos actuales.
        for (IncentivoComision inc : incentivosActivos) {
            if (inc.getTipoIncentivo() == TipoComision.PORCENTAJE) {
                porcentajeExtra = porcentajeExtra.add(inc.getValor());
            } else {
                montoFijoExtra = montoFijoExtra.add(inc.getValor());
            }
        }

        List<DetalleLiquidacionResponse> lineas = new ArrayList<>();
        for (TicketDetalle detalle : ticketDetalleRepository.findByEmpleadoAndFechaRango(empleadoId, inicioPeriodo,
                finPeriodo)) {
            Long especialidadId = null;
            if (detalle.getServicio() != null && detalle.getServicio().getEspecialidadRequerida() != null) {
                especialidadId = detalle.getServicio().getEspecialidadRequerida().getId();
            }

            LocalDate fechaServicio = (detalle.getTicket() != null && detalle.getTicket().getFechaEmision() != null)
                    ? detalle.getTicket().getFechaEmision().toLocalDate()
                    : LocalDate.now();
            BigDecimal comisionVenta = motorComisionService.calcularComision(
                    detalle.getServicio(),
                    empleadoId,
                    especialidadId,
                    detalle.getSubtotal(),
                    fechaServicio);

            BigDecimal gananciaLinea = comisionVenta;
            if (comisionVenta.compareTo(BigDecimal.ZERO) > 0) {
                if (porcentajeExtra.compareTo(BigDecimal.ZERO) > 0 && detalle.getSubtotal() != null) {
                    gananciaLinea = gananciaLinea.add(
                            detalle.getSubtotal().multiply(porcentajeExtra).divide(new BigDecimal("100"), 2,
                                    java.math.RoundingMode.HALF_UP));
                }
                gananciaLinea = gananciaLinea.add(montoFijoExtra);
            }

            DetalleLiquidacionResponse linea = new DetalleLiquidacionResponse();
            if (detalle.getTicket() != null) {
                linea.setTicketId(detalle.getTicket().getId());
                linea.setFecha(detalle.getTicket().getFechaEmision());
                linea.setCliente(nombreCliente(detalle.getTicket()));
            }
            if (detalle.getServicio() != null) {
                linea.setTipo("SERVICIO");
                linea.setDescripcion(detalle.getServicio().getNombre());
            } else {
                linea.setTipo("PRODUCTO");
                linea.setDescripcion(detalle.getProducto() != null ? detalle.getProducto().getNombre() : "Producto");
            }
            linea.setCantidad(detalle.getCantidad());
            linea.setPrecioUnitario(detalle.getPrecioUnitario());
            linea.setSubtotal(detalle.getSubtotal());
            // Comision congelada al cobrar: tiene prioridad sobre las reglas vigentes
            if (detalle.getComisionMonto() != null) {
                gananciaLinea = detalle.getComisionMonto();
            }
            linea.setComision(gananciaLinea);
            lineas.add(linea);
        }
        return lineas;
    }

    private String nombreCliente(pe.com.salon.salongestionapi.operaciones.entity.Ticket ticket) {
        if (ticket.getNombreClienteNoRegistrado() != null && !ticket.getNombreClienteNoRegistrado().isBlank()) {
            return ticket.getNombreClienteNoRegistrado();
        }
        if (ticket.getCliente() != null) {
            String nombre = ((ticket.getCliente().getNombres() != null ? ticket.getCliente().getNombres() : "") + " "
                    + (ticket.getCliente().getApellidos() != null ? ticket.getCliente().getApellidos() : "")).trim();
            return nombre.isEmpty() ? "Público General" : nombre;
        }
        return "Público General";
    }

    private IncentivoResponse mapToResponse(IncentivoComision incentivo) {
        IncentivoResponse response = new IncentivoResponse();
        response.setId(incentivo.getId());
        response.setNombre(incentivo.getNombre());
        response.setTipoIncentivo(incentivo.getTipoIncentivo());
        response.setValor(incentivo.getValor());
        response.setFechaInicio(incentivo.getFechaInicio());
        response.setFechaFin(incentivo.getFechaFin());
        response.setEstado(incentivo.getEstado());
        response.setFechaRegistro(incentivo.getFechaRegistro());
        return response;
    }
}
