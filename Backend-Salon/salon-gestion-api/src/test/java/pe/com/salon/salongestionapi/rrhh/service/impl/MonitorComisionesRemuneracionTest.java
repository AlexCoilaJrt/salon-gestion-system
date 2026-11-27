package pe.com.salon.salongestionapi.rrhh.service.impl;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import pe.com.salon.salongestionapi.catalogo.entity.Categoria;
import pe.com.salon.salongestionapi.catalogo.entity.Producto;
import pe.com.salon.salongestionapi.catalogo.entity.Servicio;
import pe.com.salon.salongestionapi.finanzas.repository.DiaEspecialRepository;
import pe.com.salon.salongestionapi.finanzas.repository.ReglaComisionRepository;
import pe.com.salon.salongestionapi.finanzas.repository.TramoComisionRepository;
import pe.com.salon.salongestionapi.finanzas.service.MotorComisionService;
import pe.com.salon.salongestionapi.operaciones.entity.Ticket;
import pe.com.salon.salongestionapi.operaciones.entity.TicketDetalle;
import pe.com.salon.salongestionapi.operaciones.repository.TicketDetalleRepository;
import pe.com.salon.salongestionapi.rrhh.dto.LiquidacionResponse;
import pe.com.salon.salongestionapi.rrhh.dto.MonitorComisionPageResponse;
import pe.com.salon.salongestionapi.rrhh.dto.MonitorComisionResponse;
import pe.com.salon.salongestionapi.rrhh.entity.Empleado;
import pe.com.salon.salongestionapi.rrhh.entity.Especialidad;
import pe.com.salon.salongestionapi.rrhh.repository.AdelantoRepository;
import pe.com.salon.salongestionapi.rrhh.repository.AsistenciaRepository;
import pe.com.salon.salongestionapi.rrhh.repository.ComisionRepository;
import pe.com.salon.salongestionapi.rrhh.repository.EmpleadoRepository;
import pe.com.salon.salongestionapi.rrhh.repository.EspecialidadRepository;
import pe.com.salon.salongestionapi.rrhh.repository.IncentivoComisionRepository;
import pe.com.salon.salongestionapi.shared.repository.ConfiguracionSistemaRepository;
import pe.com.salon.salongestionapi.shared.service.ConfiguracionService;

import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

public class MonitorComisionesRemuneracionTest {

    private MotorComisionService motorComisionService;
    private IncentivoServiceImpl incentivoService;

    private Empleado empSoloComision;
    private Empleado empHibrido;
    private Empleado empSoloFijo;
    private Servicio servicioCorte;
    private Producto productoShampoo;

    private final Map<Long, BigDecimal> ventasPorEmpleado = new HashMap<>();
    private final Map<Long, List<TicketDetalle>> detallesPorEmpleado = new HashMap<>();

    @SuppressWarnings("unchecked")
    private static <T> T stubRepo(Class<T> iface, java.util.function.BiFunction<String, Object[], Object> handler) {
        return (T) Proxy.newProxyInstance(
                iface.getClassLoader(),
                new Class<?>[]{iface},
                (proxy, method, args) -> {
                    if ("toString".equals(method.getName())) return iface.getSimpleName() + "Stub";
                    if ("hashCode".equals(method.getName())) return System.identityHashCode(proxy);
                    if ("equals".equals(method.getName())) return proxy == (args != null && args.length > 0 ? args[0] : null);
                    return handler.apply(method.getName(), args != null ? args : new Object[0]);
                }
        );
    }

    private static void verifyEq(Object expected, Object actual, String msg) {
        if (expected instanceof BigDecimal expBd && actual instanceof BigDecimal actBd) {
            if (expBd.compareTo(actBd) != 0) {
                throw new AssertionError(msg + " -> Esperado: " + expBd + ", Actual: " + actBd);
            }
            return;
        }
        if (expected == null ? actual != null : !expected.equals(actual)) {
            throw new AssertionError(msg + " -> Esperado: " + expected + ", Actual: " + actual);
        }
    }

