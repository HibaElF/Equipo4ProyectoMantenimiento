package es.uclm.esibuy.backend.services;

import java.time.Instant;
import java.util.List;

import org.springframework.stereotype.Component;

import es.uclm.esibuy.backend.dao.ListaProductosDAO;
import es.uclm.esibuy.backend.dao.PedidoDAO;
import es.uclm.esibuy.backend.dao.ProductoDAO;
import es.uclm.esibuy.backend.dto.ExportacionDatosResponse;
import es.uclm.esibuy.backend.dto.ExportacionDatosResponse.Perfil;
import es.uclm.esibuy.backend.model.Administrador;
import es.uclm.esibuy.backend.model.Vendedor;

// T-25: datos personales de un vendedor o de un administrador para su exportación.
@Component
public class DatosProfesionalExportacion {

    private final PedidoDAO pedidoDAO;
    private final ProductoDAO productoDAO;
    private final ListaProductosDAO listaProductosDAO;

    public DatosProfesionalExportacion(PedidoDAO pedidoDAO, ProductoDAO productoDAO,
            ListaProductosDAO listaProductosDAO) {
        this.pedidoDAO = pedidoDAO;
        this.productoDAO = productoDAO;
        this.listaProductosDAO = listaProductosDAO;
    }

    ExportacionDatosResponse exportarVendedor(Vendedor vendedor, Instant ahora) {
        String id = vendedor.getId();
        Perfil perfil = new Perfil(vendedor.getNombre(), vendedor.getApellidos(), vendedor.getEmail(),
                vendedor.getTelefono(), vendedor.getImagenPerfil(), vendedor.getDniNif(), null, null,
                vendedor.getNombreComercial(), vendedor.getCategoriaId(), null, null);

        List<ExportacionDatosResponse.Producto> productos = productoDAO.findByVendedor(vendedor.getNombreComercial())
                .stream()
                .map(p -> new ExportacionDatosResponse.Producto(p.getId(), p.getNombre(), p.getCategoria(),
                        p.getStock(), p.getDescripcion(), p.getPrecio(), p.getDescuento(), p.getDescuentoPremium(),
                        p.isSoloPremium(), p.isEsVisible(), p.getImagen()))
                .toList();
        // Pedidos recibidos: solo las líneas propias y sin datos del comprador (son datos de terceros).
        List<ExportacionDatosResponse.PedidoRecibido> recibidos = pedidoDAO.findByVendedorId(id).stream()
                .map(p -> new ExportacionDatosResponse.PedidoRecibido(p.getId(), p.getEstado(), p.getFechaCreacion(),
                        p.getLineas().stream()
                                .filter(l -> id.equals(l.vendedorId()))
                                .map(ConversionExportacion::aLinea)
                                .toList()))
                .toList();

        return new ExportacionDatosResponse(ahora, "vendedor", perfil, ConversionExportacion.aCuenta(vendedor), null, null, null,
                ConversionExportacion.listas(listaProductosDAO, id), null, null, productos, recibidos);
    }

    ExportacionDatosResponse exportarAdministrador(Administrador administrador, Instant ahora) {
        Perfil perfil = new Perfil(administrador.getNombre(), administrador.getApellidos(),
                administrador.getEmail(), administrador.getTelefono(), administrador.getImagenPerfil(), null, null,
                null, null, null, administrador.getSede(), administrador.getFechaIncorporacion());
        return new ExportacionDatosResponse(ahora, "administrador", perfil, ConversionExportacion.aCuenta(administrador), null, null,
                null, null, null, null, null, null);
    }
}
