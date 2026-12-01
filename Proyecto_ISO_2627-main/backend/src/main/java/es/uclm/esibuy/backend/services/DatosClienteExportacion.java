package es.uclm.esibuy.backend.services;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;

import es.uclm.esibuy.backend.dao.CarritoDAO;
import es.uclm.esibuy.backend.dao.ListaProductosDAO;
import es.uclm.esibuy.backend.dao.MetodoPagoDAO;
import es.uclm.esibuy.backend.dao.PedidoDAO;
import es.uclm.esibuy.backend.dao.ValoracionDAO;
import es.uclm.esibuy.backend.dto.ExportacionDatosResponse;
import es.uclm.esibuy.backend.dto.ExportacionDatosResponse.Perfil;
import es.uclm.esibuy.backend.model.Cliente;

// T-25: datos personales de un cliente para su exportación.
@Component
public class DatosClienteExportacion {

    private final PedidoDAO pedidoDAO;
    private final MetodoPagoDAO metodoPagoDAO;
    private final ListaProductosDAO listaProductosDAO;
    private final CarritoDAO carritoDAO;
    private final ValoracionDAO valoracionDAO;

    public DatosClienteExportacion(PedidoDAO pedidoDAO, MetodoPagoDAO metodoPagoDAO,
            ListaProductosDAO listaProductosDAO, CarritoDAO carritoDAO, ValoracionDAO valoracionDAO) {
        this.pedidoDAO = pedidoDAO;
        this.metodoPagoDAO = metodoPagoDAO;
        this.listaProductosDAO = listaProductosDAO;
        this.carritoDAO = carritoDAO;
        this.valoracionDAO = valoracionDAO;
    }

    ExportacionDatosResponse exportarCliente(Cliente cliente, Instant ahora) {
        String id = cliente.getId();
        Perfil perfil = new Perfil(cliente.getNombre(), cliente.getApellidos(), cliente.getEmail(),
                cliente.getTelefono(), cliente.getImagenPerfil(), cliente.getDniNif(),
                cliente.getFechaNacimiento(), cliente.isEsPremium(), null, null, null, null);

        List<ExportacionDatosResponse.Direccion> direcciones = cliente.getDirecciones().stream()
                .map(ConversionExportacion::aDireccion).toList();
        List<ExportacionDatosResponse.MetodoPago> metodos = metodoPagoDAO.findByClienteId(id).stream()
                // El token del método de pago nunca sale del servidor.
                .map(m -> new ExportacionDatosResponse.MetodoPago(m.getTipo(), m.getNombre(),
                        m.getReferenciaEnmascarada(), m.getTitular(), m.getCaducidad(), m.getFechaAlta()))
                .toList();
        List<ExportacionDatosResponse.Pedido> pedidos = pedidoDAO.findByClienteId(id).stream()
                .map(ConversionExportacion::aPedido).toList();
        Map<String, Integer> carrito = carritoDAO.findById(id)
                .map(c -> (Map<String, Integer>) new LinkedHashMap<>(c.getProductos()))
                .orElse(Map.of());
        List<ExportacionDatosResponse.Valoracion> valoraciones = valoracionDAO.findByClienteId(id).stream()
                .map(v -> new ExportacionDatosResponse.Valoracion(v.pedidoId(), v.productoId(), v.puntuacion(),
                        v.comentario()))
                .toList();

        return new ExportacionDatosResponse(ahora, "cliente", perfil, ConversionExportacion.aCuenta(cliente), direcciones, metodos,
                pedidos, ConversionExportacion.listas(listaProductosDAO, id), carrito, valoraciones, null, null);
    }
}
