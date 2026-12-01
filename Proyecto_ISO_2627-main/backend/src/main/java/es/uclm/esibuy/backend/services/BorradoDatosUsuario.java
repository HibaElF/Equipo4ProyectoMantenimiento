package es.uclm.esibuy.backend.services;

import org.springframework.stereotype.Component;

import es.uclm.esibuy.backend.dao.AlertaDAO;
import es.uclm.esibuy.backend.dao.CarritoDAO;
import es.uclm.esibuy.backend.dao.ListaProductosDAO;
import es.uclm.esibuy.backend.dao.MetodoPagoDAO;

// Datos propios de una cuenta que se eliminan al darse de baja. Se llama dentro de la transacción de la baja.
@Component
public class BorradoDatosUsuario {

    private final CarritoDAO carritoDAO;
    private final ListaProductosDAO listaProductosDAO;
    private final AlertaDAO alertaDAO;
    private final MetodoPagoDAO metodoPagoDAO;

    public BorradoDatosUsuario(CarritoDAO carritoDAO, ListaProductosDAO listaProductosDAO, AlertaDAO alertaDAO,
            MetodoPagoDAO metodoPagoDAO) {
        this.carritoDAO = carritoDAO;
        this.listaProductosDAO = listaProductosDAO;
        this.alertaDAO = alertaDAO;
        this.metodoPagoDAO = metodoPagoDAO;
    }

    void borrarDatosCliente(String clienteId) {
        borrarListas(clienteId);
        alertaDAO.deleteByClienteId(clienteId);
        metodoPagoDAO.deleteByClienteId(clienteId);
        carritoDAO.deleteById(clienteId);
    }

    void borrarListas(String usuarioId) {
        listaProductosDAO.deleteByUsuarioId(usuarioId);
    }
}