    @BeforeEach
    public void setUp() {
        ventasPorEmpleado.clear();
        detallesPorEmpleado.clear();

        Especialidad espEstilista = new Especialidad();
        espEstilista.setId(1L);
        espEstilista.setNombre("Estilista");
        espEstilista.setPorcentajeComision(new BigDecimal("30.00"));
        espEstilista.setEstado(true);

        Categoria catCabello = new Categoria();
        catCabello.setId(1L);
        catCabello.setNombre("Cabello");

        servicioCorte = new Servicio();
        servicioCorte.setId(10L);
        servicioCorte.setNombre("Corte Dama");
        servicioCorte.setPrecioBase(new BigDecimal("100.00"));
        servicioCorte.setComisionPorcentaje(new BigDecimal("30.00"));
        servicioCorte.setCategoria(catCabello);
        servicioCorte.setEspecialidadRequerida(espEstilista);

        productoShampoo = new Producto();
        productoShampoo.setId(20L);
        productoShampoo.setNombre("Shampoo Keratina");
        productoShampoo.setPrecioVenta(new BigDecimal("50.00"));

        // 1. Especialista SOLO_COMISION (30%)
        empSoloComision = new Empleado();
        empSoloComision.setId(1L);
        empSoloComision.setNombres("Yadira");
        empSoloComision.setApellidos("Quenaya");
        empSoloComision.setTipoRemuneracion("SOLO_COMISION");
        empSoloComision.setSueldoFijo(BigDecimal.ZERO);
        empSoloComision.setFechaIngreso(LocalDate.of(2026, 1, 1));
        empSoloComision.setEstado(true);
        empSoloComision.setEspecialidades(Set.of(espEstilista));

        // 2. Especialista HIBRIDO (Sueldo Fijo S/ 1,200.00 + Comisión 30%)
        empHibrido = new Empleado();
        empHibrido.setId(2L);
        empHibrido.setNombres("Carlos");
        empHibrido.setApellidos("Hibrido");
        empHibrido.setTipoRemuneracion("HIBRIDO");
        empHibrido.setSueldoFijo(new BigDecimal("1200.00"));
        empHibrido.setFechaIngreso(LocalDate.of(2026, 1, 1));
        empHibrido.setEstado(true);
        empHibrido.setEspecialidades(Set.of(espEstilista));

        // 3. Especialista SOLO_FIJO (Sueldo Fijo S/ 1,200.00, 0% comisión)
        empSoloFijo = new Empleado();
        empSoloFijo.setId(3L);
        empSoloFijo.setNombres("Rocio");
        empSoloFijo.setApellidos("Veramendi");
        empSoloFijo.setTipoRemuneracion("SOLO_FIJO");
        empSoloFijo.setSueldoFijo(new BigDecimal("1200.00"));
        empSoloFijo.setFechaIngreso(LocalDate.of(2026, 1, 1));
        empSoloFijo.setEstado(true);
        empSoloFijo.setEspecialidades(Set.of(espEstilista));

        Map<Long, Empleado> empMap = Map.of(
                1L, empSoloComision,
                2L, empHibrido,
                3L, empSoloFijo
        );

        EmpleadoRepository empleadoRepository = stubRepo(EmpleadoRepository.class, (m, args) -> {
            if ("findAll".equals(m)) return List.of(empSoloComision, empHibrido, empSoloFijo);
            if ("findById".equals(m)) return Optional.ofNullable(empMap.get((Long) args[0]));
            return null;
        });

        IncentivoComisionRepository incentivoRepository = stubRepo(IncentivoComisionRepository.class, (m, args) -> Collections.emptyList());
        AsistenciaRepository asistenciaRepository = stubRepo(AsistenciaRepository.class, (m, args) -> Optional.empty());
        ComisionRepository comisionRepository = stubRepo(ComisionRepository.class, (m, args) -> Collections.emptyList());
        AdelantoRepository adelantoRepository = stubRepo(AdelantoRepository.class, (m, args) -> BigDecimal.ZERO);
        ReglaComisionRepository reglaComisionRepository = stubRepo(ReglaComisionRepository.class, (m, args) -> Optional.empty());
        TramoComisionRepository tramoComisionRepository = stubRepo(TramoComisionRepository.class, (m, args) -> Optional.empty());
        DiaEspecialRepository diaEspecialRepository = stubRepo(DiaEspecialRepository.class, (m, args) -> Optional.empty());
        EspecialidadRepository especialidadRepository = stubRepo(EspecialidadRepository.class, (m, args) -> Optional.of(espEstilista));
        ConfiguracionSistemaRepository configRepo = stubRepo(ConfiguracionSistemaRepository.class, (m, args) -> Optional.empty());
        ConfiguracionService configuracionService = new ConfiguracionService(configRepo) {
            @Override
            public BigDecimal getBigDecimal(String clave) {
                return new BigDecimal("10.00");
            }
        };

        TicketDetalleRepository ticketDetalleRepository = stubRepo(TicketDetalleRepository.class, (m, args) -> {
            if ("sumVentasEmpleadoEnPeriodo".equals(m)) {
                return ventasPorEmpleado.getOrDefault((Long) args[0], BigDecimal.ZERO);
            }
            if ("findByEmpleadoAndFechaRango".equals(m)) {
                return detallesPorEmpleado.getOrDefault((Long) args[0], Collections.emptyList());
            }
            return Collections.emptyList();
        });

        motorComisionService = new MotorComisionService(
                reglaComisionRepository,
                tramoComisionRepository,
                diaEspecialRepository,
                ticketDetalleRepository,
                asistenciaRepository,
                configuracionService,
                especialidadRepository,
                empleadoRepository
        );

        incentivoService = new IncentivoServiceImpl(
                incentivoRepository,
                empleadoRepository,
                asistenciaRepository,
                comisionRepository,
                ticketDetalleRepository,
                motorComisionService,
                adelantoRepository
        );
    }

