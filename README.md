<div align="center">

# Salon Gestion System

**Plataforma integral de gestión operativa, financiera, RRHH, fidelización y control biométrico para salones de belleza y spas.**

[![Java](https://img.shields.io/badge/Java-21-ED8B00?style=for-the-badge&logo=openjdk&logoColor=white)](https://openjdk.org/)
[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-4.1-6DB33F?style=for-the-badge&logo=springboot&logoColor=white)](https://spring.io/projects/spring-boot)
[![Angular](https://img.shields.io/badge/Angular-19-DD0031?style=for-the-badge&logo=angular&logoColor=white)](https://angular.dev/)
[![PrimeNG](https://img.shields.io/badge/PrimeNG-19-007ACC?style=for-the-badge&logo=primeng&logoColor=white)](https://primeng.org/)
[![PostgreSQL](https://img.shields.io/badge/PostgreSQL-16%2F17-336791?style=for-the-badge&logo=postgresql&logoColor=white)](https://www.postgresql.org/)
[![Docker](https://img.shields.io/badge/Docker-Ready-2496ED?style=for-the-badge&logo=docker&logoColor=white)](https://hub.docker.com/u/alexcoila)

</div>

---

## Descripción General

**Salon Gestion System** centraliza toda la operación diaria de un salón de belleza o spa en una arquitectura moderna cliente-servidor lista para producción en red local (LAN) o despliegue en contenedores Docker:

- **Operación en tiempo real:** generación de cartillas/órdenes, punto de venta (POS), apertura y cuadre de caja por turnos, monitor de tiempos por especialista e impresión térmica ESC/POS en red.
- **Recursos Humanos y Biométrico:** integración directa con terminal **ZKTeco SenseFace 3A** mediante protocolo ADMS Push (sincronización automática de empleados y registro en vivo de entradas, refrigerios flexibles/fijos y salidas).
- **Motor de Comisiones y Liquidaciones:** soporte completo para modalidades **Solo Comisión**, **Solo Sueldo Fijo** e **Híbrido (Sueldo Fijo + Comisiones)**, con congelamiento histórico de comisiones al momento del cobro.
- **Seguridad Empresarial:** autenticación JWT con llaves asimétricas RSA, control de roles y permisos granulares, y monitor de seguridad con gestión de accesos bloqueados.

---

## Arquitectura del Sistema

```mermaid
flowchart LR
    Client["Navegador / Tablet (Angular 19 + Nginx)"] -->|HTTPS / REST + WebSocket| API["Backend API (Spring Boot + Java 21)"]
    ZKTeco["ZKTeco SenseFace 3A (ADMS Push)"] -->|"/iclock/cdata & /iclock/getrequest"| API
    API -->|JDBC / JPA| DB[("PostgreSQL 16/17\nsalon_gestion_db")]
    API -->|TCP/IP ESC/POS :9100| Printer["Impresora Térmica 80mm"]
```

### Stack Tecnológico

| Capa | Tecnologías |
| :--- | :--- |
| **Backend** | Java 21, Spring Boot 4.1, Spring Security (JWT RSA), Spring Data JPA / Hibernate, WebSocket, OpenAPI / Swagger |
| **Frontend** | Angular 19 (Standalone Components), PrimeNG 19, TailwindCSS, PrimeIcons, Chart.js, SweetAlert2 |
| **Base de Datos** | PostgreSQL 16 / 17 (Zona horaria configurada en `America/Lima`) |
| **Hardware & Periféricos** | ZKTeco SenseFace 3A (ADMS Push HTTP/HTTPS) · Impresora Térmica de Red 80mm (ESC/POS) |
| **Infraestructura** | Docker, Docker Compose, Nginx, imágenes publicadas en Docker Hub (`alexcoila/salon-backend`, `alexcoila/salon-frontend`) |

---

## Módulos Principales

| Módulo | Funcionalidades Clave |
| :--- | :--- |
| **Operaciones** | Agenda y citas, generación de órdenes/cartillas, Punto de Venta (POS), **Control de Tiempos** (calendario horario por especialista en vivo). |
| **Finanzas** | **Caja** (apertura, cobro multimétodo Efectivo/Yape/Plin/Tarjeta/Transferencia, cierre y cuadre), **Historial de Facturación** (paginación real en SQL, filtros por período/estado/método, re-impresión y anulación), **Egresos** y **Monitor de Pagos / Liquidaciones**. |
| **RRHH** | Gestión de empleados (con envío automático al biométrico), especialidades, **Turnos** (con refrigerio **Flexible por duración**, **Horario Fijo** o **Sin Refrigerio**), **Control de Asistencia** (vista en vivo, historial y control de exceso de refrigerio), adelantos y **Monitor de Comisiones** (con filtros por modalidad y separación exacta de comisiones vs. aportes de sueldo fijo). |
| **Catálogo** | Gestión de servicios (con duración, costo de material y porcentaje de comisión propio), productos con control de stock y categorías. |
| **Fidelización** | Clientes frecuentes, acumulación de puntos por consumo, cartillas de sellos configurables y canje de premios en caja. |
| **Analítica & Seguridad** | Dashboard ejecutivo, reportes de rendimiento y ventas, usuarios/roles/permisos, configuración de empresa y panel de **Accesos Bloqueados**. |

---

## Despliegue Rápido con Docker (Producción)

El repositorio incluye un [`docker-compose.yml`](docker-compose.yml) listo para levantar PostgreSQL, Backend y Frontend usando las imágenes oficiales en Docker Hub:

```bash
# 1. Clonar el repositorio
git clone https://github.com/AlexCoilaJrt/salon-gestion-system.git
cd salon-gestion-system

# 2. Descargar las últimas imágenes y levantar los servicios
docker compose pull
docker compose up -d
```

Una vez iniciado, el sistema estará disponible en:
- **Aplicación Web:** `http://localhost` (o `http://localhost:4200`)
- **API Backend:** `http://localhost:8080`
- **Swagger UI:** `http://localhost:8080/swagger-ui.html`

> **Actualización en el servidor del salón:**
> ```bash
> docker compose pull && docker compose up -d
> ```
> Los datos de PostgreSQL (`salon_postgres_data`) y las llaves RSA JWT (`salon_jwt_keys`) se mantienen en volúmenes persistentes entre actualizaciones.

---

## Ejecución en Desarrollo Local

### Requisitos Previos
- **JDK 21**
- **Node.js 20+** y **Angular CLI 19**
- **PostgreSQL 16 o 17** con una base de datos `salon_gestion_db`

### 1. Backend (`Backend-Salon/salon-gestion-api`)
```bash
cd Backend-Salon/salon-gestion-api

# Windows
.\mvnw.cmd spring-boot:run

# Linux / macOS
./mvnw spring-boot:run
```
El backend iniciará en `http://localhost:8080`. Al arrancar, `DataSeeder` verifica y aplica las migraciones de columnas, roles y configuración inicial automáticamente.

### 2. Frontend (`FrontEnd-Salon`)
```bash
cd FrontEnd-Salon
npm install --legacy-peer-deps
npx ng serve --port 4200
```
El frontend iniciará en `http://localhost:4200`. La URL de la API se resuelve dinámicamente desde [`src/environments/environment.ts`](FrontEnd-Salon/src/environments/environment.ts) (`http://localhost:8080/api` en desarrollo local y `/api` detrás de Nginx en Docker/LAN).

---

## Variables de Entorno Principales

| Variable | Valor por Defecto | Descripción |
| :--- | :--- | :--- |
| `POSTGRES_DB` | `salon_gestion_db` | Nombre de la base de datos PostgreSQL |
| `POSTGRES_USER` | `postgres` | Usuario de base de datos |
| `POSTGRES_PASSWORD` | `123456` | Contraseña de base de datos |
| `BACKEND_PORT` | `8080` | Puerto expuesto de la API y servidor ADMS ZKTeco |
| `FRONTEND_PORT` | `80` | Puerto principal web (Nginx) |
| `SEED_ADMIN_PASSWORD` | `admin123` | Contraseña inicial del usuario administrador |
| `APP_CORS_ALLOWED_ORIGINS` | `http://localhost:4200,...` | Orígenes permitidos por CORS |

---

## Estructura del Repositorio

```text
salon-gestion-system/
├── Backend-Salon/
│   └── salon-gestion-api/          # API REST Spring Boot (Java 21)
│       └── src/main/java/pe/com/salon/salongestionapi/
│           ├── analitica/          # Dashboard y reportes
│           ├── auth/               # Autenticación JWT RSA y monitor de intrusiones
│           ├── catalogo/           # Servicios, productos y categorías
│           ├── empresa/            # Configuración de empresa e impresora
│           ├── fidelizacion/       # Puntos, cartillas y premios
│           ├── finanzas/           # Caja, egresos, motor de comisiones
│           ├── operaciones/        # Tickets, facturación, citas y órdenes
│           └── rrhh/               # Empleados, turnos, asistencia, ZKTeco y liquidaciones
├── FrontEnd-Salon/                 # SPA Angular 19 + PrimeNG 19 + TailwindCSS
│   └── src/app/
│       ├── core/                   # Auth, guards, interceptors y servicios globales
│       ├── features/               # Módulos funcionales por dominio
│       └── shared/                 # Componentes y layouts compartidos
├── docker-compose.yml              # Orquestación PostgreSQL + Backend + Frontend
└── README.md
```

---

## Licencia

Proyecto de uso privativo desarrollado para la gestión integral de salones de belleza y spas.
