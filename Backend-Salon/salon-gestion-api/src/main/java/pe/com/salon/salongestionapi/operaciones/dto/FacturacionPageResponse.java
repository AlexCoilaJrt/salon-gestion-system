package pe.com.salon.salongestionapi.operaciones.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FacturacionPageResponse {
    private List<TicketResponse> content;
    private int pageNumber;
    private int pageSize;
    private long totalElements;
    private int totalPages;
    private boolean isLast;

    // Métricas globales del filtro actual
    private BigDecimal totalFacturado;
    private BigDecimal totalAnulado;
    private long cantidadEmitidos;
    private long cantidadAnulados;
}
