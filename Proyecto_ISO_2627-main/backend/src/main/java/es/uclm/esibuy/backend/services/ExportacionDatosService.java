package es.uclm.esibuy.backend.services;

import java.time.Clock;
import java.time.Instant;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import es.uclm.esibuy.backend.dao.LoginAttemptStore;
import es.uclm.esibuy.backend.dao.UsuarioDAO;
import es.uclm.esibuy.backend.dto.ExportacionDatosResponse;
import es.uclm.esibuy.backend.exceptions.LoginRateLimitException;
import es.uclm.esibuy.backend.exceptions.UsuarioNoEncontradoException;
import es.uclm.esibuy.backend.model.Administrador;
import es.uclm.esibuy.backend.model.Cliente;
import es.uclm.esibuy.backend.model.Usuario;
import es.uclm.esibuy.backend.model.Vendedor;

// T-25: exportación de los datos personales del propio usuario (acceso y portabilidad). El propietario sale
// siempre de la sesión. DNI y teléfono se entregan descifrados porque la exportación es solo para su titular.
@Service
public class ExportacionDatosService {

    static final String TIPO_LIMITE = "exportacion_datos";
    static final int SEGUNDOS_ENTRE_EXPORTACIONES = 60;

    private final UsuarioDAO usuarioDAO;
    private final DatosClienteExportacion datosCliente;
    private final DatosProfesionalExportacion datosProfesional;
    private final LoginAttemptStore limites;
    private final AuditoriaService auditoriaService;
    private final Clock reloj;

    @Autowired
    public ExportacionDatosService(
            UsuarioDAO usuarioDAO,
            DatosClienteExportacion datosCliente,
            DatosProfesionalExportacion datosProfesional,
            LoginAttemptStore limites,
            AuditoriaService auditoriaService) {
        this(usuarioDAO, datosCliente, datosProfesional, limites, auditoriaService, Clock.systemUTC());
    }

    ExportacionDatosService(
            UsuarioDAO usuarioDAO,
            DatosClienteExportacion datosCliente,
            DatosProfesionalExportacion datosProfesional,
            LoginAttemptStore limites,
            AuditoriaService auditoriaService,
            Clock reloj) {
        this.usuarioDAO = usuarioDAO;
        this.datosCliente = datosCliente;
        this.datosProfesional = datosProfesional;
        this.limites = limites;
        this.auditoriaService = auditoriaService;
        this.reloj = reloj;
    }

    public ExportacionDatosResponse exportar(String emailAutenticado) {
        Usuario usuario = usuarioDAO.findByEmail(emailAutenticado)
                .orElseThrow(UsuarioNoEncontradoException::new);

        // Una exportación por minuto y usuario; si se supera, 429 con Retry-After.
        Instant ahora = reloj.instant();
        int espera = limites.reservar(TIPO_LIMITE, usuario.getId(), ahora, SEGUNDOS_ENTRE_EXPORTACIONES, 1);
        if (espera > 0) {
            throw new LoginRateLimitException(espera);
        }

        ExportacionDatosResponse respuesta = switch (usuario) {
            case Cliente cliente -> datosCliente.exportarCliente(cliente, ahora);
            case Vendedor vendedor -> datosProfesional.exportarVendedor(vendedor, ahora);
            case Administrador administrador -> datosProfesional.exportarAdministrador(administrador, ahora);
            default -> throw new UsuarioNoEncontradoException();
        };

        // El detalle solo lleva el tipo de usuario y el número de pedidos, nunca datos personales.
        auditoriaService.registrarEvento(TIPO_LIMITE, "exito", usuario.getId(),
                Map.of("tipoUsuario", respuesta.tipoUsuario()));
        return respuesta;
    }
}