    private TicketDetalle crearDetalleServicio(Long ticketId, Empleado emp, Servicio serv, BigDecimal subtotal, LocalDate fecha) {
        Ticket t = new Ticket();
        t.setId(ticketId);
        t.setFechaEmision(fecha.atTime(14, 0));

        TicketDetalle td = new TicketDetalle();
        td.setTicket(t);
        td.setEmpleado(emp);
        td.setServicio(serv);
        td.setCantidad(1);
        td.setPrecioUnitario(subtotal);
        td.setSubtotal(subtotal);
        return td;
    }

    private TicketDetalle crearDetalleProducto(Long ticketId, Empleado emp, Producto prod, BigDecimal subtotal, LocalDate fecha) {
        Ticket t = new Ticket();
        t.setId(ticketId);
        t.setFechaEmision(fecha.atTime(15, 0));

        TicketDetalle td = new TicketDetalle();
        td.setTicket(t);
        td.setEmpleado(emp);
        td.setProducto(prod);
        td.setCantidad(1);
        td.setPrecioUnitario(subtotal);
        td.setSubtotal(subtotal);
        return td;
    }

    @Test
    @DisplayName("1. MotorComisionService: SOLO_FIJO no comisiona ni en servicios ni en productos; SOLO_COMISION e HIBRIDO sí comisionan")
    public void testMotorComisionPorModalidad() {
        LocalDate fecha = LocalDate.of(2026, 11, 19);

        BigDecimal comSoloComision = motorComisionService.calcularComision(
                servicioCorte, empSoloComision.getId(), 1L, new BigDecimal("100.00"), fecha);
        verifyEq(new BigDecimal("30.00"), comSoloComision, "Comisión SOLO_COMISION");

        BigDecimal comHibrido = motorComisionService.calcularComision(
                servicioCorte, empHibrido.getId(), 1L, new BigDecimal("100.00"), fecha);
        verifyEq(new BigDecimal("30.00"), comHibrido, "Comisión HIBRIDO");

        BigDecimal comSoloFijoServicio = motorComisionService.calcularComision(
                servicioCorte, empSoloFijo.getId(), 1L, new BigDecimal("100.00"), fecha);
        verifyEq(BigDecimal.ZERO, comSoloFijoServicio, "Comisión SOLO_FIJO en servicio debe ser 0");

        BigDecimal comSoloFijoProducto = motorComisionService.calcularComision(
                null, empSoloFijo.getId(), null, new BigDecimal("50.00"), fecha);
        verifyEq(BigDecimal.ZERO, comSoloFijoProducto, "Comisión SOLO_FIJO en producto debe ser 0");
    }

