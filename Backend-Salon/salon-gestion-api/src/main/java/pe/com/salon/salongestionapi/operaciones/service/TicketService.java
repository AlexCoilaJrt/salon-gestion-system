package pe.com.salon.salongestionapi.operaciones.service;

import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import pe.com.salon.salongestionapi.catalogo.entity.Producto;
import pe.com.salon.salongestionapi.catalogo.entity.Servicio;
import pe.com.salon.salongestionapi.catalogo.repository.ProductoRepository;
import pe.com.salon.salongestionapi.catalogo.repository.ServicioRepository;
import pe.com.salon.salongestionapi.operaciones.dto.TicketDetalleRequest;
import pe.com.salon.salongestionapi.operaciones.dto.TicketDetalleResponse;
import pe.com.salon.salongestionapi.operaciones.dto.TicketRequest;
import pe.com.salon.salongestionapi.operaciones.dto.TicketResponse;
import pe.com.salon.salongestionapi.operaciones.entity.Cliente;
import pe.com.salon.salongestionapi.operaciones.entity.SesionCaja;
import pe.com.salon.salongestionapi.operaciones.entity.Ticket;
import pe.com.salon.salongestionapi.operaciones.entity.TicketDetalle;
import pe.com.salon.salongestionapi.operaciones.repository.ClienteRepository;
import pe.com.salon.salongestionapi.operaciones.repository.SesionCajaRepository;
import pe.com.salon.salongestionapi.operaciones.repository.TicketRepository;
import pe.com.salon.salongestionapi.operaciones.repository.TicketDetalleRepository;
import pe.com.salon.salongestionapi.rrhh.entity.Empleado;
import pe.com.salon.salongestionapi.rrhh.repository.EmpleadoRepository;
import pe.com.salon.salongestionapi.shared.exception.ResourceNotFoundException;
import pe.com.salon.salongestionapi.fidelizacion.service.FidelizacionService;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class TicketService {

    private static final ZoneId ZONE_PERU = ZoneId.of("America/Lima");

    private final TicketRepository ticketRepository;
    private final TicketDetalleRepository ticketDetalleRepository;
    private final SesionCajaRepository sesionCajaRepository;
    private final ClienteRepository clienteRepository;
    private final ServicioRepository servicioRepository;
    private final ProductoRepository productoRepository;
    private final EmpleadoRepository empleadoRepository;
    private final pe.com.salon.salongestionapi.rrhh.service.EmpleadoService empleadoService;
    private final FidelizacionService fidelizacionService;
    private final pe.com.salon.salongestionapi.finanzas.service.ComisionTicketService comisionTicketService;
    private final jakarta.persistence.EntityManager entityManager;

    // Puntos que se otorgan por cada sol gastado (GAP 6: Fidelización)
    private static final int PUNTOS_POR_SOL = 1;

    @Transactional
    public TicketResponse generarOrden(TicketRequest request) {
        // 1. Buscar al cliente (Opcional - con Fallback para Base de Datos)
        Cliente cliente = null;
        if (request.getClienteId() != null) {
            cliente = clienteRepository.findById(request.getClienteId())
                    .orElseThrow(() -> new ResourceNotFoundException("Cliente no encontrado con id: " + request.getClienteId()));
        } else {
            // Creamos o buscamos un cliente genérico porque la BD exige un cliente_id
            cliente = clienteRepository.findById(1L).orElseGet(() -> {
                Cliente fallback = new Cliente();
                fallback.setNombres("Público");
                fallback.setApellidos("General");
                return clienteRepository.save(fallback);
            });
        }

        SesionCaja sesionActiva = sesionCajaRepository.findByEstadoTrue()
                .orElseThrow(() -> new RuntimeException("No se puede generar cartilla porque no hay una caja abierta en el sistema. Debe abrir la caja primero."));

        // 2. Preparar cabecera de la Orden
        LocalDateTime ahoraPeru = LocalDateTime.now(ZONE_PERU);
        Ticket ticket = new Ticket();
        ticket.setFechaEmision(ahoraPeru);
        ticket.setFechaInicioAtencion(ahoraPeru);
        ticket.setEstado(pe.com.salon.salongestionapi.operaciones.entity.EstadoTicket.PENDIENTE_PAGO);
        ticket.setMetodoPago(pe.com.salon.salongestionapi.operaciones.entity.MetodoPago.POR_DEFINIR);
        ticket.setSesionCaja(sesionActiva);
        ticket.setCliente(cliente);
        ticket.setNombreClienteNoRegistrado(request.getNombreClienteNoRegistrado());

        BigDecimal totalVenta = BigDecimal.ZERO;

        // 3. Procesar Detalles
        for (TicketDetalleRequest detReq : request.getDetalles()) {
            TicketDetalle detalle = new TicketDetalle();
            detalle.setCantidad(detReq.getCantidad());
            BigDecimal precioUnitario = BigDecimal.ZERO;

            if (detReq.getServicioId() != null) {
                Servicio servicio = servicioRepository.findById(detReq.getServicioId())
                        .orElseThrow(() -> new ResourceNotFoundException("Servicio no encontrado con id: " + detReq.getServicioId()));
                detalle.setServicio(servicio);
                precioUnitario = (detReq.getPrecioUnitario() != null && detReq.getPrecioUnitario().compareTo(BigDecimal.ZERO) >= 0)
                        ? detReq.getPrecioUnitario()
                        : servicio.getPrecioBase();
            } else if (detReq.getProductoId() != null) {
                Producto producto = productoRepository.findById(detReq.getProductoId())
                        .orElseThrow(() -> new ResourceNotFoundException("Producto no encontrado con id: " + detReq.getProductoId()));
                detalle.setProducto(producto);
                precioUnitario = producto.getPrecioVenta();
                // NO descontamos stock aún porque es solo una orden pendiente
            } else {
                throw new RuntimeException("Cada detalle debe tener un servicioId o un productoId");
            }

            // El empleado puede ser null en esta etapa, pero si se asigna se valida su turno y estado activo
            if (detReq.getEmpleadoId() != null) {
                Empleado empleado = empleadoRepository.findById(detReq.getEmpleadoId())
                        .orElseThrow(() -> new ResourceNotFoundException("Empleado no encontrado con id: " + detReq.getEmpleadoId()));
                empleadoService.validarEmpleadoHabilitadoParaTicket(empleado);
                empleado.setDisponibilidad(pe.com.salon.salongestionapi.rrhh.entity.EstadoDisponibilidad.EN_ATENCION);
                empleadoRepository.save(empleado);
                detalle.setEmpleado(empleado);
            }

            detalle.setPrecioUnitario(precioUnitario);
            BigDecimal subtotal = precioUnitario.multiply(BigDecimal.valueOf(detReq.getCantidad()));
            detalle.setSubtotal(subtotal);
            totalVenta = totalVenta.add(subtotal);

            ticket.addDetalle(detalle);
        }

        ticket.setTotal(totalVenta);
        Ticket guardado = ticketRepository.save(ticket);
        
        return mapToResponse(guardado);
    }

    @Transactional
    public TicketResponse emitirTicket(TicketRequest request) {
        // 1. Validar que la caja esté abierta
        SesionCaja sesionActiva = sesionCajaRepository.findByEstadoTrue()
                .orElseThrow(() -> new RuntimeException("No se puede emitir ticket porque no hay una caja abierta"));

        // 2. Buscar al cliente (Opcional - con Fallback para Base de Datos)
        Cliente cliente = null;
        if (request.getClienteId() != null) {
            cliente = clienteRepository.findById(request.getClienteId())
                    .orElseThrow(() -> new ResourceNotFoundException("Cliente no encontrado con id: " + request.getClienteId()));
        } else {
            // Creamos o buscamos un cliente genérico porque la BD exige un cliente_id
            cliente = clienteRepository.findById(1L).orElseGet(() -> {
                Cliente fallback = new Cliente();
                fallback.setNombres("Público");
                fallback.setApellidos("General");
                return clienteRepository.save(fallback);
            });
        }

        // 3. Preparar cabecera del Ticket
        Ticket ticket = new Ticket();
        ticket.setFechaEmision(LocalDateTime.now(ZONE_PERU));
        ticket.setMetodoPago(request.getMetodoPago());
        ticket.setEstado(pe.com.salon.salongestionapi.operaciones.entity.EstadoTicket.PAGADO);
        ticket.setCliente(cliente);
        ticket.setNombreClienteNoRegistrado(request.getNombreClienteNoRegistrado());
        ticket.setSesionCaja(sesionActiva);

        BigDecimal totalVenta = BigDecimal.ZERO;

        // 4. Procesar Detalles
        for (TicketDetalleRequest detReq : request.getDetalles()) {
            TicketDetalle detalle = new TicketDetalle();
            detalle.setCantidad(detReq.getCantidad());
            BigDecimal precioUnitario = BigDecimal.ZERO;

            // Es un servicio
            if (detReq.getServicioId() != null) {
                Servicio servicio = servicioRepository.findById(detReq.getServicioId())
                        .orElseThrow(() -> new ResourceNotFoundException("Servicio no encontrado con id: " + detReq.getServicioId()));

                // GAP 2: Si es un servicio, el empleado es obligatorio
                if (detReq.getEmpleadoId() == null) {
                    throw new RuntimeException("El empleado es obligatorio cuando el detalle es un servicio (servicioId: " + detReq.getServicioId() + ")");
                }

                detalle.setServicio(servicio);
                precioUnitario = (detReq.getPrecioUnitario() != null && detReq.getPrecioUnitario().compareTo(BigDecimal.ZERO) >= 0)
                        ? detReq.getPrecioUnitario()
                        : servicio.getPrecioBase();

            // Es un producto
            } else if (detReq.getProductoId() != null) {
                Producto producto = productoRepository.findById(detReq.getProductoId())
                        .orElseThrow(() -> new ResourceNotFoundException("Producto no encontrado con id: " + detReq.getProductoId()));

                // Validar Stock
                if (producto.getStockActual() < detReq.getCantidad()) {
                    throw new RuntimeException("Stock insuficiente para el producto: " + producto.getNombre());
                }
                // Descontar Stock
                producto.setStockActual(producto.getStockActual() - detReq.getCantidad());
                productoRepository.save(producto);

                detalle.setProducto(producto);
                precioUnitario = producto.getPrecioVenta();
            } else {
                throw new RuntimeException("Cada detalle debe tener un servicioId o un productoId");
            }

            // Relación con el empleado (Quien ejecutó el servicio / atendió la venta)
            if (detReq.getEmpleadoId() != null) {
                Empleado empleado = empleadoRepository.findById(detReq.getEmpleadoId())
                        .orElseThrow(() -> new ResourceNotFoundException("Empleado no encontrado con id: " + detReq.getEmpleadoId()));
                empleadoService.validarEmpleadoHabilitadoParaTicket(empleado);
                detalle.setEmpleado(empleado);
            }

            // Cálculos matemáticos
            detalle.setPrecioUnitario(precioUnitario);
            BigDecimal subtotal = precioUnitario.multiply(BigDecimal.valueOf(detReq.getCantidad()));
            detalle.setSubtotal(subtotal);
            totalVenta = totalVenta.add(subtotal);

            ticket.addDetalle(detalle);
        }

        // 5. Guardar Ticket
        ticket.setTotal(totalVenta);
        Ticket guardado = ticketRepository.save(ticket);

        // Liberar disponibilidad de los especialistas que estaban en esta orden (solo si no tienen otra orden activa en atención)
        liberarEspecialistasSiNoTienenOtrasOrdenesActivas(guardado);

        // Congelar la comision de cada linea al momento del cobro
        comisionTicketService.congelarComision(guardado.getDetalles(), guardado.getFechaEmision());

        // 6. GAP 6: Actualizar puntos de fidelización y fecha de última visita (Sólo si hay cliente)
        if (cliente != null && !cliente.getId().equals(1L)) {
            int puntosGanados = totalVenta.intValue() * PUNTOS_POR_SOL;
            cliente.setPuntosFidelizacion(cliente.getPuntosFidelizacion() + puntosGanados);
            cliente.setFechaUltimaVisita(LocalDate.now());
            clienteRepository.save(cliente);

            // Procesar Cartillas de Fidelización (Sellos para los servicios seleccionados o todos)
            procesarSellosFidelizacion(cliente, guardado.getDetalles(), guardado.getId(), request.getServiciosSellosIds(), request.getServicioSelloId());

            // Procesar canje de premios en bloque (al confirmar el ticket)
            if (request.getPremiosFidelizacionIds() != null && !request.getPremiosFidelizacionIds().isEmpty()) {
                for (Long cartillaId : request.getPremiosFidelizacionIds()) {
                    fidelizacionService.canjearPremio(cliente.getId(), cartillaId);
                }
            }
        }

        return mapToResponse(guardado);
    }

    public List<TicketResponse> obtenerTicketsCajaActual() {
        SesionCaja sesionActiva = sesionCajaRepository.findByEstadoTrue()
                .orElseThrow(() -> new ResourceNotFoundException("No hay ninguna caja abierta actualmente"));
        
        List<Ticket> tickets = ticketRepository.findBySesionCajaId(sesionActiva.getId());
        return tickets.stream().map(this::mapToResponse).collect(Collectors.toList());
    }

    public List<TicketResponse> obtenerTodosTickets() {
        return ticketRepository.findAllByOrderByFechaEmisionDesc().stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    @Transactional
    public pe.com.salon.salongestionapi.operaciones.dto.FacturacionPageResponse obtenerFacturacionPaginada(
            LocalDate fechaInicio,
            LocalDate fechaFin,
            String search,
            String estado,
            String metodoPago,
            int page,
            int size) {

        org.springframework.data.jpa.domain.Specification<Ticket> spec = (root, query, cb) -> {
            java.util.List<jakarta.persistence.criteria.Predicate> predicates = new java.util.ArrayList<>();

            // Excluir SIEMPRE órdenes en espera / pendientes de cobro (solo comprobantes facturados o anulados)
            predicates.add(cb.or(
                    cb.isNull(root.get("estado")),
                    cb.notEqual(root.get("estado"), pe.com.salon.salongestionapi.operaciones.entity.EstadoTicket.PENDIENTE_PAGO)
            ));
            predicates.add(cb.or(
                    cb.isNull(root.get("metodoPago")),
                    cb.notEqual(root.get("metodoPago"), pe.com.salon.salongestionapi.operaciones.entity.MetodoPago.POR_DEFINIR)
            ));

            if (fechaInicio != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("fechaEmision"), fechaInicio.atStartOfDay()));
            }
            if (fechaFin != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("fechaEmision"), fechaFin.atTime(23, 59, 59)));
            }

            if (estado != null && !estado.isBlank() && !"TODOS".equalsIgnoreCase(estado)) {
                if ("EMITIDO".equalsIgnoreCase(estado) || "PAGADO".equalsIgnoreCase(estado)) {
                    predicates.add(cb.isTrue(root.get("activo")));
                } else if ("ANULADO".equalsIgnoreCase(estado)) {
                    predicates.add(cb.isFalse(root.get("activo")));
                }
            }

            if (metodoPago != null && !metodoPago.isBlank() && !"TODOS".equalsIgnoreCase(metodoPago)) {
                try {
                    pe.com.salon.salongestionapi.operaciones.entity.MetodoPago mp =
                            pe.com.salon.salongestionapi.operaciones.entity.MetodoPago.valueOf(metodoPago.trim().toUpperCase());
                    predicates.add(cb.equal(root.get("metodoPago"), mp));
                } catch (IllegalArgumentException ignored) {
                }
            }

            if (search != null && !search.isBlank()) {
                String q = search.trim().toLowerCase();
                String qNum = q.replaceAll("(?i)ticket|orden|#|,", "").trim();
                String pattern = "%" + q + "%";

                java.util.List<jakarta.persistence.criteria.Predicate> orPreds = new java.util.ArrayList<>();
                try {
                    if (!qNum.isEmpty()) {
                        Long idSearch = Long.parseLong(qNum);
                        orPreds.add(cb.equal(root.get("id"), idSearch));
                    }
                } catch (NumberFormatException ignored) {
                }

                orPreds.add(cb.like(cb.lower(cb.coalesce(root.get("nombreClienteNoRegistrado"), "")), pattern));

                jakarta.persistence.criteria.Join<Object, Object> clienteJoin =
                        root.join("cliente", jakarta.persistence.criteria.JoinType.LEFT);
                orPreds.add(cb.like(cb.lower(cb.concat(
                        cb.concat(cb.coalesce(clienteJoin.get("nombres"), ""), " "),
                        cb.coalesce(clienteJoin.get("apellidos"), ""))), pattern));

                // Subquery por nombre/apellido del especialista que atendió algún detalle del ticket
                jakarta.persistence.criteria.Subquery<Long> subEmp = query.subquery(Long.class);
                jakarta.persistence.criteria.Root<TicketDetalle> detRoot = subEmp.from(TicketDetalle.class);
                jakarta.persistence.criteria.Join<Object, Object> empJoin =
                        detRoot.join("empleado", jakarta.persistence.criteria.JoinType.INNER);
                subEmp.select(cb.literal(1L)).where(
                        cb.equal(detRoot.get("ticket"), root),
                        cb.like(cb.lower(cb.concat(
                                cb.concat(cb.coalesce(empJoin.get("nombres"), ""), " "),
                                cb.coalesce(empJoin.get("apellidos"), ""))), pattern)
                );
                orPreds.add(cb.exists(subEmp));

                predicates.add(cb.or(orPreds.toArray(new jakarta.persistence.criteria.Predicate[0])));
            }

            return cb.and(predicates.toArray(new jakarta.persistence.criteria.Predicate[0]));
        };

        int safePage = Math.max(0, page);
        int safeSize = (size > 0 && size <= 100) ? size : 10;
        org.springframework.data.domain.Pageable pageable = org.springframework.data.domain.PageRequest.of(
                safePage,
                safeSize,
                org.springframework.data.domain.Sort.by(
                        org.springframework.data.domain.Sort.Order.desc("fechaEmision"),
                        org.springframework.data.domain.Sort.Order.desc("id")
                )
        );

        org.springframework.data.domain.Page<Ticket> pageResult = ticketRepository.findAll(spec, pageable);
        List<TicketResponse> content = pageResult.getContent().stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());

        // Calcular KPIs agregados en 1 sola consulta SQL con los mismos filtros
        jakarta.persistence.criteria.CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        jakarta.persistence.criteria.CriteriaQuery<Object[]> kpiQuery = cb.createQuery(Object[].class);
        jakarta.persistence.criteria.Root<Ticket> kpiRoot = kpiQuery.from(Ticket.class);
        jakarta.persistence.criteria.Predicate wherePred = spec.toPredicate(kpiRoot, kpiQuery, cb);

        jakarta.persistence.criteria.Expression<BigDecimal> sumEmitido = cb.sum(
                cb.<BigDecimal>selectCase()
                        .when(cb.isTrue(kpiRoot.get("activo")), kpiRoot.get("total"))
                        .otherwise(BigDecimal.ZERO)
        );
        jakarta.persistence.criteria.Expression<BigDecimal> sumAnulado = cb.sum(
                cb.<BigDecimal>selectCase()
                        .when(cb.isFalse(kpiRoot.get("activo")), kpiRoot.get("total"))
                        .otherwise(BigDecimal.ZERO)
        );
        jakarta.persistence.criteria.Expression<Long> countEmitido = cb.sum(
                cb.<Long>selectCase()
                        .when(cb.isTrue(kpiRoot.get("activo")), 1L)
                        .otherwise(0L)
        );
        jakarta.persistence.criteria.Expression<Long> countAnulado = cb.sum(
                cb.<Long>selectCase()
                        .when(cb.isFalse(kpiRoot.get("activo")), 1L)
                        .otherwise(0L)
        );

        kpiQuery.multiselect(sumEmitido, sumAnulado, countEmitido, countAnulado);
        if (wherePred != null) {
            kpiQuery.where(wherePred);
        }
        Object[] kpiRow = entityManager.createQuery(kpiQuery).getSingleResult();

        BigDecimal totalFacturado = (kpiRow != null && kpiRow[0] != null) ? (BigDecimal) kpiRow[0] : BigDecimal.ZERO;
        BigDecimal totalAnulado = (kpiRow != null && kpiRow[1] != null) ? (BigDecimal) kpiRow[1] : BigDecimal.ZERO;
        long cantidadEmitidos = (kpiRow != null && kpiRow[2] != null) ? ((Number) kpiRow[2]).longValue() : 0L;
        long cantidadAnulados = (kpiRow != null && kpiRow[3] != null) ? ((Number) kpiRow[3]).longValue() : 0L;

        return pe.com.salon.salongestionapi.operaciones.dto.FacturacionPageResponse.builder()
                .content(content)
                .pageNumber(pageResult.getNumber())
                .pageSize(pageResult.getSize())
                .totalElements(pageResult.getTotalElements())
                .totalPages(Math.max(1, pageResult.getTotalPages()))
                .isLast(pageResult.isLast())
                .totalFacturado(totalFacturado)
                .totalAnulado(totalAnulado)
                .cantidadEmitidos(cantidadEmitidos)
                .cantidadAnulados(cantidadAnulados)
                .build();
    }

    public List<TicketResponse> obtenerTicketsPendientes() {
        return ticketRepository.findByEstadoAndActivoTrueOrderByFechaEmisionDesc(pe.com.salon.salongestionapi.operaciones.entity.EstadoTicket.PENDIENTE_PAGO).stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    @Transactional
    public TicketResponse pagarTicket(Long id, TicketRequest request) {
        Ticket ticket = ticketRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Ticket no encontrado con id: " + id));

        if (ticket.getEstado() != pe.com.salon.salongestionapi.operaciones.entity.EstadoTicket.PENDIENTE_PAGO) {
            throw new RuntimeException("El ticket ya está pagado o anulado.");
        }

        SesionCaja sesionActiva = sesionCajaRepository.findByEstadoTrue()
                .orElseThrow(() -> new RuntimeException("No se puede pagar ticket porque no hay una caja abierta"));

        LocalDateTime ahoraPago = LocalDateTime.now(ZONE_PERU);
        if (ticket.getFechaInicioAtencion() == null) {
            ticket.setFechaInicioAtencion(ticket.getFechaEmision());
        }
        if (ticket.getFechaFinAtencion() == null) {
            ticket.setFechaFinAtencion(ahoraPago);
        }
        ticket.setMetodoPago(request.getMetodoPago());
        ticket.setSesionCaja(sesionActiva);
        ticket.setEstado(pe.com.salon.salongestionapi.operaciones.entity.EstadoTicket.PAGADO);
        ticket.setFechaEmision(ahoraPago);
        
        // Asignar empleados desde el request a los detalles existentes
        for (int i = 0; i < ticket.getDetalles().size(); i++) {
            TicketDetalle detalle = ticket.getDetalles().get(i);
            pe.com.salon.salongestionapi.operaciones.dto.TicketDetalleRequest matchedReq = null;
            if (detalle.getId() != null && request.getDetalles() != null) {
                matchedReq = request.getDetalles().stream()
                        .filter(r -> detalle.getId().equals(r.getId()))
                        .findFirst()
                        .orElse(null);
            }
            if (matchedReq == null && request.getDetalles() != null && detalle.getServicio() != null) {
                matchedReq = request.getDetalles().stream()
                        .filter(r -> r.getServicioId() != null && detalle.getServicio().getId().equals(r.getServicioId()))
                        .findFirst()
                        .orElse(null);
            }
            if (matchedReq == null && request.getDetalles() != null && i < request.getDetalles().size()) {
                matchedReq = request.getDetalles().get(i);
            }

            if (matchedReq != null && matchedReq.getEmpleadoId() != null) {
                Long empId = matchedReq.getEmpleadoId();
                Empleado empleado = empleadoRepository.findById(empId)
                        .orElseThrow(() -> new ResourceNotFoundException("Empleado no encontrado con id: " + empId));
                empleadoService.validarEmpleadoHabilitadoParaTicket(empleado);
                detalle.setEmpleado(empleado);
                ticketDetalleRepository.save(detalle);
            }
        }

        Ticket guardado = ticketRepository.save(ticket);

        // Liberar disponibilidad de los especialistas que estaban en esta orden (solo si no tienen otra orden activa en atención)
        liberarEspecialistasSiNoTienenOtrasOrdenesActivas(guardado);

        // Congelar la comision de cada linea al momento del cobro
        comisionTicketService.congelarComision(guardado.getDetalles(), guardado.getFechaEmision());
        
        // Lógica de fidelización al confirmar el pago
        Cliente cliente = guardado.getCliente();
        if (cliente != null && !cliente.getId().equals(1L)) {
            int puntosGanados = guardado.getTotal().intValue() * PUNTOS_POR_SOL;
            cliente.setPuntosFidelizacion(cliente.getPuntosFidelizacion() + puntosGanados);
            cliente.setFechaUltimaVisita(LocalDate.now());
            clienteRepository.save(cliente);

            // Procesar Cartillas de Fidelización (Sellos para los servicios seleccionados o todos)
            procesarSellosFidelizacion(cliente, guardado.getDetalles(), guardado.getId(), request.getServiciosSellosIds(), request.getServicioSelloId());

            if (request.getPremiosFidelizacionIds() != null && !request.getPremiosFidelizacionIds().isEmpty()) {
                for (Long cartillaId : request.getPremiosFidelizacionIds()) {
                    fidelizacionService.canjearPremio(cliente.getId(), cartillaId);
                }
            }
        }
        
        return mapToResponse(guardado);
    }

    @Transactional
    public TicketResponse anularTicket(Long ticketId) {
        Ticket ticket = ticketRepository.findById(ticketId)
                .orElseThrow(() -> new ResourceNotFoundException("Ticket no encontrado con id: " + ticketId));

        if (!Boolean.TRUE.equals(ticket.getActivo())) {
            throw new RuntimeException("El ticket ya se encuentra anulado");
        }

        ticket.setActivo(false);
        ticket.setFechaFinAtencion(LocalDateTime.now(ZONE_PERU));

        // Si hay productos, devolver el stock
        for (TicketDetalle detalle : ticket.getDetalles()) {
            if (detalle.getProducto() != null) {
                Producto p = detalle.getProducto();
                p.setStockActual(p.getStockActual() + detalle.getCantidad());
                productoRepository.save(p);
            }
        }

        // Restar puntos de fidelización si aplica
        if (ticket.getCliente() != null) {
            int puntosPerdidos = ticket.getTotal().intValue() * PUNTOS_POR_SOL;
            int puntosNuevos = ticket.getCliente().getPuntosFidelizacion() - puntosPerdidos;
            ticket.getCliente().setPuntosFidelizacion(Math.max(0, puntosNuevos));
            clienteRepository.save(ticket.getCliente());
        }

        Ticket anulado = ticketRepository.save(ticket);
        liberarEspecialistasSiNoTienenOtrasOrdenesActivas(anulado);
        return mapToResponse(anulado);
    }

    @Transactional
    public void eliminarTicketPendiente(Long ticketId) {
        Ticket ticket = ticketRepository.findById(ticketId)
                .orElseThrow(() -> new ResourceNotFoundException("Orden no encontrada con id: " + ticketId));

        if (ticket.getEstado() != pe.com.salon.salongestionapi.operaciones.entity.EstadoTicket.PENDIENTE_PAGO) {
            throw new RuntimeException("Solo se pueden eliminar órdenes en estado pendiente de pago.");
        }

        List<Empleado> empleadosEnOrden = ticket.getDetalles().stream()
                .map(TicketDetalle::getEmpleado)
                .filter(java.util.Objects::nonNull)
                .distinct()
                .collect(Collectors.toList());

        ticketRepository.delete(ticket);
        ticketRepository.flush();

        for (Empleado emp : empleadosEnOrden) {
            actualizarDisponibilidadSegunOrdenesPendientes(emp, ticketId);
        }
    }

    private void liberarEspecialistasSiNoTienenOtrasOrdenesActivas(Ticket ticketFinalizado) {
        if (ticketFinalizado == null || ticketFinalizado.getDetalles() == null) return;
        ticketFinalizado.getDetalles().stream()
                .map(TicketDetalle::getEmpleado)
                .filter(java.util.Objects::nonNull)
                .distinct()
                .forEach(emp -> actualizarDisponibilidadSegunOrdenesPendientes(emp, ticketFinalizado.getId()));
    }

    private void actualizarDisponibilidadSegunOrdenesPendientes(Empleado emp, Long ticketIdIgnorar) {
        if (emp == null || emp.getId() == null) return;
        boolean tieneOtraOrdenEnAtencion = ticketRepository
                .findByEstadoAndActivoTrueOrderByFechaEmisionDesc(pe.com.salon.salongestionapi.operaciones.entity.EstadoTicket.PENDIENTE_PAGO)
                .stream()
                .filter(t -> !t.getId().equals(ticketIdIgnorar) && t.getFechaFinAtencion() == null)
                .flatMap(t -> t.getDetalles().stream())
                .anyMatch(d -> d.getEmpleado() != null && emp.getId().equals(d.getEmpleado().getId()));

        if (!tieneOtraOrdenEnAtencion && emp.getDisponibilidad() == pe.com.salon.salongestionapi.rrhh.entity.EstadoDisponibilidad.EN_ATENCION) {
            emp.setDisponibilidad(pe.com.salon.salongestionapi.rrhh.entity.EstadoDisponibilidad.DISPONIBLE);
            empleadoRepository.save(emp);
            empleadoService.evaluarDisponibilidadEfectiva(emp);
        }
    }

    @Transactional
    public TicketResponse actualizarPreciosTicket(Long ticketId, pe.com.salon.salongestionapi.operaciones.dto.ActualizarPreciosTicketRequest request) {
        Ticket ticket = ticketRepository.findById(ticketId)
                .orElseThrow(() -> new ResourceNotFoundException("Orden no encontrada con id: " + ticketId));

        if (ticket.getEstado() != pe.com.salon.salongestionapi.operaciones.entity.EstadoTicket.PENDIENTE_PAGO) {
            throw new RuntimeException("Solo se pueden corregir precios de órdenes en estado pendiente de pago.");
        }

        if (Boolean.FALSE.equals(ticket.getActivo())) {
            throw new RuntimeException("La orden se encuentra anulada o inactiva.");
        }

        if (request.getDetalles() != null) {
            for (pe.com.salon.salongestionapi.operaciones.dto.ActualizarPreciosTicketRequest.DetallePrecioItem itemReq : request.getDetalles()) {
                if (itemReq.getId() != null) {
                    ticket.getDetalles().stream()
                            .filter(d -> itemReq.getId().equals(d.getId()))
                            .findFirst()
                            .ifPresent(detalle -> {
                                if (itemReq.getPrecioUnitario() != null) {
                                    detalle.setPrecioUnitario(itemReq.getPrecioUnitario());
                                }
                                if (itemReq.getCantidad() != null && itemReq.getCantidad() > 0) {
                                    detalle.setCantidad(itemReq.getCantidad());
                                }
                                BigDecimal subtotal = detalle.getPrecioUnitario().multiply(BigDecimal.valueOf(detalle.getCantidad()));
                                detalle.setSubtotal(subtotal);
                            });
                }
            }
        }

        BigDecimal totalRecalculado = ticket.getDetalles().stream()
                .map(pe.com.salon.salongestionapi.operaciones.entity.TicketDetalle::getSubtotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        ticket.setTotal(totalRecalculado);
        Ticket guardado = ticketRepository.save(ticket);
        return mapToResponse(guardado);
    }

    @Transactional
    public TicketResponse finalizarAtencionOrden(Long ticketId) {
        Ticket ticket = ticketRepository.findById(ticketId)
                .orElseThrow(() -> new ResourceNotFoundException("Orden no encontrada con id: " + ticketId));
        if (ticket.getFechaInicioAtencion() == null) {
            ticket.setFechaInicioAtencion(ticket.getFechaEmision());
        }
        ticket.setFechaFinAtencion(LocalDateTime.now(ZONE_PERU));
        Ticket guardado = ticketRepository.save(ticket);

        liberarEspecialistasSiNoTienenOtrasOrdenesActivas(guardado);
        return mapToResponse(guardado);
    }

    public TicketResponse mapToResponse(Ticket ticket) {
        TicketResponse res = new TicketResponse();
        res.setId(ticket.getId());
        res.setFechaEmision(ticket.getFechaEmision());
        res.setFechaInicioAtencion(ticket.getFechaInicioAtencion() != null ? ticket.getFechaInicioAtencion() : ticket.getFechaEmision());
        res.setFechaFinAtencion(ticket.getFechaFinAtencion());
        res.setEstado(ticket.getEstado());
        res.setMetodoPago(ticket.getMetodoPago());
        res.setTotal(ticket.getTotal());
        
        if (ticket.getCliente() != null) {
            res.setClienteId(ticket.getCliente().getId());
            res.setClienteNombreCompleto(ticket.getCliente().getNombres() + " " + ticket.getCliente().getApellidos());
            res.setClienteDni(ticket.getCliente().getDni());
            res.setClienteTelefono(ticket.getCliente().getTelefono());
        } else {
            res.setClienteNombreCompleto(ticket.getNombreClienteNoRegistrado() != null && !ticket.getNombreClienteNoRegistrado().isBlank() ? ticket.getNombreClienteNoRegistrado() : "Público General");
        }
        if (ticket.getSesionCaja() != null) {
            res.setSesionCajaId(ticket.getSesionCaja().getId());
        }
        res.setActivo(ticket.getActivo());

        final int[] sumaDuracion = {0};

        List<TicketDetalleResponse> detallesRes = ticket.getDetalles().stream().map(d -> {
            TicketDetalleResponse dRes = new TicketDetalleResponse();
            dRes.setId(d.getId());
            dRes.setCantidad(d.getCantidad());
            dRes.setPrecioUnitario(d.getPrecioUnitario());
            dRes.setSubtotal(d.getSubtotal());

            if (d.getServicio() != null) {
                dRes.setServicioId(d.getServicio().getId());
                dRes.setServicioNombre(d.getServicio().getNombre());
                int durUnit = (d.getServicio().getDuracionMinutos() != null && d.getServicio().getDuracionMinutos() > 0)
                        ? d.getServicio().getDuracionMinutos() : 30;
                int cant = (d.getCantidad() != null && d.getCantidad() > 0) ? d.getCantidad() : 1;
                dRes.setDuracionMinutos(durUnit);
                dRes.setDuracionSubtotalMinutos(durUnit * cant);
                sumaDuracion[0] += (durUnit * cant);
                if (d.getServicio().getCategoria() != null) {
                    dRes.setCategoriaNombre(d.getServicio().getCategoria().getNombre());
                }
            }
            if (d.getProducto() != null) {
                dRes.setProductoId(d.getProducto().getId());
                dRes.setProductoNombre(d.getProducto().getNombre());
                if (d.getProducto().getCategoria() != null) {
                    dRes.setCategoriaNombre(d.getProducto().getCategoria().getNombre());
                }
            }
            if (d.getEmpleado() != null) {
                dRes.setEmpleadoId(d.getEmpleado().getId());
                dRes.setEmpleadoNombreCompleto(d.getEmpleado().getNombres() + " " + d.getEmpleado().getApellidos());
                if (d.getEmpleado().getEspecialidades() != null) {
                    dRes.setEmpleadoEspecialidades(d.getEmpleado().getEspecialidades().stream()
                            .map(pe.com.salon.salongestionapi.rrhh.entity.Especialidad::getNombre)
                            .collect(Collectors.toList()));
                }
            }
            return dRes;
        }).collect(Collectors.toList());

        res.setDuracionTotalMinutos(sumaDuracion[0]);
        res.setDetalles(detallesRes);
        return res;
    }

    private void procesarSellosFidelizacion(Cliente cliente, List<TicketDetalle> detalles, Long ticketId, List<Long> serviciosSellosIds, Long servicioPrioridadId) {
        if (cliente == null || cliente.getId().equals(1L)) return;

        // Si el frontend envía la lista explícita de servicios seleccionados (puede ser todos o dinámico uno a uno)
        if (serviciosSellosIds != null) {
            Set<Long> serviciosUnicos = new HashSet<>(serviciosSellosIds);
            for (Long sId : serviciosUnicos) {
                fidelizacionService.procesarPagoServicio(cliente.getId(), sId, ticketId);
            }
            return;
        }

        // Modo legacy: Si solo vino servicioSelloId o fallback al más caro (1 solo sello)
        List<TicketDetalle> detallesFiltrados = detalles.stream()
            .filter(d -> d.getServicio() != null)
            .collect(Collectors.toList());

        if (servicioPrioridadId != null) {
            detallesFiltrados.sort((d1, d2) -> {
                if (d1.getServicio().getId().equals(servicioPrioridadId)) return -1;
                if (d2.getServicio().getId().equals(servicioPrioridadId)) return 1;
                return d2.getPrecioUnitario().compareTo(d1.getPrecioUnitario());
            });
        } else {
            detallesFiltrados.sort((d1, d2) -> d2.getPrecioUnitario().compareTo(d1.getPrecioUnitario()));
        }

        for (TicketDetalle d : detallesFiltrados) {
            boolean selloAgregado = fidelizacionService.procesarPagoServicio(cliente.getId(), d.getServicio().getId(), ticketId);
            if (selloAgregado) {
                break;
            }
        }
    }
}

