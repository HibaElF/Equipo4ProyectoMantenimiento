package es.uclm.esibuy.backend.services;

import java.util.ArrayList;
import java.util.List;

import es.uclm.esibuy.backend.dao.ListaProductosDAO;
import es.uclm.esibuy.backend.dto.ExportacionDatosResponse;
import es.uclm.esibuy.backend.dto.ExportacionDatosResponse.Cuenta;
import es.uclm.esibuy.backend.model.LineaPedido;
import es.uclm.esibuy.backend.model.Pedido;
import es.uclm.esibuy.backend.model.Usuario;

// T-25: conversión del modelo al formato de la exportación, común a todos los tipos de usuario.
final class ConversionExportacion {

    private ConversionExportacion() {
    }

    static List<ExportacionDatosResponse.Lista> listas(ListaProductosDAO listaProductosDAO,
            String usuarioId) {
        return listaProductosDAO.findByUsuarioId(usuarioId).stream()
                .map(l -> new ExportacionDatosResponse.Lista(l.getNombre(), l.isPredeterminada(),
                        new ArrayList<>(l.getProductos())))
                .toList();
    }

    static Cuenta aCuenta(Usuario usuario) {
        return new Cuenta(usuario.isActivada(), usuario.isBloqueada(), usuario.isCorreoVerificado(),
                usuario.isTotpActivado(), usuario.isEmailOtpActivado(), usuario.getVersionPoliticaAceptada(),
                usuario.getFechaAceptacionPolitica(), usuario.getContrasenaCambiadaEn());
    }

    static ExportacionDatosResponse.Direccion aDireccion(es.uclm.esibuy.backend.model.Direccion d) {
        if (d == null) {
            return null;
        }
        return new ExportacionDatosResponse.Direccion(d.getNombre(), d.getCalle(), d.getNumero(), d.getPortal(),
                d.getPiso(), d.getCodigoPostal(), d.getCiudad(), d.getProvincia());
    }

    static ExportacionDatosResponse.LineaPedido aLinea(LineaPedido l) {
        return new ExportacionDatosResponse.LineaPedido(l.productoId(), l.nombreProducto(), l.precioCompra(),
                l.cantidad(), l.nombreVendedor());
    }

    static ExportacionDatosResponse.Pedido aPedido(Pedido p) {
        List<LineaPedido> lineas = p.getLineas() == null ? List.of() : p.getLineas();
        return new ExportacionDatosResponse.Pedido(p.getId(), p.getCompraId(), p.getEstado(), p.getFechaCreacion(),
                p.getFechaPago(), p.getImporte(), aDireccion(p.getDireccionEnvio()),
                lineas.stream().map(ConversionExportacion::aLinea).toList(), p.getHistorialEstados());
    }
}