    @Test
    @DisplayName("2. Monitor de Comisiones: Total Comisiones Generadas NO mezcla sueldo fijo diario (S/ 40.00) y cuadra al céntimo")
    public void testMonitorNoMezclaSueldoFijoEnTotalComisiones() {
        LocalDate fecha = LocalDate.of(2026, 11, 19);

        ventasPorEmpleado.put(1L, new BigDecimal("200.00"));
        detallesPorEmpleado.put(1L, List.of(crearDetalleServicio(101L, empSoloComision, servicioCorte, new BigDecimal("200.00"), fecha)));

        ventasPorEmpleado.put(2L, new BigDecimal("100.00"));
        detallesPorEmpleado.put(2L, List.of(crearDetalleServicio(102L, empHibrido, servicioCorte, new BigDecimal("100.00"), fecha)));

        ventasPorEmpleado.put(3L, new BigDecimal("50.00"));
        detallesPorEmpleado.put(3L, List.of(crearDetalleProducto(103L, empSoloFijo, productoShampoo, new BigDecimal("50.00"), fecha)));

        MonitorComisionPageResponse pageAll = incentivoService.getMonitorComisionesPaginado(
                fecha, fecha, null, "TODOS", 0, 10);

        verifyEq(new BigDecimal("350.00"), pageAll.getTotalVentasPeriodo(), "Total Ventas Período");
        verifyEq(new BigDecimal("90.00"), pageAll.getTotalComisionesPeriodo(), "Total Comisiones Período (sin sueldo fijo)");
        verifyEq(3L, pageAll.getCountTodos(), "Contador Todos");
        verifyEq(1L, pageAll.getCountSoloComision(), "Contador Solo Comisión");
        verifyEq(1L, pageAll.getCountHibrido(), "Contador Híbrido");
        verifyEq(1L, pageAll.getCountSoloFijo(), "Contador Solo Fijo");

        MonitorComisionResponse monitorRocio = pageAll.getContent().stream()
                .filter(m -> m.getEmpleadoId().equals(3L))
                .findFirst().orElseThrow();
        verifyEq(new BigDecimal("50.00"), monitorRocio.getVentasHoy(), "Aporte en ventas de Rocio (SOLO_FIJO)");
        verifyEq(BigDecimal.ZERO, monitorRocio.getComisionesGanadasHoy(), "Comisión de Rocio (SOLO_FIJO) debe ser 0");
        verifyEq("Shampoo Keratina", monitorRocio.getDetallesServicios().get(0).getServicioNombre(), "Nombre real del producto en desglose");
        verifyEq("Producto", monitorRocio.getDetallesServicios().get(0).getCategoriaNombre(), "Categoría Producto");
    }

    @Test
    @DisplayName("3. Filtros por Modalidad (SOLO_COMISION, HIBRIDO, SOLO_FIJO) jalan exclusivamente a los especialistas de cada grupo")
    public void testFiltrosPorModalidadExclusivos() {
        LocalDate fecha = LocalDate.of(2026, 11, 20);

        ventasPorEmpleado.put(1L, new BigDecimal("200.00"));
        detallesPorEmpleado.put(1L, List.of(crearDetalleServicio(201L, empSoloComision, servicioCorte, new BigDecimal("200.00"), fecha)));

        ventasPorEmpleado.put(2L, new BigDecimal("100.00"));
        detallesPorEmpleado.put(2L, List.of(crearDetalleServicio(202L, empHibrido, servicioCorte, new BigDecimal("100.00"), fecha)));

        ventasPorEmpleado.put(3L, new BigDecimal("80.00"));
        detallesPorEmpleado.put(3L, List.of(crearDetalleServicio(203L, empSoloFijo, servicioCorte, new BigDecimal("80.00"), fecha)));

        MonitorComisionPageResponse resSoloCom = incentivoService.getMonitorComisionesPaginado(
                fecha, fecha, null, "SOLO_COMISION", 0, 10);
        verifyEq(1, resSoloCom.getContent().size(), "Cantidad en SOLO_COMISION");
        verifyEq("SOLO_COMISION", resSoloCom.getContent().get(0).getTipoRemuneracion(), "Tipo en SOLO_COMISION");
        verifyEq(new BigDecimal("200.00"), resSoloCom.getTotalVentasPeriodo(), "Ventas en SOLO_COMISION");
        verifyEq(new BigDecimal("60.00"), resSoloCom.getTotalComisionesPeriodo(), "Comisiones en SOLO_COMISION");

        MonitorComisionPageResponse resHibrido = incentivoService.getMonitorComisionesPaginado(
                fecha, fecha, null, "HIBRIDO", 0, 10);
        verifyEq(1, resHibrido.getContent().size(), "Cantidad en HIBRIDO");
        verifyEq("HIBRIDO", resHibrido.getContent().get(0).getTipoRemuneracion(), "Tipo en HIBRIDO");
        verifyEq(new BigDecimal("100.00"), resHibrido.getTotalVentasPeriodo(), "Ventas en HIBRIDO");
        verifyEq(new BigDecimal("30.00"), resHibrido.getTotalComisionesPeriodo(), "Comisiones en HIBRIDO");

        MonitorComisionPageResponse resSoloFijo = incentivoService.getMonitorComisionesPaginado(
                fecha, fecha, null, "SOLO_FIJO", 0, 10);
        verifyEq(1, resSoloFijo.getContent().size(), "Cantidad en SOLO_FIJO");
        verifyEq("SOLO_FIJO", resSoloFijo.getContent().get(0).getTipoRemuneracion(), "Tipo en SOLO_FIJO");
        verifyEq(new BigDecimal("80.00"), resSoloFijo.getTotalVentasPeriodo(), "Monto Aportado en SOLO_FIJO");
        verifyEq(BigDecimal.ZERO, resSoloFijo.getTotalComisionesPeriodo(), "Comisiones en SOLO_FIJO = 0");
    }

    @Test
    @DisplayName("4. Liquidaciones sigue calculando Sueldo Fijo Proporcional + Comisiones correctamente para los 3 modos")
    public void testLiquidacionesMantieneSueldoFijoYComisiones() {
        LocalDate inicioMes = LocalDate.of(2026, 11, 1);
        LocalDate finMes = LocalDate.of(2026, 11, 30);

        ventasPorEmpleado.put(1L, new BigDecimal("100.00"));
        detallesPorEmpleado.put(1L, List.of(crearDetalleServicio(301L, empSoloComision, servicioCorte, new BigDecimal("100.00"), inicioMes)));
        ventasPorEmpleado.put(2L, new BigDecimal("100.00"));
        detallesPorEmpleado.put(2L, List.of(crearDetalleServicio(302L, empHibrido, servicioCorte, new BigDecimal("100.00"), inicioMes)));
        ventasPorEmpleado.put(3L, new BigDecimal("100.00"));
        detallesPorEmpleado.put(3L, List.of(crearDetalleServicio(303L, empSoloFijo, servicioCorte, new BigDecimal("100.00"), inicioMes)));

        LiquidacionResponse liqComision = incentivoService.calcularLiquidacionEmpleado(1L, inicioMes, finMes);
        verifyEq(BigDecimal.ZERO, liqComision.getSueldoFijoProporcional(), "Liquidación SOLO_COMISION Fijo");
        verifyEq(new BigDecimal("30.00"), liqComision.getTotalComision(), "Liquidación SOLO_COMISION Comisión");
        verifyEq(new BigDecimal("30.00"), liqComision.getTotalPagar(), "Liquidación SOLO_COMISION Total");

        LiquidacionResponse liqHibrido = incentivoService.calcularLiquidacionEmpleado(2L, inicioMes, finMes);
        verifyEq(new BigDecimal("1200.00"), liqHibrido.getSueldoFijoProporcional(), "Liquidación HIBRIDO Fijo");
        verifyEq(new BigDecimal("30.00"), liqHibrido.getTotalComision(), "Liquidación HIBRIDO Comisión");
        verifyEq(new BigDecimal("1230.00"), liqHibrido.getTotalPagar(), "Liquidación HIBRIDO Total");

        LiquidacionResponse liqFijo = incentivoService.calcularLiquidacionEmpleado(3L, inicioMes, finMes);
        verifyEq(new BigDecimal("1200.00"), liqFijo.getSueldoFijoProporcional(), "Liquidación SOLO_FIJO Fijo");
        verifyEq(BigDecimal.ZERO, liqFijo.getTotalComision(), "Liquidación SOLO_FIJO Comisión");
        verifyEq(new BigDecimal("1200.00"), liqFijo.getTotalPagar(), "Liquidación SOLO_FIJO Total");
    }

    public static void main(String[] args) {
        String[] nombres = {
            "1. MotorComisionService: SOLO_FIJO no comisiona ni en servicios ni en productos; SOLO_COMISION e HIBRIDO sí comisionan",
            "2. Monitor de Comisiones: Total Comisiones Generadas NO mezcla sueldo fijo diario (S/ 40.00) y cuadra al céntimo",
            "3. Filtros por Modalidad (SOLO_COMISION, HIBRIDO, SOLO_FIJO) jalan exclusivamente a los especialistas de cada grupo",
            "4. Liquidaciones sigue calculando Sueldo Fijo Proporcional + Comisiones correctamente para los 3 modos"
        };
        for (int i = 0; i < 4; i++) {
            MonitorComisionesRemuneracionTest t = new MonitorComisionesRemuneracionTest();
            t.setUp();
            if (i == 0) t.testMotorComisionPorModalidad();
            if (i == 1) t.testMonitorNoMezclaSueldoFijoEnTotalComisiones();
            if (i == 2) t.testFiltrosPorModalidadExclusivos();
            if (i == 3) t.testLiquidacionesMantieneSueldoFijoYComisiones();
            System.out.println("[PASS] " + nombres[i]);
        }
        System.out.println("=== TODAS LAS 4 PRUEBAS UNITARIAS PASARON EXITOSAMENTE (4/4 PASS) ===");
    }
}
